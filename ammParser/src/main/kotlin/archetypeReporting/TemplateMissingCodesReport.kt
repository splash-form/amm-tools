package org.splashform.archetypeReporting

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.splashform.aom2.model.archetype.OperationalTemplate
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CComplexObjectProxy
import org.splashform.aom2.model.constraint.CLeafObject
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.aom2.visitor.CObjectVisitorIterator
import org.splashform.aom2.visitor.CVisitor
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchLibTemplate

/** A value-set constraint with no binding, as reported in [ArchetypeMissingCodes.missingValueSets]. */
class MissingValueSet(cTerminologyNodeAcCode: String, valueSet: List<String>?) {

    /** The annotated ac-code of the constraint, i.e. `ac-code|text|`. */
    val cTerminologyNodeAcCode: String = cTerminologyNodeAcCode

    /** The annotated at-codes of the local value set of the ac-code, if there is one. */
    val valueSet: List<String>? = valueSet
}

/**
 * The nodes missing coding in the part of an operational template that comes from one archetype
 * (or the template itself). Converted from the Eiffel `ARCHETYPE_MISSING_CODES` and
 * `ARCHETYPE_MISSING_CODES_REPORT` (the latter being just the public part of the former).
 */
class ArchetypeMissingCodes(archetypeRoot: CComplexObject, archetypeId: String, templateId: String, templatePath: String) {

    // ---------------- Access ----------------

    /** Root node of the archetype in the template. */
    val archetypeRoot: CComplexObject = archetypeRoot

    val archetypeId: String = archetypeId

    val templateId: String = templateId

    /** OPT path of [archetypeRoot] in the template. */
    val templatePath: String = templatePath

    /** Texts of nodes with missing id-code bindings, keyed by path relative to [archetypeRoot]. */
    val missingIdCodeBindings: MutableMap<String, String> = linkedMapOf()

    /** Coded nodes with missing value-set bindings, keyed by the annotated id-code of the owning identified object. */
    val missingValueSets: MutableMap<String, MissingValueSet> = linkedMapOf()

    // ---------------- Status Report ----------------

    val isEmpty: Boolean
        get() = missingIdCodeBindings.isEmpty() && missingValueSets.isEmpty()

    // ---------------- Modification ----------------

    fun addMissingIdCodeBinding(cNode: CObject, termDesc: String) {
        missingIdCodeBindings[pathInArchetype(cNode)] = termDesc
    }

    fun addMissingValueSet(cTerminologyNode: CTerminologyCode, identifiedParent: CComplexObject, terminology: ArchetypeTerminology, language: String) {
        val identifiedParentTermDesc = termText(terminology, language, identifiedParent.nodeId)
        val valueSetTerms = terminology.valueSets[cTerminologyNode.constraint]?.members?.map { it ->
            Adl2TermCodeTools.annotatedCode(it, termText(terminology, language, it), "")
        }
        missingValueSets[Adl2TermCodeTools.annotatedCode(identifiedParent.nodeId, identifiedParentTermDesc, "")] = MissingValueSet(
            Adl2TermCodeTools.annotatedCode(cTerminologyNode.constraint, termText(terminology, language, cTerminologyNode.constraint), ""),
            valueSetTerms
        )
    }

    // ---------------- Conversion ----------------

    fun toJson(): JsonElement = JsonObject(linkedMapOf<String, JsonElement>().also { result ->
        result["archetype_id"] = JsonPrimitive(archetypeId)
        result["missing_id_code_bindings"] = JsonObject(missingIdCodeBindings.mapValues { (_, desc) -> JsonPrimitive(desc) })
        result["missing_value_sets"] = JsonObject(missingValueSets.mapValues { (_, mvs) ->
            JsonObject(linkedMapOf<String, JsonElement>().also { vsResult ->
                vsResult["c_terminology_node_ac_code"] = JsonPrimitive(mvs.cTerminologyNodeAcCode)
                mvs.valueSet?.let { it -> vsResult["value_set"] = JsonArray(it.map { code -> JsonPrimitive(code) }) }
            })
        })
    })

    // ---------------- Implementation ----------------

    /** Path of [cNode] relative to [archetypeRoot]. */
    private fun pathInArchetype(cNode: CObject): String =
        if (cNode === archetypeRoot) ROOT_PATH else cNode.pathToNode(archetypeRoot)

    private fun termText(terminology: ArchetypeTerminology, language: String, code: String): String =
        (terminology.definitionForCode(language, code) ?: terminology.definitionForCode(terminology.originalLanguage, code))?.text ?: ""

    private companion object {
        const val ROOT_PATH: String = "/"
    }
}

/**
 * Visitor of an operational template that finds the nodes missing coding in each of the
 * archetypes it contains (keyed in [missingCodesReport] by the OPT path of their root): the
 * id-coded nodes with no binding in [bindingTerminology], and the value-set constraints whose
 * ac-code has no binding in any terminology. Converted from the Eiffel `MISSING_CODES_VISITOR`,
 * for [bindingTerminology] rather than LOINC.
 *
 * As in the Eiffel original, the terminology of each `use_archetype` node's archetype is pushed
 * onto [terminologies] on entry to the node (after the node itself is processed, within its
 * parent's terminology), and popped on exit.
 */
