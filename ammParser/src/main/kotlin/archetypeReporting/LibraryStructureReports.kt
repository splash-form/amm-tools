package org.splashform.archetypeReporting

import kotlinx.serialization.json.JsonElement
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.archetypeLibrary.ArchLibTemplateOverlay

/**
 * Map of the ids of the archetypes used by each template of a library to the template id; for a
 * template overlay, the id of the archetype it specialises is reported. Converted from the
 * Eiffel `ARCH_ID_TO_TPL_ID_MAP`.
 */
class ArchIdToTplIdMapReport : TableReport() {

    override val id: String = "Arch_id_to_tpl_id_map"

    override val title: String = "Archetype ID to Template ID map"

    override val columns: List<String> = listOf("arch_id", "tpl_id")

    override fun processArchetype(ala: ArchLibArchetype) {
        if (ala is ArchLibTemplate)
            ala.suppliersIndex.forEach { (supplierId, supplier) ->
                val archId = if (supplier is ArchLibTemplateOverlay)
                    supplier.specialisationParent?.id?.physicalId ?: supplier.parentRef ?: supplierId
                else
                    supplierId
                addRow(archId, ala.id.physicalId)
            }
    }
}

/**
 * Specialisation lineage of each archetype of a library: the ids of its specialisation parents,
 * nearest first. Converted from the Eiffel `SPECIALIZATION_GRAPH`.
 */
class SpecialisationGraphReport : TableReport() {

    override val id: String = "Specialisation_graph"

    override val title: String = "Specialization graph of archetype library"

    override val columns: List<String> = listOf("arch_id", "spec_lineage")

    override fun processArchetype(ala: ArchLibArchetype) {
        addRow(ala.id.physicalId, ala.ancestors.joinToString(", ") { it -> it.id.physicalId })
    }
}

/**
 * The local value sets of the archetypes (and template overlays, but not templates) of a
 * library, in their differential form: for each archetype, its ac-codes, with their definitions
 * and bindings, and their member at-codes with their definitions. Converted from the Eiffel
 * `VALUE_SETS_REPORT`. The structure is:
 * ```
 * { "id": "Value_sets_report",
 *   "items": {
 *      "<arch_id>": {
 *          "id": "<arch_id>",
 *          "items": {
 *              "<ac-code>": {
 *                  "id": "<ac-code>",
 *                  "attributes": { "definition": { "text": "...", "description": "..." },
 *                                  "term_bindings": { "<terminology id>": "<binding>" } },
 *                  "items": {
 *                      "<at-code>": { "id": "<at-code>", "attributes": { "definition": { ... } } }
 * ...
 * ```
 */
class ValueSetsReport : JsonReport() {

    override val id: String = "Value_sets_report"

    override val title: String = "Archetype local value sets"

    val outputTree: ReportDataGroup = ReportDataGroup(id)

    override fun toJson(): JsonElement = outputTree.toJson()

    override fun clear() {
        outputTree.clear()
    }

    override fun processArchetype(ala: ArchLibArchetype) {
        if (ala !is ArchLibTemplate) {
            val terminology = ala.safeDifferentialArchetyped.terminology
            val archReport = ReportDataGroup(ala.id.physicalId)

            // add each ac-code
            terminology.valueSetCodes.sorted().forEach { acCode ->
                val vsetObj = ReportDataGroup(acCode)
                addTermDef(vsetObj, terminology, acCode)
                terminology.termBindingsForKey(acCode).forEach { (terminologyId, binding) ->
                    vsetObj.addNamedAttribute(binding, terminologyId, "term_bindings")
                }
                archReport.addItem(vsetObj)

                // add internal value-set definition
                terminology.valueSets[acCode]?.members?.forEach { memberCode ->
                    val vsetTermObj = ReportDataNode(memberCode)
                    vsetObj.addItem(vsetTermObj)
                    addTermDef(vsetTermObj, terminology, memberCode)
                }
            }
            if (!archReport.isEmpty)
                outputTree.addItem(archReport)
        }
    }

    private fun addTermDef(vsetTermObj: ReportDataNode, terminology: ArchetypeTerminology, termCode: String) {
        vsetTermObj.addNamedAttribute(termText(terminology, termCode), "text", "definition")
        vsetTermObj.addNamedAttribute(termDescription(terminology, termCode), "description", "definition")
    }
}
