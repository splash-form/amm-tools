package org.splashform.archetypeReporting

import org.splashform.ammUtils.objectGraph.OgPath
import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.archetypeLibrary.ArchLibTemplateOverlay

/**
 * Information about one path to a locatable (archetypable) node of an archetype, as reported by
 * [LibraryElementsReport] and [TerminologyArchetypeMapReport].
 */
class LocatablePathInfo(path: String, node: ArchetypeConstraint, idCode: String, isCoded: Boolean, bindingCode: String, description: String, useRef: String) {

    val path: String = path

    val node: ArchetypeConstraint = node

    /** Id-code of the node: the concept code for the root, else the object id of the last path segment. */
    val idCode: String = idCode

    /** True if [idCode] is defined in the terminology. */
    val isCoded: Boolean = isCoded

    /** Code bound to [idCode] or to [path] in the binding terminology, or empty if none. */
    val bindingCode: String = bindingCode

    /** Description of the path: the archetype concept text, then the path's segment texts. */
    val description: String = description

    /** For a `use_archetype` node, id of the archetype referred to, else empty. */
    val useRef: String = useRef
}

/**
 * Report of the paths to locatable nodes of the differential forms of the archetypes (not
 * templates or overlays) of a library: the common logic of the Eiffel
 * `LIBRARY_ELEMENTS_REPORT` and `LOINC_ARCHETYPE_MAP_REPORT`.
 */
abstract class LocatablePathsReport : TableReport() {

    companion object {
        const val UNMATCHED_USE_REFERENCE: String = "ERR: unmatched use_reference"

        /** Text for a path with no description; the Eiffel original has `(ITEM NOT FOUND}`. */
        const val ITEM_NOT_FOUND: String = "(ITEM NOT FOUND)"
    }

    override fun processArchetype(ala: ArchLibArchetype) {
        if (!(ala is ArchLibTemplate || ala is ArchLibTemplateOverlay))
            locatablePaths(ala).forEach { it -> processPath(ala, it) }
    }

    /** Process the path [info] of [ala]. */
    protected abstract fun processPath(ala: ArchLibArchetype, info: LocatablePathInfo)

    /** Name of the column of binding codes, e.g. `snomed_code`. */
    protected val bindingCodeColumn: String
        get() = context.bindingTerminology.reportIdPrefix.lowercase() + "_code"

    /** The locatable paths of the differential form of [ala]. */
    private fun locatablePaths(ala: ArchLibArchetype): List<LocatablePathInfo> {
        val terminology = ala.safeDifferentialArchetype.terminology
        val conceptDesc = termText(terminology, terminology.conceptCode)
        val locatableDescriptions = ala.locatableDescriptions(true, reportLanguage(terminology), TEXT_FIELD_DELIMITER)
        val bindingTerminology = context.bindingTerminology

        // create an entry for each path, of the form: archetype_id, path, meaning
        return ala.locatablePathMap(true).map { (pathStr, node) ->
            val path = OgPath(pathStr)
            val idCode = if (path.isRoot) terminology.conceptCode else path.last().objectId
            val bindingCode = bindingTerminology.binding(terminology, idCode) ?: bindingTerminology.binding(terminology, pathStr) ?: ""

            // build the text: start with archetype concept
            val description = if (path.isRoot) conceptDesc else conceptDesc + TEXT_FIELD_DELIMITER + (locatableDescriptions[pathStr] ?: ITEM_NOT_FOUND)

            // if it is a C_ARCHETYPE_ROOT node, get the reference
            val useRef = if (node is CArchetypeRoot)
                context.library.archetypeMatchingRef(node.archetypeRef)?.id?.physicalId ?: UNMATCHED_USE_REFERENCE
            else
                ""
            LocatablePathInfo(pathStr, node, idCode, terminology.hasCode(idCode), bindingCode, description, useRef)
        }
    }
}

/**
 * Report of all id-coded locatable nodes in the archetypes of a library. Converted from the
 * Eiffel `LIBRARY_ELEMENTS_REPORT`, with the binding code column for the binding terminology of
 * the context rather than LOINC.
 */
class LibraryElementsReport : LocatablePathsReport() {

    override val id: String = "library_elements_report"

    override val title: String = "All id-coded nodes in archetype library"

    override val columns: List<String>
        get() = listOf("arch_id", "id_code", "path", "use_ref", "description", bindingCodeColumn)

    /** If the terminal id-code in the path is defined in the terminology, report it, else ignore this path. */
    override fun processPath(ala: ArchLibArchetype, info: LocatablePathInfo) {
        if (info.isCoded)
            addRow(ala.id.physicalId, info.idCode, info.path, info.useRef, info.description, info.bindingCode)
    }
}

/**
 * Map of codes of the binding terminology (e.g. SNOMED CT) to the locatable nodes of the
 * archetypes of a library that bind to them, via their id-code or their path. Converted from the
 * Eiffel `LOINC_ARCHETYPE_MAP_REPORT`, for the binding terminology of the context rather than
 * LOINC.
 */
class TerminologyArchetypeMapReport : LocatablePathsReport() {

    override val id: String
        get() = context.bindingTerminology.reportIdPrefix + "_archetype_id_map"

    override val title: String
        get() = "${context.bindingTerminology.name} to Archetype id map"

    override val columns: List<String>
        get() = listOf(bindingCodeColumn, "arch_id", "id_code", "path", "use_ref", "description")

    /** Report the path if its terminal id-code, or else the whole path, is bound. */
    override fun processPath(ala: ArchLibArchetype, info: LocatablePathInfo) {
        if (info.bindingCode.isNotEmpty())
            addRow(info.bindingCode, ala.id.physicalId, info.idCode, info.path, info.useRef, info.description)
    }
}