class MissingCodesVisitor(bindingTerminology: BindingTerminology, language: String) : CVisitor() {

    val bindingTerminology: BindingTerminology = bindingTerminology

    /** Language of the texts reported. */
    val language: String = language

    // ---------------- Access ----------------

    /** Reports of archetypes missing coding, keyed by OPT path in the template. */
    val missingCodesReport: MutableMap<String, ArchetypeMissingCodes> = linkedMapOf()

    // ---------------- Visitor ----------------

    override fun startCComplexObject(node: CComplexObject, depth: Int) {
        if (node.isRoot)
            archetypeReportStack.addLast(ArchetypeMissingCodes(archetype.definition, archetype.archetypeId.physicalId, archetype.archetypeId.physicalId, opt.optPath(node.path)))
        startCObject(node)
    }

    override fun endCComplexObject(node: CComplexObject, depth: Int) {
        if (node.isRoot && !currentArchetypeReport.isEmpty)
            missingCodesReport[opt.optPath(node.path)] = currentArchetypeReport
    }

    override fun startArchetypeSlot(node: ArchetypeSlot, depth: Int) {
        startCObject(node)
    }

    override fun startCComplexObjectProxy(node: CComplexObjectProxy, depth: Int) {
        startCObject(node)
    }

    override fun startCArchetypeRoot(node: CArchetypeRoot, depth: Int) {
        // process this node within the parent terminology and report object first
        startCObject(node)

        // now put its terminology on the stack
        terminologies.addLast(opt.componentTerminology(node.archetypeRef))
        archetypeReportStack.addLast(ArchetypeMissingCodes(node, node.archetypeRef, archetype.archetypeId.physicalId, opt.optPath(node.path)))
    }

    override fun endCArchetypeRoot(node: CArchetypeRoot, depth: Int) {
        terminologies.removeLast()
        if (!currentArchetypeReport.isEmpty)
            missingCodesReport[opt.optPath(node.path)] = currentArchetypeReport
        archetypeReportStack.removeLast()
    }

    override fun startCAttribute(node: CAttribute, depth: Int) {}

    override fun startCLeafObject(node: CLeafObject, depth: Int) {}

    override fun startCPrimitiveObject(node: CPrimitiveObject, depth: Int) {}

    override fun startCTerminologyCode(node: CTerminologyCode, depth: Int) {
        if (node.isConstraintValueSet && !terminology.hasAnyTermBinding(node.constraint)) {
            val identifiedParent = runCatching { archetype.identifiedParentNode(node) }.getOrNull()
            if (identifiedParent != null)
                currentArchetypeReport.addMissingValueSet(node, identifiedParent, terminology, language)
        }
    }

    // ---------------- Implementation ----------------

    private val opt: OperationalTemplate
        get() = archetype as? OperationalTemplate ?: error("MissingCodesVisitor requires an operational template")

    private val archetypeReportStack: ArrayDeque<ArchetypeMissingCodes> = ArrayDeque()

    private val currentArchetypeReport: ArchetypeMissingCodes
        get() = archetypeReportStack.last()

    private fun startCObject(node: CObject) {
        if (terminology.hasCode(node.nodeId) && !bindingTerminology.hasBinding(terminology, node.nodeId)) {
            val text = (terminology.definitionForCode(language, node.nodeId) ?: terminology.definitionForCode(terminology.originalLanguage, node.nodeId))?.text ?: ""
            currentArchetypeReport.addMissingIdCodeBinding(node, text)
        }
    }
}

/**
 * Report of the nodes missing coding in the operational template of each valid template of a
 * library (see [MissingCodesVisitor]), keyed by template id, then by the OPT path of the root of
 * each archetype in the template. Converted from the Eiffel adlc `TEMPLATES_MISSING_CODING`
 * command.
 */
class TemplateMissingCodesReport : JsonReport() {

    override val id: String = "Template_missing_codes"

    override val title: String
        get() = "Template nodes missing ${context.bindingTerminology.name} coding"

    /** Reports of archetypes missing coding, keyed by OPT path, keyed by template id. */
    val missingCodesReports: MutableMap<String, Map<String, ArchetypeMissingCodes>> = linkedMapOf()

    override fun clear() {
        missingCodesReports.clear()
    }

    override fun processArchetype(ala: ArchLibArchetype) {
        if (ala is ArchLibTemplate) {
            val visitor = MissingCodesVisitor(context.bindingTerminology, context.language)
            val opt = ala.opt
            visitor.initialise(opt)
            CObjectVisitorIterator(opt.definition, visitor).doAll()
            visitor.finalise()
            missingCodesReports[ala.id.physicalId] = visitor.missingCodesReport
        }
    }

    override fun toJson(): JsonElement = JsonObject(missingCodesReports.mapValues { (_, archReports) ->
        JsonObject(archReports.mapValues { (_, archReport) -> archReport.toJson() })
    })
}
