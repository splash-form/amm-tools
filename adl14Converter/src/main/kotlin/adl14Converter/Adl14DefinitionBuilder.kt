package org.splashform.adl14Converter

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.antlr.v4.kotlinruntime.CharStreams
import org.splashform.adl14Coding.Adl14CodeConverter
import org.splashform.adl14Converter.generated.Cadl14Parser
import org.splashform.adl2Parser.OdinShredderListener
import org.splashform.adl2Shredder.OdinJsonConverter
import org.splashform.adl2Shredder.OdinReader
import org.splashform.amm2Validator.AmmValidationContext
import org.splashform.amm2Validator.ArchetypePathAnalyser
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.amm2Validator.computedPropertyDefinition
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
import org.splashform.aom2.model.primitive.CBoolean
import org.splashform.aom2.model.primitive.CDate
import org.splashform.aom2.model.primitive.CDateTime
import org.splashform.aom2.model.primitive.CDuration
import org.splashform.aom2.model.primitive.CInteger
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.primitive.CReal
import org.splashform.aom2.model.primitive.CString
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.model.primitive.CTime
import org.splashform.aom2.model.primitive.ValueInterval
import org.splashform.bmmModel.metaModel.feature.BmmContainerProperty
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.bmmModel.metaModel.type.BmmContainerType
import org.splashform.terminology.TerminologyAccess
import java.math.BigDecimal
import java.util.Collections
import java.util.IdentityHashMap

/**
 * Builds the ADL 2 definition (an AOM 2 [CComplexObject] tree, with ADL 2 codes: see
 * [Adl14Codes]) of an ADL 1.4 archetype from its cADL 1.4 parse tree, converting as the Archie
 * converter does:
 *
 *  - node ids are converted to id-codes; an object with no node id (other than a primitive
 *    object) is given a new one, once the whole tree is built (so that the codes created for
 *    term constraints come first, as in Archie), with a term "(synthesised)" if it is under a
 *    multiple-valued attribute;
 *  - term code constraints are converted by [Adl14TermConstraintConverter];
 *  - `C_DV_QUANTITY <...>` becomes a `DV_QUANTITY` object, with `property` (a bound code),
 *    `magnitude`, `units` and `precision` constraints for a single item of its `list`, else a
 *    tuple of them; ordinals (`0|[local::at0003], ...`) become a `DV_ORDINAL` (`DV_SCALE` if any
 *    value is real) object with a `[value, symbol]` tuple;
 *  - an object with no occurrences under a multiple-valued attribute is given `{1..1}` (the
 *    ADL 1.4 default), and then any occurrences, existence or cardinality the same as the RM
 *    default is removed; `CLUSTER.items` cardinality `{0..*}` becomes `{1..*}`; an attribute
 *    with no constraint left (`matches {*}`) is removed;
 *  - the units of `C_DV_QUANTITY` are checked against the units repository (see [checkUnits]);
 *  - the archetype id regexes of slots get any minor version (`\.v1` -> `\.v1\..*`);
 *  - the node ids of objects under single-valued attributes whose terms are `@ internal @` are
 *    listed in [internalCodes], so that their terms are left out of the terminology.
 *
 * Problems are added to [messages].
 */
