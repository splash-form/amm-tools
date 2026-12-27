package org.splashform.amm2Materializer

import org.antlr.v4.kotlinruntime.ParserRuleContext
import org.splashform.aom2.model.archetype.Assertion
import org.splashform.aom2.model.archetype.MultiplicityInterval
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CAttributeTuple
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CComplexObjectProxy
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.constraint.Cardinality
import org.splashform.aom2.model.constraint.SiblingOrder
import org.splashform.aom2.model.primitive.CBoolean
import org.splashform.aom2.model.primitive.CDate
import org.splashform.aom2.model.primitive.CDateTime
import org.splashform.aom2.model.primitive.CDuration
import org.splashform.aom2.model.primitive.CInteger
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.primitive.CReal
import org.splashform.aom2.model.primitive.CString
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.model.primitive.ConstraintStatus
import org.splashform.aom2.model.primitive.CTemporal
import org.splashform.aom2.model.primitive.CTime
import org.splashform.aom2.model.primitive.ValueInterval
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.ammUtils.objectGraph.OgPath
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.bmmModel.metaModel.type.BmmContainerType
import org.splashform.elParser.generated.Cadl2Parser
import org.splashform.elParser.generated.Cadl2ParserBaseVisitor
import org.splashform.aom2.common.AdlMessages
import org.splashform.amm2Validator.computedPropertyDefinition
import org.splashform.grammarUtils.logger.CompileStatusReporter
import java.math.BigDecimal

/**
 * Builds the real [CComplexObject] constraint tree for one archetype from the cADL2 AST
 * ([Cadl2Parser.CRootObjectContext]) captured by [Adl2Cadl2Listener], in a similar way to how
 * [org.splashform.bmmCompiler.BmmClassBuilderVisitor] builds a `BmmClass` from its own AST — a
 * single recursive-descent pass, with no separate pass to pre-create forward references (cADL2
 * constraint nodes don't forward-reference each other the way BMM classes do).
 *
 * Each `visitC...` override builds its own node and leaves it on [objectStack]/[attributeStack]
 * for whichever caller invoked it to pop straight back off — these overrides are always called
 * directly by name (never through the generated visitor's own dynamic `accept` dispatch), so the
 * stack only ever holds the one value its caller is about to consume.
 *
 * Whether an attribute is single- or multiple-valued is resolved against [bmmModel] (the RM
 * schema for this archetype's root type), the same way the Eiffel `CADL_2_PARSER.c_attribute_head`
 * rule uses `ref_model.property_definition(...).is_container` — cADL text alone can't tell the two
 * apart (see `cadl_2_parser.y`).
 *
 * `model/rules.el` is not handled here (see [Adl2RulesBuilderVisitor]'s class doc) — only
 * `model/definition.cdl`.
 */