class Adl14DefinitionBuilder(
    rmModel: BmmModel,
    codes: Adl14Codes,
    terminology: Adl14TerminologyBuilder,
    termConstraints: Adl14TermConstraintConverter,
    messages: Adl14ConversionMessages,
    parent: Adl14Conversion? = null,
    terminologyAccess: TerminologyAccess? = null
) {

    /** The units repository, for checking the units of quantities, if there is one. */
    private val units: TerminologyAccess? = terminologyAccess?.takeIf { it -> it.units.isValid }

    /**
     * The conversion of the specialisation parent, if any: its saved (flat) form, with ADL 2
     * codes, and the ADL 1.4 codes of its lineage, for the codes of the objects with none (see
     * [assignNewNodeIds]) and of new value sets (see [specialiseValueSets]).
     */
    private val parent: Adl14Conversion? = parent

    private val parentArchetype: AuthoredArchetype? = parent?.archetype

    private val parentDepth: Int = (parentArchetype?.specialisationDepth ?: -1)

    private val rmModel: BmmModel = rmModel

    private val codes: Adl14Codes = codes

    private val terminology: Adl14TerminologyBuilder = terminology

    private val termConstraints: Adl14TermConstraintConverter = termConstraints

    private val messages: Adl14ConversionMessages = messages

    /** Node ids (ADL 2) of objects under single-valued attributes whose terms are `@ internal @`. */
    val internalCodes: MutableSet<String> = linkedSetOf()

    /** Objects with no node id in the source, given a placeholder id, in tree order. */
    private val uncodedObjects: MutableList<CObject> = mutableListOf()

    private var placeholderCount: Int = 0

    // ---- Build ----

    fun build(ctx: Cadl14Parser.CRootObjectContext): CComplexObject {
        val root = buildComplexObject(ctx.cComplexObject(), null)
        assignNewNodeIds(root)
        if (parentArchetype != null) {
            specialiseValueSets(root)
            keepParentSlotIds(root)
        }
        applyRmDefaults(root)
        findInternalCodes(root)
        return root
    }

    private fun buildComplexObject(ctx: Cadl14Parser.CComplexObjectContext, parentAttr: CAttribute?): CComplexObject {
        val obj = newComplexObject(ctx.cObjectType())
        // attach early, so that the converters can find the nodes above
        parentAttr?.putChild(obj)
        ctx.cAttributes()?.cAttribute()?.forEach { attrCtx -> buildAttribute(attrCtx, obj) }
        return obj
    }

    private fun newComplexObject(ctx: Cadl14Parser.CObjectTypeContext): CComplexObject {
        val obj = CComplexObject(ctx.rmTypeId().text, nodeIdOf(ctx.nodeId()))
        ctx.cOccurrences()?.let { it -> obj.setOccurrences(MultiplicityInterval.makeFromString(it.multiplicity().text)) }
        if (ctx.nodeId() == null) uncodedObjects.add(obj)
        return obj
    }

    /** The ADL 2 node id of [ctx], or a placeholder (replaced by [assignNewNodeIds]) if none. */
    private fun nodeIdOf(ctx: Cadl14Parser.NodeIdContext?): String =
        ctx?.let { it -> codes.nodeId(it.nodeIdCode().text) } ?: "id${PLACEHOLDER_BASE + placeholderCount++}"

    private fun buildAttribute(ctx: Cadl14Parser.CAttributeContext, obj: CComplexObject) {
        val existence = ctx.cExistence()?.let { it -> MultiplicityInterval.makeFromString(it.existence().text) }
        val cardinality = ctx.cCardinality()?.let { it -> Cardinality.makeFromString(it.cardinality().text) }
        val path = ctx.adlPath()?.text?.let { it -> Adl14CodeConverter.convertPathCodes(it) }
        val name = ctx.rmAttributeId()?.text ?: path!!.substringAfterLast("/")
        val propertyPath = path ?: name
        if (obj.hasAttribute(propertyPath)) {
            messages.error("duplicate attribute $propertyPath of ${obj.rmTypeName}[${obj.nodeId}]")
            return
        }
        val computedProperty = if (path == null) rmModel.computedPropertyDefinition(obj.rmTypeName, name) else null
        val isMultiple = when {
            rmModel.hasTypeClassDefinition(obj.rmTypeName) && rmModel.hasPropertyPath(obj.rmTypeName, propertyPath) ->
                rmModel.propertyAtPath(obj.rmTypeName, propertyPath).isContainer
            computedProperty != null -> {
                messages.warning("constraint on the computed property $name of ${obj.rmTypeName}")
                computedProperty.bmmType is BmmContainerType
            }
            else -> {
                messages.error("attribute $propertyPath not in the RM type ${obj.rmTypeName}")
                cardinality != null
            }
        }
        val attr = if (isMultiple) CAttribute.makeMultiple(name, existence, cardinality) else CAttribute.makeSingle(name, existence)
        if (path != null && path.contains("/"))
            path.substringBeforeLast("/").takeIf { it -> it.isNotEmpty() }?.let { it -> attr.setDifferentialPath(it) }
        obj.putAttribute(attr)

        val body = ctx.cAttributeBody() ?: return
        when {
            body.cAttributeDef() != null -> body.cAttributeDef()!!.cRegularObjectOrdered().forEach { orderedCtx ->
                orderedCtx.siblingOrder()?.let { _ -> messages.warning("sibling order of ${obj.rmTypeName}.$name dropped") }
                buildRegularObject(orderedCtx.cRegularObject(), attr, obj)
            }
            body.cInlinePrimitiveObject() != null -> buildPrimitive(body.cInlinePrimitiveObject()!!, obj)?.let { it -> attr.putChild(it) }
            body.cOrdinal() != null -> buildOrdinal(body.cOrdinal()!!, attr)
        }
    }

    private fun buildRegularObject(ctx: Cadl14Parser.CRegularObjectContext, attr: CAttribute, owner: CComplexObject) {
        when {
            ctx.cComplexObject() != null -> buildComplexObject(ctx.cComplexObject()!!, attr)
            ctx.cObjectType() != null -> attr.putChild(newComplexObject(ctx.cObjectType()!!))
            ctx.archetypeSlot() != null -> attr.putChild(buildSlot(ctx.archetypeSlot()!!))
            ctx.cComplexObjectProxy() != null -> attr.putChild(buildProxy(ctx.cComplexObjectProxy()!!))
            ctx.cArchetypeRoot() != null -> attr.putChild(buildArchetypeRoot(ctx.cArchetypeRoot()!!))
            ctx.cDomainType() != null -> buildDomainType(ctx.cDomainType()!!, attr, owner)
            ctx.cOrdinal() != null -> buildOrdinal(ctx.cOrdinal()!!, attr)
        }
    }

    private fun buildSlot(ctx: Cadl14Parser.ArchetypeSlotContext): ArchetypeSlot {
        val slot = ArchetypeSlot(ctx.rmTypeId().text, nodeIdOf(ctx.nodeId()))
        if (ctx.nodeId() == null) uncodedObjects.add(slot)
        if (ctx.SYM_CLOSED() != null)
            slot.isClosed = true
        ctx.cOccurrences()?.let { it -> slot.setOccurrences(MultiplicityInterval.makeFromString(it.multiplicity().text)) }
        ctx.cIncludes()?.let { it -> slot.setIncludes(it.archetypeIdConstraint().map { c -> slotAssertion(c) }) }
        ctx.cExcludes()?.let { it -> slot.setExcludes(it.archetypeIdConstraint().map { c -> slotAssertion(c) }) }
        return slot
    }

    /** A slot assertion, the regex of an archetype id with any minor version (`\.v1` -> `\.v1\..*`). */
    private fun slotAssertion(ctx: Cadl14Parser.ArchetypeIdConstraintContext): Assertion {
        val regex = ctx.DELIMITED_REGEX().text
        val pattern = regex.substring(1, regex.length - 1)
        val adl2Regex = regex.first() + VERSION_END_REGEX.replace(pattern) { m -> m.groupValues[1] + "\\..*" + m.groupValues[2] } + regex.last()
        return Assertion(sourceText = "${ctx.rmRelPath().text} matches {$adl2Regex}", tag = ctx.rmRelPath().text)
    }

    private fun buildProxy(ctx: Cadl14Parser.CComplexObjectProxyContext): CComplexObjectProxy {
        val proxy = CComplexObjectProxy(ctx.rmTypeId().text, nodeIdOf(ctx.nodeId()), Adl14CodeConverter.convertPathCodes(ctx.adlPath().text))
        if (ctx.nodeId() == null) uncodedObjects.add(proxy)
        ctx.cOccurrences()?.let { it -> proxy.setOccurrences(MultiplicityInterval.makeFromString(it.multiplicity().text)) }
        return proxy
    }

    private fun buildArchetypeRoot(ctx: Cadl14Parser.CArchetypeRootContext): CArchetypeRoot {
        val ref = (ctx.ARCHETYPE_REF() ?: ctx.ARCHETYPE_HRID())?.text ?: ""
        val root = CArchetypeRoot(ctx.rmTypeId().text, codes.nodeId(ctx.nodeIdCode().text), ref)
        ctx.cOccurrences()?.let { it -> root.setOccurrences(MultiplicityInterval.makeFromString(it.multiplicity().text)) }
        return root
    }

    // ---- Domain types ----

    /** `C_DV_QUANTITY <...>`; other domain types are not converted (reported). */
    private fun buildDomainType(ctx: Cadl14Parser.CDomainTypeContext, attr: CAttribute, owner: CComplexObject) {
        val text = ctx.C_DOMAIN_TYPE().text
        val typeName = text.substringBefore("<").trim()
        if (typeName != C_DV_QUANTITY) {
            messages.error("domain type $typeName not converted")
            return
        }
        val odinText = text.substring(text.indexOf('<'))
        val odin = (if (odinText.drop(1).dropLast(1).isBlank()) JsonObject(emptyMap()) else readOdin(odinText)) ?: run {
            messages.error("ODIN of $typeName not readable: ${odinText.replace(Regex("\\s+"), " ").take(300)}")
            return
        }
        val quantity = CComplexObject(DV_QUANTITY, "id${PLACEHOLDER_BASE + placeholderCount++}")
        uncodedObjects.add(quantity)
        attr.putChild(quantity)

        val items = (odin["list"] as? JsonObject)?.values?.mapNotNull { it -> it as? JsonObject } ?: emptyList()
        checkUnits(stringOf(odin, "property"), items.mapNotNull { it -> stringOf(it, "units") }, attr.path)

        (odin["property"] as? JsonPrimitive)?.contentOrNull?.let { property ->
            val constraint = Adl14TermCodeConstraint.parse(property)
            termConstraints.convert(constraint, quantity)?.let { (code, _) ->
                quantity.putAttribute(CAttribute.makeSingle("property").also { it -> it.putChild(CTerminologyCode().also { c -> c.constraint = code }) })
            }
        }
        val assumed = odin["assumed_value"] as? JsonObject
        when {
            items.size == 1 -> {
                val item = items[0]
                stringOf(item, "magnitude")?.let { it ->
                    quantity.putAttribute(CAttribute.makeSingle("magnitude").also { a -> a.putChild(realConstraint(it, stringOf(assumed, "magnitude"))) })
                }
                stringOf(item, "units")?.let { it ->
                    quantity.putAttribute(CAttribute.makeSingle("units").also { a -> a.putChild(stringConstraint(it, stringOf(assumed, "units"))) })
                }
                stringOf(item, "precision")?.let { it ->
                    quantity.putAttribute(CAttribute.makeSingle("precision").also { a -> a.putChild(integerConstraint(it, stringOf(assumed, "precision"))) })
                }
            }
            items.size > 1 -> {
                val members = QUANTITY_TUPLE_MEMBERS.filter { member -> items.any { it -> stringOf(it, member) != null } }
                val tuple = CAttributeTuple()
                members.forEach { member -> tuple.putMember(CAttribute.makeSingle(member)) }
                items.forEach { item ->
                    tuple.addTuple()
                    val row = tuple.tuples.last()
                    members.forEachIndexed { i, member ->
                        val value = stringOf(item, member)
                        val cpo = when (member) {
                            "magnitude" -> realConstraint(value ?: "|>=0.0|", null)
                            "units" -> stringConstraint(value ?: "/.*/", null)
                            else -> integerConstraint(value ?: "|>=0|", null)
                        }
                        tuple.member(i).putChild(cpo)
                        row.putMember(cpo)
                    }
                }
                tuple.members.forEach { it -> quantity.putAttribute(it) }
                quantity.putAttributeTuple(tuple)
                if (assumed != null) messages.warning("assumed value of $C_DV_QUANTITY with several items dropped (${owner.rmTypeName}[${owner.nodeId}])")
            }
        }
    }

    /**
     * Check the [unitSymbols] of a `C_DV_QUANTITY` at [path] against the units repository, if
     * there is one: its [property] (`[openehr::122]`) must be a property of the repository, and
     * each unit (a UCUM code, or a symbol of the repository) a unit of it; with no property, each
     * unit must be a unit of some property.
     * Problems are reported as warnings, naming the properties a unit is of, if any.
     */
    private fun checkUnits(property: String?, unitSymbols: List<String>, path: String) {
        val access = units ?: return
        val propertyCode = property?.let { it -> Adl14TermCodeConstraint.parse(it) }
            ?.takeIf { it -> it.terminologyId.equals(TerminologyAccess.OPENEHR, ignoreCase = true) }?.codes?.firstOrNull()
        val measurableProperty = propertyCode?.let { it -> access.property(it) }
        if (property != null && measurableProperty == null)
            messages.warning("$C_DV_QUANTITY at $path: property $property not in the units repository")
        val allUnits = access.units.units.values.flatten()
        unitSymbols.forEach { symbol ->
            // archetypes give UCUM codes (e.g. mm[Hg], ug), the repository both those and display symbols (μg)
            val propertiesOfSymbol = allUnits.filter { it -> it.symbol == symbol || sameUcum(it.ucum, symbol) }.map { it -> it.property }.distinct()
            when {
                measurableProperty != null && measurableProperty !in propertiesOfSymbol ->
                    messages.warning("$C_DV_QUANTITY at $path: units \"$symbol\" not a unit of $measurableProperty ($property)" +
                        unitOf(propertiesOfSymbol))
                measurableProperty == null && propertiesOfSymbol.isEmpty() ->
                    messages.warning("$C_DV_QUANTITY at $path: units \"$symbol\" not in the units repository")
            }
        }
    }

    /**
     * True if the UCUM codes [a] and [b] are the same unit: the same, or the same without their
     * annotations (`dB[SPL]{SPL}` and `dB[SPL]`), with `1/x` the same as `/x`.
     */
    private fun sameUcum(a: String, b: String): Boolean =
        a.isNotEmpty() && (a == b || normalisedUcum(a) == normalisedUcum(b))

    private fun normalisedUcum(code: String): String =
        UCUM_ANNOTATION_REGEX.replace(code, "").let { it -> if (it.startsWith("1/")) it.substring(1) else it }

    /** The properties a unit is of, for a message; empty if none. */
    private fun unitOf(properties: List<Any>): String =
        if (properties.isEmpty()) "; not in the units repository" else "; a unit of ${properties.joinToString()}"

    /** An ordinal constraint, as a `DV_ORDINAL` (or `DV_SCALE`) object with a `[value, symbol]` tuple. */
    private fun buildOrdinal(ctx: Cadl14Parser.COrdinalContext, attr: CAttribute) {
        val isScale = ctx.ordinalTerm().any { it -> it.realValue() != null }
        val ordinal = CComplexObject(if (isScale) DV_SCALE else DV_ORDINAL, "id${PLACEHOLDER_BASE + placeholderCount++}")
        uncodedObjects.add(ordinal)
        attr.putChild(ordinal)
        val tuple = CAttributeTuple()
        tuple.putMember(CAttribute.makeSingle("value"))
        tuple.putMember(CAttribute.makeSingle("symbol"))
        ctx.ordinalTerm().forEach { termCtx ->
            tuple.addTuple()
            val row = tuple.tuples.last()
            val value: CPrimitiveObject = termCtx.integerValue()?.let { it -> CInteger().also { c -> c.addValue(it.text.toInt()) } }
                ?: CReal().also { c -> c.addValue(BigDecimal(termCtx.realValue()!!.text)) }
            val constraint = Adl14TermCodeConstraint.parse(termCtx.TERM_CODE_CONSTRAINT().text)
            val symbol = CTerminologyCode().also { c -> c.constraint = termConstraints.convert(constraint, ordinal)?.first ?: "" }
            listOf(value, symbol).forEachIndexed { i, cpo ->
                tuple.member(i).putChild(cpo)
                row.putMember(cpo)
            }
        }
        tuple.members.forEach { it -> ordinal.putAttribute(it) }
        ordinal.putAttributeTuple(tuple)
        ctx.assumedOrdinalValue()?.let { _ -> messages.warning("assumed value of ordinal ${attr.rmAttributeName} dropped") }
    }

    // ---- Primitive constraints ----

    private fun buildPrimitive(ctx: Cadl14Parser.CInlinePrimitiveObjectContext, owner: CComplexObject): CPrimitiveObject? {
        ctx.cString()?.let { return buildCString(it) }
        ctx.cTerminologyCode()?.let { return buildCTerminologyCode(it, owner) }
        ctx.cBoolean()?.let { return buildCBoolean(it) }
        val orderedCtx = ctx.cInlineOrderedObject() ?: return null
        orderedCtx.cInteger()?.let { return buildCInteger(it) }
        orderedCtx.cReal()?.let { return buildCReal(it) }
        val temporalCtx = orderedCtx.cInlineDTemporalObject() ?: return null
        temporalCtx.cDate()?.let { return CDate().also { r -> r.setPattern(it.dateMatcher().text); it.assumedDateValue()?.let { a -> r.assumedValue = a.dateValue().text } } }
        temporalCtx.cTime()?.let { return CTime().also { r -> r.setPattern(it.timeMatcher().text); it.assumedTimeValue()?.let { a -> r.assumedValue = a.timeValue().text } } }
        temporalCtx.cDateTime()?.let { return CDateTime().also { r -> r.setPattern(it.dateTimeMatcher().text); it.assumedDateTimeValue()?.let { a -> r.assumedValue = a.dateTimeValue().text } } }
        temporalCtx.cDuration()?.let { return CDuration().also { r -> r.setPattern(it.durationMatcher().text); it.assumedDurationValue()?.let { a -> r.assumedValue = a.durationValue().text } } }
        return null
    }

    private fun buildCTerminologyCode(ctx: Cadl14Parser.CTerminologyCodeContext, owner: CComplexObject): CTerminologyCode? {
        val acCode = (ctx.AC_CODE() ?: ctx.ADL14_AC_CODE())?.text
        if (acCode != null)
            return CTerminologyCode().also { it -> it.constraint = termConstraints.localCode(acCode) }
        val constraint = Adl14TermCodeConstraint.parse(ctx.TERM_CODE_CONSTRAINT()!!.text)
        val (code, assumed) = termConstraints.convert(constraint, owner) ?: return null
        return CTerminologyCode().also { it ->
            it.constraint = code
            it.assumedValue = assumed
        }
    }

    private fun buildCString(ctx: Cadl14Parser.CStringContext): CString {
        val result = CString()
        ctx.stringMatcher().DELIMITED_REGEX()?.let { result.addString(it.text) }
        ctx.stringMatcher().stringValues()?.stringValue()?.forEach { it -> result.addString(unquote(it.text)) }
        ctx.assumedStringValue()?.let { it -> result.setAssumedValue(unquote(it.stringValue().text)) }
        return result
    }

    private fun buildCBoolean(ctx: Cadl14Parser.CBooleanContext): CBoolean {
        val result = CBoolean()
        ctx.booleanMatcher().booleanValues().booleanValue().forEach { it -> result.allowedValues.add(it.SYM_TRUE() != null) }
        ctx.assumedBooleanValue()?.let { it -> result.setAssumedValue(it.booleanValue().SYM_TRUE() != null) }
        return result
    }

    private fun buildCInteger(ctx: Cadl14Parser.CIntegerContext): CInteger {
        val result = CInteger()
        ctx.integerMatcher().integerValues()?.integerValue()?.forEach { it -> result.addValue(parseInt(it.text)) }
        ctx.integerMatcher().integerIntervals()?.integerInterval()?.forEach { it -> result.addInterval(intervalOf(it.integerIntervalRange().text) { s -> parseInt(s) }) }
        ctx.assumedIntegerValue()?.let { it -> result.setAssumedValue(parseInt(it.integerValue().text)) }
        return result
    }

    private fun buildCReal(ctx: Cadl14Parser.CRealContext): CReal {
        val result = CReal()
        ctx.realMatcher().realValues()?.realValue()?.forEach { it -> result.addValue(BigDecimal(it.text)) }
        ctx.realMatcher().realIntervals()?.realInterval()?.forEach { it -> result.addInterval(intervalOf(it.realIntervalRange().text) { s -> BigDecimal(s) }) }
        ctx.assumedRealValue()?.let { it -> result.setAssumedValue(BigDecimal(it.realValue().text)) }
        return result
    }

    /** A real constraint from ODIN interval or value text, e.g. `|0.0..1000.0|`. */
    private fun realConstraint(text: String, assumed: String?): CReal = CReal().also { it ->
        it.addInterval(intervalOf(text.trim().trim('|')) { s -> BigDecimal(s) })
        assumed?.let { a -> it.setAssumedValue(BigDecimal(a)) }
    }

    private fun integerConstraint(text: String, assumed: String?): CInteger = CInteger().also { it ->
        it.addInterval(intervalOf(text.trim().trim('|')) { s -> parseInt(s) })
        assumed?.let { a -> it.setAssumedValue(parseInt(a)) }
    }

    private fun stringConstraint(text: String, assumed: String?): CString = CString().also { it ->
        it.addString(text)
        assumed?.let { a -> it.setAssumedValue(a) }
    }

    /** An interval from its text without the delimiting `|`: `a..b`, `>a..<b`, `>=a`, `<a`, `a`, `a+/-b`. */
    private fun <T : Comparable<T>> intervalOf(rangeText: String, parse: (String) -> T): ValueInterval<T> {
        val text = rangeText.trim().trim('|').trim()
        return when {
            text.contains("..") -> {
                val lower = text.substringBefore("..").trim()
                val upper = text.substringAfter("..").trim()
                ValueInterval(parse(lower.removePrefix(">")), parse(upper.removePrefix("<")),
                    lowerIncluded = !lower.startsWith(">"), upperIncluded = !upper.startsWith("<"))
            }
            text.contains("+/-") -> {
                val centre = parse(text.substringBefore("+/-").trim())
                val tolerance = parse(text.substringAfter("+/-").trim())
                @Suppress("UNCHECKED_CAST")
                when (centre) {
                    is Int -> ValueInterval((centre - (tolerance as Int)) as T, (centre + tolerance) as T)
                    else -> ValueInterval(((centre as BigDecimal) - (tolerance as BigDecimal)) as T, (centre + tolerance) as T)
                }
            }
            text.startsWith(">=") -> ValueInterval(parse(text.substring(2).trim()), null)
            text.startsWith("<=") -> ValueInterval(null, parse(text.substring(2).trim()))
            text.startsWith(">") -> ValueInterval(parse(text.substring(1).trim()), null, lowerIncluded = false)
            text.startsWith("<") -> ValueInterval(null, parse(text.substring(1).trim()), upperIncluded = false)
            else -> ValueInterval.point(parse(text))
        }
    }

    private fun parseInt(text: String): Int = text.trim().removePrefix("+").let { it -> it.toIntOrNull() ?: it.toDouble().toInt() }

    private fun unquote(text: String): String = text.substring(1, text.length - 1)

    private fun stringOf(obj: JsonObject?, key: String): String? = (obj?.get(key) as? JsonPrimitive)?.contentOrNull

    private fun readOdin(text: String): JsonObject? {
        val reader = OdinReader(logging = false, keepAntlrErrors = false)
        reader.read(CharStreams.fromString(text), "domain type", 0, OdinShredderListener())
        val tree = reader.resultTree
        return if (reader.errors.hasNoErrors() && tree != null) OdinJsonConverter.toJson(tree) as? JsonObject else null
    }

    // ---- Node ids ----

    /**
     * Give the objects with no node id ones, in tree order. In a specialised archetype, an object
     * matching an object of the parent (see [parentMatch]) takes its id if it has the same RM type
     * and is the only one in its attribute to do so; else (redefining it into another type, or
     * into several objects) a specialisation of its id. Any other object gets a new id, with a
     * term under a multiple-valued attribute.
     */
    private fun assignNewNodeIds(root: CComplexObject) {
        // identity sets: the hash codes of nodes are those of their paths, which change as ids are assigned
        val taken = IdentityHashMap<CAttribute, MutableSet<String>>()
        val uncoded: MutableSet<CObject> = Collections.newSetFromMap(IdentityHashMap())
        uncoded.addAll(uncodedObjects)
        preOrder(root).forEach { obj ->
            if (obj !in uncoded) {
                if (parentArchetype != null)
                    redefineCreatedParentNode(obj)
                return@forEach
            }
            val match = parentMatch(obj)
            val attr = obj.parent
            when {
                match != null && attr != null && match.rmTypeName == obj.rmTypeName && taken.getOrPut(attr) { mutableSetOf() }.add(match.nodeId) -> {
                    obj.setNodeId(match.nodeId)
                    parentLegacyCode(match.nodeId)?.let { it -> codes.register(match.nodeId, it) }
                }
                match != null -> {
                    val legacy = parentLegacyCode(match.nodeId)
                    if (legacy == null) {
                        messages.warning("no ADL 1.4 code for ${match.nodeId} of the parent; new node id for ${obj.rmTypeName} at ${obj.path}")
                        newNodeId(obj)
                    } else
                        obj.setNodeId(codes.newSpecialisedNodeId(legacy))
                }
                else -> newNodeId(obj)
            }
        }
    }

    private fun newNodeId(obj: CObject) {
        obj.setNodeId(codes.newNodeId())
        if (obj.parent?.isMultiple == true)
            terminology.synthesiseTerm(obj.nodeId, obj.parent?.parent as? CObject)
    }

    /**
     * The object of the parent which [obj] (with no node id in the source) redefines, as the
     * Archie converter finds it: in the parent's attribute at the same path, the only object of
     * the same RM type; else, if that attribute or [obj]'s has only one object, that of the
     * parent, if [obj]'s type conforms to its type. Null if none (a new object), or if there are
     * several of the same type (reported).
     */
    private fun parentMatch(obj: CObject, reportAmbiguity: Boolean = true): CObject? {
        val parentAttr = parentCounterpart(obj.parent ?: return null) ?: return null
        val sameType = parentAttr.children.filter { it -> it.rmTypeName == obj.rmTypeName }
        return when {
            sameType.size == 1 -> sameType[0]
            sameType.size > 1 -> null.also { _ -> if (reportAmbiguity) messages.warning("several ${obj.rmTypeName} objects in the parent at ${parentAttr.path}; new node id") }
            parentAttr.children.size == 1 || obj.parent?.children?.size == 1 ->
                parentAttr.children.firstOrNull()?.takeIf { it -> rmModel.typeConformsTo(obj.rmTypeName, it.rmTypeName) }
            else -> null
        }
    }

    /** The attribute of the parent at the path of [attr] at the parent's level, if any. */
    private fun parentCounterpart(attr: CAttribute): CAttribute? {
        val definition = parentArchetype?.definition ?: return null
        val analyser = ArchetypePathAnalyser.makeFromString(attr.path)
        if (analyser.isPhantomPathAtLevel(parentDepth))
            return null
        val path = analyser.pathAtLevel(parentDepth)
        return if (definition.hasAttributePath(path)) definition.attributeAtPath(path) else null
    }

    /**
     * An object with a new code of this archetype (e.g. `ITEM_TREE[at0.40]`) matching an object
     * of the parent with no node id in the parent's source (given one by its conversion, e.g.
     * `id9000`) redefines it: it is given a specialisation of that id (`at9000.1`), with its terms.
     */
    private fun redefineCreatedParentNode(child: CObject) {
        val code = child.nodeId
        if (child.parent == null || Adl2TermCodeTools.specialisationDepthFromCode(code) != parentDepth + 1
            || Adl2TermCodeTools.codeExistsAtLevel(code, parentDepth))
            return
        val match = parentMatch(child, false)?.takeIf { it -> it.nodeId in (parent?.lineageCreatedNodeIds ?: emptySet()) }
        val legacy = match?.let { it -> parentLegacyCode(it.nodeId) }
        val oldLegacy = codes.codeMap[code]
        if (legacy != null && oldLegacy != null) {
            codes.codeMap.remove(code)
            child.setNodeId(codes.newSpecialisedNodeId(legacy))
            terminology.moveTerms(oldLegacy, child.nodeId)
        }
    }

    /** [obj] and the objects below it, in pre-order. */
    private fun preOrder(obj: CObject): List<CObject> =
        listOf(obj) + ((obj as? CComplexObject)?.attributes?.flatMap { attr -> attr.children.flatMap { child -> preOrder(child) } } ?: emptyList())

    /** The ADL 1.4 code of the code [code] of the parent's lineage. */
    private fun parentLegacyCode(code: String): String? = parent?.lineageCodeMaps?.firstNotNullOfOrNull { it -> it[code] }

    /**
     * A value set created for a term constraint whose counterpart in the parent is another value
     * set code is given a specialisation of it (e.g. `ac9001.1`), as the Archie converter does, so
     * that the constraint redefines the parent's.
     */
    private fun specialiseValueSets(obj: CObject) {
        (obj as? CComplexObject)?.attributes?.forEach { attr ->
            attr.children.forEach { child ->
                if (child is CTerminologyCode && child.constraint in terminology.valueSets) {
                    val parentCode = (parentCounterpart(attr)?.children?.firstOrNull() as? CTerminologyCode)?.constraint
                    if (parentCode != null && Adl2TermCodeTools.isValueSetCode(parentCode) && parentCode != child.constraint) {
                        val legacy = parentLegacyCode(parentCode)
                        if (legacy != null) {
                            val oldId = child.constraint
                            val newId = codes.newSpecialisedValueSetCode(legacy)
                            terminology.renameValueSet(oldId, newId)
                            renameConstraints(root(obj), oldId, newId)
                        }
                    }
                }
                specialiseValueSets(child)
            }
        }
    }

    private fun root(obj: CObject): CObject {
        var result = obj
        while (true)
            result = result.parent?.parent as? CObject ?: return result
    }

    private fun renameConstraints(obj: CObject, oldId: String, newId: String) {
        if (obj is CTerminologyCode && obj.constraint == oldId)
            obj.constraint = newId
        (obj as? CComplexObject)?.attributes?.forEach { attr -> attr.children.forEach { child -> renameConstraints(child, oldId, newId) } }
    }

    /** A slot redefining a slot of the parent keeps its node id (ADL 2, VSSID), as the Archie converter does. */
    private fun keepParentSlotIds(obj: CObject) {
        (obj as? CComplexObject)?.attributes?.forEach { attr ->
            attr.children.forEach { child ->
                if (child is ArchetypeSlot && Adl2TermCodeTools.specialisationDepthFromCode(child.nodeId) > parentDepth
                    && Adl2TermCodeTools.codeExistsAtLevel(child.nodeId, parentDepth)) {
                    val parentId = Adl2TermCodeTools.codeAtLevel(child.nodeId, parentDepth)
                    if (parentCounterpart(attr)?.children?.any { it -> it is ArchetypeSlot && it.nodeId == parentId } == true) {
                        codes.codeMap.remove(child.nodeId)
                        child.setNodeId(parentId)
                        parentLegacyCode(parentId)?.let { it -> codes.register(parentId, it) }
                    }
                }
                keepParentSlotIds(child)
            }
        }
    }

    /** Node ids of objects under single-valued attributes whose terms (in the original language) are `@ internal @`. */
    private fun findInternalCodes(obj: CObject) {
        if (obj.parent?.isMultiple == false) {
            val code = codes.codeMap[obj.nodeId]
            val isInternal = terminology.languages.firstOrNull()?.let { it -> terminology.sourceTerms[it]?.get(code) }
                ?.get("description")?.contains(INTERNAL_MARKER) == true
            if (isInternal) internalCodes.add(obj.nodeId)
        }
        (obj as? CComplexObject)?.attributes?.forEach { attr -> attr.children.forEach { child -> findInternalCodes(child) } }
    }

    // ---- RM defaults ----

    /**
     * Give the objects with no occurrences under multiple-valued attributes the ADL 1.4 default
     * `{1..1}`, then remove the occurrences, existence and cardinality the same as the RM's.
     */
    private fun applyRmDefaults(obj: CComplexObject) {
        obj.attributes.toList().forEach { attr ->
            if (obj.rmTypeName == CLUSTER && attr.rmAttributeName == ITEMS)
                attr.cardinality?.let { card ->
                    if (card.lower == 0 && card.upperUnbounded)
                        attr.cardinality = Cardinality.makeFromString(card.asString().replaceFirst("0..", "1.."))
                }
            attr.children.forEach { child ->
                if (attr.isMultiple && child.occurrences == null)
                    child.setOccurrences(MultiplicityInterval.makeMandatory())
                val occ = child.occurrences
                if (occ != null && occ == rmDefaultOccurrences(obj, attr))
                    child.removeOccurrences()
                (child as? CComplexObject)?.takeIf { it -> it !is CComplexObjectProxy }?.let { it -> applyRmDefaults(it) }
            }
            if (attr.existence != null && attr.existence == rmExistence(obj.rmTypeName, attr.rmAttributeName))
                attr.existence = null
            if (attr.cardinality != null && attr.cardinality == rmCardinality(obj.rmTypeName, attr.rmAttributeName))
                attr.cardinality = null
            if (!attr.hasChildren && attr.existence == null && attr.cardinality == null && !obj.isTupleAttribute(attr))
                obj.removeAttribute(attr)
        }
    }

    /** The occurrences an object under [attr] of [obj] has in ADL 2 if it has none. */
    private fun rmDefaultOccurrences(obj: CComplexObject, attr: CAttribute): MultiplicityInterval? {
        val card = attr.cardinality
        return when {
            card != null -> if (card.upperUnbounded) MultiplicityInterval.makeOpen() else MultiplicityInterval(0, card.upper)
            rmModel.hasTypeClassDefinition(obj.rmTypeName) && rmModel.hasPropertyPath(obj.rmTypeName, attr.rmAttributePath) ->
                AmmValidationContext.toAmmInterval(rmModel.propertyObjectMultiplicity(obj.rmTypeName, attr.rmAttributePath)).also { it -> it.setLower(0) }
            else -> null
        }
    }

    private fun rmExistence(typeName: String, propName: String): MultiplicityInterval? =
        if (rmModel.hasTypeClassDefinition(typeName) && rmModel.hasFlatProperty(typeName, propName))
            AmmValidationContext.toAmmInterval(rmModel.propertyDefinition(typeName, propName).existence)
        else
            null

    private fun rmCardinality(typeName: String, propName: String): Cardinality? =
        if (rmModel.hasTypeClassDefinition(typeName) && rmModel.hasFlatProperty(typeName, propName))
            (rmModel.propertyDefinition(typeName, propName) as? BmmContainerProperty)?.let { it ->
                Cardinality(AmmValidationContext.toAmmInterval(it.objectMultiplicity))
            }
        else
            null

    private fun CComplexObject.isTupleAttribute(attr: CAttribute): Boolean =
        attributeTuples.any { it -> it.members.any { m -> m === attr } }

    private companion object {
        const val PLACEHOLDER_BASE: Int = 900_000_000
        const val C_DV_QUANTITY: String = "C_DV_QUANTITY"
        const val DV_QUANTITY: String = "DV_QUANTITY"
        const val DV_ORDINAL: String = "DV_ORDINAL"
        const val DV_SCALE: String = "DV_SCALE"
        const val CLUSTER: String = "CLUSTER"
        const val ITEMS: String = "items"
        const val INTERNAL_MARKER: String = "@ internal @"
        val QUANTITY_TUPLE_MEMBERS: List<String> = listOf("magnitude", "units", "precision")

        /** A UCUM annotation, e.g. `{SPL}`, unless it is the whole code. */
        val UCUM_ANNOTATION_REGEX: Regex = Regex("""(?<=.)\{[^}]*\}""")

        /** The major version at the end of an archetype id regex, or of one of its alternatives. */
        val VERSION_END_REGEX: Regex = Regex("""(\\\.v[0-9]+)(\||\)|$)""")
    }
}