class Cadl2BuilderVisitor(
    statusReporter: CompileStatusReporter,
    sourceArtefactMetatype: String,
    sourceArtefactPath: String,
    bmmModel: BmmModel
) : Cadl2ParserBaseVisitor<Unit>() {

    /** The root of the built tree, valid once [visitCRootObject] has completed. */
    lateinit var result: CComplexObject

    private val statusReporter: CompileStatusReporter = statusReporter
    private val sourceArtefactMetatype: String = sourceArtefactMetatype
    private val sourceArtefactPath: String = sourceArtefactPath
    private val bmmModel: BmmModel = bmmModel

    private val objectStack: ArrayDeque<CObject> = ArrayDeque()
    private val attributeStack: ArrayDeque<CAttribute?> = ArrayDeque()

    /**
     * This flag is set if expanded archetype root(s) are found - only possible in OPTs.
     * Not that it can still be an OPT and have no expanded archetype roots.
     */
    private var expandedCarsFound: Boolean = false

    /** The [CComplexObject] whose `cAttributes` are currently being visited, innermost last. */
    private val enclosingObjectStack: ArrayDeque<CComplexObject> = ArrayDeque()

    override fun visitCRootObject(ctx: Cadl2Parser.CRootObjectContext) {
        val complexCtx = ctx.cComplexObject()
        result = if (complexCtx != null) {
            visitCComplexObject(complexCtx)
            objectStack.removeLast() as CComplexObject
        } else
            buildBareObjectType(requireNotNull(ctx.cObjectType()) { "cRootObject matched neither cComplexObject nor cObjectType" })
    }

    override fun visitCComplexObject(ctx: Cadl2Parser.CComplexObjectContext) {
        val info = readObjectType(ctx.cObjectType())
        val cco = CComplexObject(info.rmTypeName, info.nodeId)
        info.occurrences?.let { cco.setOccurrences(it) }

        // attributes and attribute tuples may be interleaved, and are processed in source order,
        // so that duplicate detection (VCATU) sees every attribute defined before the current one
        enclosingObjectStack.addLast(cco)
        ctx.cAttributes().children.orEmpty().forEach { child ->
            when (child) {
                is Cadl2Parser.CAttributeContext -> {
                    visitCAttribute(child)
                    // a null entry is a rejected (already reported) attribute, e.g. a duplicate
                    attributeStack.removeLast()?.let { it -> cco.putAttribute(it) }
                }
                is Cadl2Parser.CAttributeTupleContext -> visitCAttributeTuple(child)
            }
        }
        enclosingObjectStack.removeLast()
        ctx.defaultBlock()?.let { it -> cco.defaultObject = buildDefaultBlock(it, cco) }
        objectStack.addLast(cco)
    }

    override fun visitCArchetypeRoot(ctx: Cadl2Parser.CArchetypeRootContext) {
        val archRef = requireNotNull(ctx.ARCHETYPE_REF() ?: ctx.ARCHETYPE_ID_ROOT()) {
            "cArchetypeRoot matched neither ARCHETYPE_ID_ROOT nor ARCHETYPE_REF"
        }.text
        val car = CArchetypeRoot(ctx.rmTypeId().text, ctx.ID_CODE().text, archRef)
        ctx.cOccurrences()?.let { car.setOccurrences(MultiplicityInterval.makeFromString(it.multiplicity().text)) }
        objectStack.addLast(car)
    }

    /**
     * CArchetypeRootFilled only occurs in an OPT
     */
    override fun visitCArchetypeRootFilled(ctx: Cadl2Parser.CArchetypeRootFilledContext) {
        // handle the root part, from the source archetype
        visitCArchetypeRoot(ctx.cArchetypeRoot())

        // Get the object off the stack for the moment
        val car = objectStack.removeLast() as CArchetypeRoot

        // process attribute children as for CComplexObject
        enclosingObjectStack.addLast(car)
        ctx.cAttributes().children.orEmpty().forEach { child ->
            when (child) {
                is Cadl2Parser.CAttributeContext -> {
                    visitCAttribute(child)
                    // a null entry is a rejected (already reported) attribute, e.g. a duplicate
                    attributeStack.removeLast()?.let { it -> car.putAttribute(it) }
                }
                is Cadl2Parser.CAttributeTupleContext -> visitCAttributeTuple(child)
            }
        }
        enclosingObjectStack.removeLast()
        ctx.defaultBlock()?.let { it -> car.defaultObject = buildDefaultBlock(it, car) }
        objectStack.addLast(car)

        expandedCarsFound = true
    }

    override fun visitCAttribute(ctx: Cadl2Parser.CAttributeContext) {
        val tailCtx = ctx.cAttributeTail()
        val existence = tailCtx.cExistence()?.let { MultiplicityInterval.makeFromString(it.existence().text) }
        val explicitCardinality = tailCtx.cCardinality()?.let { Cardinality.makeFromString(it.cardinality().text) }

        val children: List<CObject> = when {
            tailCtx.cAttributeDef() != null -> tailCtx.cAttributeDef()!!.cRegularObjectOrdered().map { orderedCtx ->
                visitCRegularObject(orderedCtx.cRegularObject())
                objectStack.removeLast().also { obj ->
                    orderedCtx.siblingOrder()?.let { it -> obj.siblingOrder = buildSiblingOrder(it) }
                }
            }
            tailCtx.cInlinePrimitiveObject() != null -> listOf(buildInlinePrimitiveObject(tailCtx.cInlinePrimitiveObject()!!))
            else -> emptyList()
        }

        val rmAttrIdCtx = ctx.rmAttributeId()
        val attribute = if (rmAttrIdCtx != null)
            buildNamedAttribute(rmAttrIdCtx.text, ctx, existence, explicitCardinality)
        else
            buildDifferentialPathAttribute(ctx.adlPath()!!.text, ctx, existence, explicitCardinality)

        attribute?.let { attr ->
            attr.constraintStatus = tailCtx.constraintStrength()?.let { it ->
                ConstraintStatus.fromKeyword(it.text).also { status ->
                    if (status == null || status == ConstraintStatus.REQUIRED)
                        reportError(it, AdlMessages.message("VCSTR", it.text))
                }?.takeIf { status -> status != ConstraintStatus.REQUIRED }
            }
            children.forEach { attr.putChild(it) }
        }
        attributeStack.addLast(attribute)
    }

    /**
     * Builds a [CAttribute] for an `adlPath`, i.e. a path-compressed ("differential path")
     * attribute such as `/data[id2]/events[id3]/data[id4]/items`, as found in specialised
     * archetypes: the attribute is named by the last path segment, and the rest of the path
     * becomes its differential path. As in the Eiffel `CADL_2_PARSER.c_attribute_head` rule,
     * whether it is single- or multiple-valued is resolved via the RM property at the path
     * (`ref_model.has_property_path`/`property_at_path`).
     *
     * A duplicate (VCATU) or a path not legal in the RM (VDIFP2) is reported and dropped (null
     * result); a cardinality on a single-valued RM attribute (VSAM2) is reported and dropped.
     */
    private fun buildDifferentialPathAttribute(
        path: String,
        ctx: Cadl2Parser.CAttributeContext,
        existence: MultiplicityInterval?,
        explicitCardinality: Cardinality?
    ): CAttribute? {
        val enclosing = enclosingObjectStack.last()
        val ogPath = OgPath(path)
        val attrName = ogPath.last().attrName
        val parentPath = ogPath.parentPath().asString()
        return when {
            enclosing.hasAttribute(path) -> {
                reportError(ctx, AdlMessages.message("VCATU", path))
                null
            }
            !bmmModel.hasPropertyPath(enclosing.rmTypeName, path) -> {
                reportError(ctx, AdlMessages.message("VDIFP2", path))
                null
            }
            bmmModel.propertyAtPath(enclosing.rmTypeName, path).isContainer ->
                CAttribute.makeMultiple(attrName, existence, explicitCardinality).also { it -> it.setDifferentialPath(parentPath) }
            else -> {
                if (explicitCardinality != null) reportError(ctx, AdlMessages.message("VSAM2", path))
                CAttribute.makeSingle(attrName, existence).also { it -> it.setDifferentialPath(parentPath) }
            }
        }
    }

    private fun buildSiblingOrder(ctx: Cadl2Parser.SiblingOrderContext): SiblingOrder {
        val siblingNodeId = ctx.nodeId().nodeIdCode().text
        return if (ctx.SYM_AFTER() != null) SiblingOrder.makeAfter(siblingNodeId) else SiblingOrder.makeBefore(siblingNodeId)
    }

    /**
     * Builds a [CAttribute] for a plain `rmAttributeId`, resolving single/multiple against the RM
     * (`ref_model.has_property`/`property_definition(...).is_container` in `CADL_2_PARSER.c_attribute_head`).
     *
     * Errors are reported and building continues, so that one pass reports every such error in
     * the definition: a duplicate attribute (VCATU) is dropped (null result); an attribute
     * unknown in the RM (VCARM) is built single-valued unless it states a cardinality; a
     * cardinality on a single-valued RM attribute (VSAM2) is dropped. A constraint on a computed
     * property (a BMM function) is allowed, with a warning (WCARMC).
     */
    private fun buildNamedAttribute(
        attrName: String,
        ctx: Cadl2Parser.CAttributeContext,
        existence: MultiplicityInterval?,
        explicitCardinality: Cardinality?
    ): CAttribute? {
        val enclosing = enclosingObjectStack.last()
        if (enclosing.hasAttribute(attrName)) {
            reportError(ctx, AdlMessages.message("VCATU", attrName))
            return null
        }

        //
        // TODO: in the near future, we will remove 'computed property' checking
        //
        val computedProperty = bmmModel.computedPropertyDefinition(enclosing.rmTypeName, attrName)
        val isContainer = when {
            bmmModel.hasTypeClassDefinition(enclosing.rmTypeName) && bmmModel.hasFlatProperty(enclosing.rmTypeName, attrName) ->
                bmmModel.propertyDefinition(enclosing.rmTypeName, attrName).isContainer

            computedProperty != null -> {
                reportWarning(ctx, AdlMessages.message("WCARMC", attrName, enclosing.nodeId, enclosing.rmTypeName))
                computedProperty.bmmType is BmmContainerType
            }

            else -> {
                reportError(ctx, AdlMessages.message("VCARM", attrName, enclosing.nodeId, enclosing.rmTypeName))
                explicitCardinality != null
            }
        }
        return when {
            isContainer -> CAttribute.makeMultiple(attrName, existence, explicitCardinality)
            explicitCardinality == null -> CAttribute.makeSingle(attrName, existence)
            else -> {
                reportError(ctx, AdlMessages.message("VSAM2", attrName))
                CAttribute.makeSingle(attrName, existence)
            }
        }
    }

    /** Dispatches on whichever alternative of [Cadl2Parser.CRegularObjectContext] actually matched; sibling ordering is not converted. */
    override fun visitCRegularObject(ctx: Cadl2Parser.CRegularObjectContext) {
        when {
            // an object with only a default value (e.g. in a template): `TYPE[id] matches {}.default matches {...}`
            ctx.defaultBlock() != null -> objectStack.addLast(buildBareObjectType(ctx.cObjectType()!!).also { it ->
                it.defaultObject = buildDefaultBlock(ctx.defaultBlock()!!, it)
            })
            ctx.cComplexObject() != null -> visitCComplexObject(ctx.cComplexObject()!!)

            // cArchetypeRootFilled contains a cArchetypeRoot, so we visit it first
            ctx.cArchetypeRootFilled() != null -> visitCArchetypeRootFilled(ctx.cArchetypeRootFilled()!!)
            ctx.cArchetypeRoot() != null -> visitCArchetypeRoot(ctx.cArchetypeRoot()!!)

            ctx.cComplexObjectProxy() != null -> visitCComplexObjectProxy(ctx.cComplexObjectProxy()!!)
            ctx.archetypeSlot() != null -> visitArchetypeSlot(ctx.archetypeSlot()!!)
            ctx.cRegularPrimitiveObject() != null -> visitCRegularPrimitiveObject(ctx.cRegularPrimitiveObject()!!)
            ctx.cObjectType() != null -> objectStack.addLast(buildBareObjectType(ctx.cObjectType()!!))

            else -> unexpectedTree(ctx, "cRegularObject matched no known alternative")
        }
    }

    override fun visitCComplexObjectProxy(ctx: Cadl2Parser.CComplexObjectProxyContext) {
        val info = readObjectType(ctx.cObjectType())
        val proxy = CComplexObjectProxy(info.rmTypeName, info.nodeId, ctx.adlPath().text)
        info.occurrences?.let { proxy.setOccurrences(it) }
        objectStack.addLast(proxy)
    }

    override fun visitArchetypeSlot(ctx: Cadl2Parser.ArchetypeSlotContext) {
        val slot = ArchetypeSlot(ctx.rmTypeId().text, ctx.nodeId().nodeIdCode().text)
        if (ctx.SYM_CLOSED() != null) {
            slot.isClosed = true
        } else {
            ctx.cOccurrences()?.let { slot.setOccurrences(MultiplicityInterval.makeFromString(it.multiplicity().text)) }
            ctx.cIncludes()?.let { it -> slot.setIncludes(it.archetypeIdConstraint().map { constraintCtx -> buildAssertion(constraintCtx) }) }
            ctx.cExcludes()?.let { it -> slot.setExcludes(it.archetypeIdConstraint().map { constraintCtx -> buildAssertion(constraintCtx) }) }
        }
        objectStack.addLast(slot)
    }

    override fun visitCRegularPrimitiveObject(ctx: Cadl2Parser.CRegularPrimitiveObjectContext) {
        val info = readObjectType(ctx.cObjectType())
        val primitive = buildInlinePrimitiveObject(ctx.cInlinePrimitiveObject(), info.nodeId)
        info.occurrences?.let { primitive.setOccurrences(it) }
        objectStack.addLast(primitive)
    }

    // -------- cObjectType / nodeId / occurrences --------

    private data class ObjectTypeInfo(val rmTypeName: String, val nodeId: String, val occurrences: MultiplicityInterval?)

    private fun readObjectType(ctx: Cadl2Parser.CObjectTypeContext): ObjectTypeInfo = ObjectTypeInfo(
        rmTypeName = ctx.rmTypeId().text,
        nodeId = ctx.nodeId().nodeIdCode().text,
        occurrences = ctx.cOccurrences()?.let { MultiplicityInterval.makeFromString(it.multiplicity().text) }
    )

    private fun buildBareObjectType(ctx: Cadl2Parser.CObjectTypeContext): CComplexObject {
        val info = readObjectType(ctx)
        return CComplexObject(info.rmTypeName, info.nodeId).also { obj -> info.occurrences?.let { obj.setOccurrences(it) } }
    }

    private fun buildAssertion(ctx: Cadl2Parser.ArchetypeIdConstraintContext): Assertion =
        Assertion(sourceText = "${ctx.rmRelPath().text} matches {${ctx.DELIMITED_REGEX().text}}", tag = ctx.rmRelPath().text)

    // ---------------------------------- tuple constraints ----------------------------------
    //
    // As in `CADL_2_PARSER.c_attribute_tuple`, a tuple constraint such as
    //
    //     [magnitude, units] matches {
    //         [{|0.0..1000.0|}, {"mm[Hg]"}],
    //         [{|0.0..100.0|}, {"cm[H20]"}]
    //     }
    //
    // produces one single-valued CAttribute per tuple attribute (added to the enclosing object
    // like any other attribute), each having as children the primitive constraints in its column;
    // and one CAttributeTuple, added to the enclosing object's attributeTuples, whose rows
    // (CPrimitiveTuples) refer to the same primitive constraint objects.
    //
    // Unlike the other visitor functions, the tuple visitors add directly to the tuple being
    // built in [currentTuple], rather than via the object/attribute stacks.

    /** The tuple being built by [visitCAttributeTuple], if any. */
    private var currentTuple: CAttributeTuple? = null

    override fun visitCAttributeTuple(ctx: Cadl2Parser.CAttributeTupleContext) {
        val enclosing = enclosingObjectStack.last()
        val attrTuple = CAttributeTuple()
        currentTuple = attrTuple
        visitCAttributeTupleAttrs(ctx.cAttributeTupleAttrs())
        visitCPrimitiveTuples(ctx.cPrimitiveTuples())
        currentTuple = null

        // a malformed tuple has been reported, and is dropped
        val tupleErrorCount = statusReporter.errorCount
        attrTuple.members.groupingBy { it -> it.rmAttributeName }.eachCount().filterValues { it -> it > 1 }.keys.forEach { attrName ->
            reportError(ctx, AdlMessages.message("VCATU", attrName))
        }
        attrTuple.members.filter { it -> enclosing.hasAttribute(it.rmAttributeName) }.forEach { ca ->
            reportError(ctx, AdlMessages.message("VCATU", ca.rmAttributeName))
        }
        attrTuple.tuples.withIndex().filter { (_, tuple) -> tuple.count != attrTuple.count }.forEach { (i, tuple) ->
            reportError(ctx, AdlMessages.message("VTPLC", attrTuple.signature, enclosing.nodeId, i + 1, tuple.count, attrTuple.count))
        }
        if (statusReporter.errorCount == tupleErrorCount) {
            attrTuple.members.forEach { ca -> enclosing.putAttribute(ca) }
            enclosing.putAttributeTuple(attrTuple)
        }
    }

    override fun visitCAttributeTupleAttrs(ctx: Cadl2Parser.CAttributeTupleAttrsContext) {
        val attrTuple = requireNotNull(currentTuple) { "cAttributeTupleAttrs visited outside a cAttributeTuple" }
        ctx.rmAttributeId().forEach { attrIdCtx -> attrTuple.putMember(CAttribute.makeSingle(attrIdCtx.text)) }
    }

    override fun visitCPrimitiveTuples(ctx: Cadl2Parser.CPrimitiveTuplesContext) {
        ctx.cPrimitiveTuple().forEach { tupleCtx -> visitCPrimitiveTuple(tupleCtx) }
    }

    /**
     * One row of the tuple: each primitive constraint is attached both to the new
     * [CPrimitiveTuple] and, as a child, to the attribute of the tuple in the same position. A
     * value with no corresponding attribute is reported by [visitCAttributeTuple].
     */
    override fun visitCPrimitiveTuple(ctx: Cadl2Parser.CPrimitiveTupleContext) {
        val attrTuple = requireNotNull(currentTuple) { "cPrimitiveTuple visited outside a cAttributeTuple" }
        attrTuple.addTuple()
        val primitiveTuple = attrTuple.tuples.last()
        ctx.cInlinePrimitiveObject().forEach { primitiveCtx ->
            val cpo = buildInlinePrimitiveObject(primitiveCtx)
            // no default values in tuples (a default of the object is given by a `.default` block)
            if (cpo.hasDefaultValue) {
                reportError(primitiveCtx, AdlMessages.message("VDFTP", cpo.asString()))
                clearDefaultValue(cpo)
            }
            val position = primitiveTuple.count
            if (position < attrTuple.count) attrTuple.member(position).putChild(cpo)
            primitiveTuple.putMember(cpo)
        }
    }

    // ---------------------------------- Primitive constraints ----------------------------------
    //
    // These are ordinary functions, not visitor overrides: each one is a single leaf value fully
    // determined by its own context, so there's nothing for the object/attribute stacks above to
    // do here.

    private fun buildInlinePrimitiveObject(
        ctx: Cadl2Parser.CInlinePrimitiveObjectContext,
        nodeId: String = Adl2TermCodeTools.PRIMITIVE_NODE_ID
    ): CPrimitiveObject {
        ctx.cString()?.let { return buildCString(it, nodeId) }
        ctx.cTerminologyCode()?.let { return buildCTerminologyCode(it, nodeId) }
        ctx.cBoolean()?.let { return buildCBoolean(it, nodeId) }
        val orderedCtx = requireNotNull(ctx.cInlineOrderedObject()) { "cInlinePrimitiveObject matched no known alternative" }
        orderedCtx.cInteger()?.let { return buildCInteger(it, nodeId) }
        orderedCtx.cReal()?.let { return buildCReal(it, nodeId) }
        val temporalCtx = requireNotNull(orderedCtx.cInlineDTemporalObject()) { "cInlineOrderedObject matched no known alternative" }
        temporalCtx.cDate()?.let { return buildCDate(it, nodeId) }
        temporalCtx.cTime()?.let { return buildCTime(it, nodeId) }
        temporalCtx.cDateTime()?.let { return buildCDateTime(it, nodeId) }
        temporalCtx.cDuration()?.let { return buildCDuration(it, nodeId) }
        unexpectedTree(temporalCtx, "cInlineDTemporalObject matched no known alternative")
    }

    private fun buildCString(ctx: Cadl2Parser.CStringContext, nodeId: String): CString {
        val result = newCString(nodeId)
        val matcherCtx = ctx.stringMatcher()
        matcherCtx.DELIMITED_REGEX()?.let { result.addString(it.text) }
        matcherCtx.stringValues()?.stringValue()?.forEach { result.addString(unquoteString(it)) }
        ctx.assumedStringValue()?.let { result.setAssumedValue(unquoteString(it.stringValue())) }
        ctx.defaultStringValue()?.let { result.setDefaultValue(unquoteString(it.stringValue())) }
        return result
    }

    private fun buildCBoolean(ctx: Cadl2Parser.CBooleanContext, nodeId: String): CBoolean {
        val result = newCBoolean(nodeId)
        ctx.booleanMatcher().booleanValues().booleanValue().forEach { result.allowedValues.add(parseBoolean(it)) }
        ctx.assumedBooleanValue()?.let { result.setAssumedValue(parseBoolean(it.booleanValue())) }
        ctx.defaultBooleanValue()?.let { result.setDefaultValue(parseBoolean(it.booleanValue())) }
        return result
    }

    private fun buildCTerminologyCode(ctx: Cadl2Parser.CTerminologyCodeContext, nodeId: String): CTerminologyCode {
        val result = newCTerminologyCode(nodeId)
        val acCode = ctx.AC_CODE()?.text
        result.constraint = acCode ?: ctx.AT_CODE()?.text ?: ctx.text
        ctx.assumedTerminologyValue()?.let { result.assumedValue = it.AT_CODE().text }
        ctx.defaultTerminologyValue()?.let { result.defaultValue = it.AT_CODE().text }
        return result
    }

    private fun buildCInteger(ctx: Cadl2Parser.CIntegerContext, nodeId: String): CInteger {
        val result = newCInteger(nodeId)
        val matcherCtx = ctx.integerMatcher()
        matcherCtx.integerValues()?.integerValue()?.forEach { result.addValue(parseInt(it)) }
        matcherCtx.integerIntervals()?.integerInterval()?.forEach { result.addInterval(parseIntegerInterval(it.integerIntervalRange())) }
        ctx.assumedIntegerValue()?.let { result.setAssumedValue(parseInt(it.integerValue())) }
        ctx.defaultIntegerValue()?.let { result.setDefaultValue(parseInt(it.integerValue())) }
        return result
    }

    private fun buildCReal(ctx: Cadl2Parser.CRealContext, nodeId: String): CReal {
        val result = newCReal(nodeId)
        val matcherCtx = ctx.realMatcher()
        matcherCtx.realValues()?.realValue()?.forEach { result.addValue(parseReal(it)) }
        matcherCtx.realIntervals()?.realInterval()?.forEach { result.addInterval(parseRealInterval(it.realIntervalRange())) }
        ctx.assumedRealValue()?.let { result.setAssumedValue(parseReal(it.realValue())) }
        ctx.defaultRealValue()?.let { result.setDefaultValue(parseReal(it.realValue())) }
        return result
    }

    private fun buildCDate(ctx: Cadl2Parser.CDateContext, nodeId: String): CDate =
        newCDate(nodeId).also { result ->
            result.setPattern(ctx.dateMatcher().text)
            ctx.assumedDateValue()?.let { result.assumedValue = it.dateValue().text }
            ctx.defaultDateValue()?.let { result.defaultValue = it.dateValue().text }
        }

    private fun buildCTime(ctx: Cadl2Parser.CTimeContext, nodeId: String): CTime =
        newCTime(nodeId).also { result ->
            result.setPattern(ctx.timeMatcher().text)
            ctx.assumedTimeValue()?.let { result.assumedValue = it.timeValue().text }
            ctx.defaultTimeValue()?.let { result.defaultValue = it.timeValue().text }
        }

    private fun buildCDateTime(ctx: Cadl2Parser.CDateTimeContext, nodeId: String): CDateTime =
        newCDateTime(nodeId).also { result ->
            result.setPattern(ctx.dateTimeMatcher().text)
            ctx.assumedDateTimeValue()?.let { result.assumedValue = it.dateTimeValue().text }
            ctx.defaultDateTimeValue()?.let { result.defaultValue = it.dateTimeValue().text }
        }

    private fun buildCDuration(ctx: Cadl2Parser.CDurationContext, nodeId: String): CDuration =
        newCDuration(nodeId).also { result ->
            result.setPattern(ctx.durationMatcher().text)
            ctx.assumedDurationValue()?.let { result.assumedValue = it.durationValue().text }
            ctx.defaultDurationValue()?.let { result.defaultValue = it.durationValue().text }
        }

    /** Remove the default value of [cpo]. */
    private fun clearDefaultValue(cpo: CPrimitiveObject) {
        when (cpo) {
            is CString -> cpo.setDefaultValue(null)
            is CBoolean -> cpo.setDefaultValue(null)
            is CTerminologyCode -> cpo.defaultValue = null
            is CInteger -> cpo.setDefaultValue(null)
            is CReal -> cpo.setDefaultValue(null)
            is CTemporal -> cpo.defaultValue = null
        }
    }

    // -------- Default values of complex objects --------

    /**
     * The default value of [owner] (`.default matches {...}`, [ctx]): an object of its RM type,
     * with an attribute for each one given, holding a single value, or an object (of the RM type
     * given) of such attributes. Its RM types and properties are checked with the definition
     * (phase 2), its values against the constraints of [owner] once flat (phase 3). A container
     * attribute is reported (VDFCN), since a single value can't give it; a repeated one too (VCATU).
     */
    private fun buildDefaultBlock(ctx: Cadl2Parser.DefaultBlockContext, owner: CComplexObject): CComplexObject =
        buildDefaultObject(owner.rmTypeName, ctx.defaultAttribute(), owner.nodeId)

    private fun buildDefaultObject(rmTypeName: String, attributes: List<Cadl2Parser.DefaultAttributeContext>, ownerNodeId: String): CComplexObject {
        val result = CComplexObject(rmTypeName, Adl2TermCodeTools.PRIMITIVE_NODE_ID)
        attributes.forEach { attrCtx ->
            val name = attrCtx.rmAttributeId().text
            val isContainer = bmmModel.hasTypeClassDefinition(rmTypeName) && bmmModel.hasFlatProperty(rmTypeName, name) &&
                bmmModel.propertyDefinition(rmTypeName, name).isContainer
            when {
                result.hasAttribute(name) -> reportError(attrCtx, AdlMessages.message("VCATU", name))
                isContainer -> reportError(attrCtx, AdlMessages.message("VDFCN", ownerNodeId, name))
                else -> {
                    val value: CObject = attrCtx.defaultObject()?.let { it -> buildDefaultObject(it.rmTypeId().text, it.defaultAttribute(), ownerNodeId) }
                        ?: buildDefaultPrimitive(requireNotNull(attrCtx.primitiveValue()) { "defaultAttribute with no value" }, rmTypeName, name)
                    result.putAttribute(CAttribute.makeSingle(name).also { it -> it.putChild(value) })
                }
            }
        }
        return result
    }

    /**
     * A single value [ctx] of the attribute [attrName] of a default object of RM type
     * [rmTypeName], as a primitive constraint of that value: an integer is a [CReal] if the
     * property is real (`magnitude matches {0}`); a term code a [CTerminologyCode] of the code.
     */
    private fun buildDefaultPrimitive(ctx: Cadl2Parser.PrimitiveValueContext, rmTypeName: String, attrName: String): CPrimitiveObject {
        val propertyType = rmTypeName.takeIf { it -> bmmModel.hasTypeClassDefinition(it) && bmmModel.hasFlatProperty(it, attrName) }
            ?.let { it -> bmmModel.effectivePropertyType(it, attrName) }
        ctx.stringValue()?.let { return CString().also { it2 -> it2.addString(unquoteString(it)) } }
        ctx.integerValue()?.let { it ->
            return when (propertyType) {
                in REAL_TYPE_NAMES -> CReal().also { it2 -> it2.addValue(BigDecimal(parseInt(it))) }
                else -> CInteger().also { it2 -> it2.addValue(parseInt(it)) }
            }
        }
        ctx.realValue()?.let { return CReal().also { it2 -> it2.addValue(parseReal(it)) } }
        ctx.booleanValue()?.let { return CBoolean().also { it2 -> it2.allowedValues.add(parseBoolean(it)) } }
        ctx.characterValue()?.let { return CString().also { it2 -> it2.addString(it.text.removeSurrounding("'")) } }
        ctx.termCodeValue()?.let { return CTerminologyCode().also { it2 -> it2.constraint = it.text.removePrefix("[").removeSuffix("]") } }
        ctx.dateValue()?.let { return CDate().also { it2 -> it2.setPattern(it.text) } }
        ctx.timeValue()?.let { return CTime().also { it2 -> it2.setPattern(it.text) } }
        ctx.dateTimeValue()?.let { return CDateTime().also { it2 -> it2.setPattern(it.text) } }
        ctx.durationValue()?.let { return CDuration().also { it2 -> it2.setPattern(it.text) } }
        unexpectedTree(ctx, "primitiveValue matched no known alternative")
    }

    private fun newCString(nodeId: String): CString = if (nodeId == Adl2TermCodeTools.PRIMITIVE_NODE_ID) CString() else CString.makeIdentifiedDefault(nodeId)
    private fun newCBoolean(nodeId: String): CBoolean = if (nodeId == Adl2TermCodeTools.PRIMITIVE_NODE_ID) CBoolean() else CBoolean.makeIdentifiedDefault(nodeId)
    private fun newCTerminologyCode(nodeId: String): CTerminologyCode =
        if (nodeId == Adl2TermCodeTools.PRIMITIVE_NODE_ID) CTerminologyCode() else CTerminologyCode.makeIdentifiedDefault(nodeId)
    private fun newCInteger(nodeId: String): CInteger = if (nodeId == Adl2TermCodeTools.PRIMITIVE_NODE_ID) CInteger() else CInteger.makeIdentifiedDefault(nodeId)
    private fun newCReal(nodeId: String): CReal = if (nodeId == Adl2TermCodeTools.PRIMITIVE_NODE_ID) CReal() else CReal.makeIdentifiedDefault(nodeId)
    private fun newCDate(nodeId: String): CDate = if (nodeId == Adl2TermCodeTools.PRIMITIVE_NODE_ID) CDate() else CDate.makeIdentifiedDefault(nodeId)
    private fun newCTime(nodeId: String): CTime = if (nodeId == Adl2TermCodeTools.PRIMITIVE_NODE_ID) CTime() else CTime.makeIdentifiedDefault(nodeId)
    private fun newCDateTime(nodeId: String): CDateTime = if (nodeId == Adl2TermCodeTools.PRIMITIVE_NODE_ID) CDateTime() else CDateTime.makeIdentifiedDefault(nodeId)
    private fun newCDuration(nodeId: String): CDuration = if (nodeId == Adl2TermCodeTools.PRIMITIVE_NODE_ID) CDuration() else CDuration.makeIdentifiedDefault(nodeId)

    private fun unquoteString(ctx: Cadl2Parser.StringValueContext): String {
        val text = requireNotNull(ctx.STRING() ?: ctx.STRING_LIT()) { "stringValue matched neither STRING nor STRING_LIT" }.text
        return text.substring(1, text.length - 1)
    }

    private fun parseBoolean(ctx: Cadl2Parser.BooleanValueContext): Boolean = ctx.SYM_TRUE() != null

    private fun parseInt(ctx: Cadl2Parser.IntegerValueContext): Int =
        if (ctx.SCI_INTEGER() != null) ctx.text.toDouble().toInt() else ctx.text.toInt()

    private fun parseIntegerInterval(ctx: Cadl2Parser.IntegerIntervalRangeContext): ValueInterval<Int> {
        val values = ctx.integerValue()
        return when {
            values.size == 2 && ctx.SYM_PLUS_OR_MINUS() != null -> {
                val centre = parseInt(values[0])
                val tolerance = parseInt(values[1])
                ValueInterval(centre - tolerance, centre + tolerance)
            }
            values.size == 2 -> ValueInterval(parseInt(values[0]), parseInt(values[1]), lowerIncluded = ctx.SYM_GT() == null, upperIncluded = ctx.SYM_LT() == null)
            else -> boundedByRelop(ctx.relop(), parseInt(values[0]))
        }
    }

    private fun parseReal(ctx: Cadl2Parser.RealValueContext): BigDecimal =
        if (ctx.REAL_PERCENT() != null) BigDecimal(ctx.text.removeSuffix("%")).divide(BigDecimal(100)) else BigDecimal(ctx.text)

    private fun parseRealInterval(ctx: Cadl2Parser.RealIntervalRangeContext): ValueInterval<BigDecimal> {
        val values = ctx.realValue()
        return when {
            values.size == 2 && ctx.SYM_PLUS_OR_MINUS() != null -> {
                val centre = parseReal(values[0])
                val tolerance = parseReal(values[1])
                ValueInterval(centre - tolerance, centre + tolerance)
            }
            values.size == 2 -> ValueInterval(parseReal(values[0]), parseReal(values[1]), lowerIncluded = ctx.SYM_GT() == null, upperIncluded = ctx.SYM_LT() == null)
            else -> boundedByRelop(ctx.relop(), parseReal(values[0]))
        }
    }

    private fun <T : Comparable<T>> boundedByRelop(relopCtx: Cadl2Parser.RelopContext?, value: T): ValueInterval<T> = when {
        relopCtx == null -> ValueInterval.point(value)
        relopCtx.SYM_GE() != null -> ValueInterval(value, null)
        relopCtx.SYM_GT() != null -> ValueInterval(value, null, lowerIncluded = false)
        relopCtx.SYM_LE() != null -> ValueInterval(null, value)
        else -> ValueInterval(null, value, upperIncluded = false)
    }

    // -------- Error reporting --------

    private fun sourceLine(ctx: ParserRuleContext): Int = ctx.start?.line ?: -1

    private fun reportError(ctx: ParserRuleContext, msg: String) {
        statusReporter.reportError(sourceArtefactMetatype, sourceArtefactPath, sourceLine(ctx), msg)
    }

    /**
     * The parse tree has a shape this visitor doesn't handle - a toolchain bug rather than an
     * archetype content error, so it aborts the build of this tree (see [ArchetypeMaterializer],
     * which records it against the archetype).
     */
    private fun unexpectedTree(ctx: ParserRuleContext, msg: String): Nothing {
        error("$sourceArtefactPath:${sourceLine(ctx)} $msg")
    }

    private companion object {
        /** The RM types of real numbers, for integer values given for them in default values. */
        val REAL_TYPE_NAMES: Set<String> = setOf("Real", "Double", "Decimal", "Real32", "Real64")
    }

    private fun reportWarning(ctx: ParserRuleContext, msg: String) {
        statusReporter.reportWarning(sourceArtefactMetatype, sourceArtefactPath, sourceLine(ctx), msg)
    }

    override fun defaultResult() {}
}
