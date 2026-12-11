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
class LocatablePathInfo(path: String, node: ArchetypeConstraint, idCode: String, isCoded: Boolean, bindings: Map<String, String>, description: String, useRef: String) {

    val path: String = path

    val node: ArchetypeConstraint = node

    /** Id-code of the node: the concept code for the root, else the object id of the last path segment. */
    val idCode: String = idCode

    /** True if [idCode] is defined in the terminology. */
    val isCoded: Boolean = isCoded

    /** Codes bound to [idCode], or else to [path], keyed by terminology id, as in the archetype. */
    val bindings: Map<String, String> = bindings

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

    /** The locatable paths of the differential form of [ala]. */
    private fun locatablePaths(ala: ArchLibArchetype): List<LocatablePathInfo> {
        val terminology = ala.safeDifferentialArchetyped.terminology
        val conceptDesc = termText(terminology, terminology.conceptCode)
        val locatableDescriptions = ala.locatableDescriptions(true, reportLanguage(terminology), TEXT_FIELD_DELIMITER)

        // create an entry for each path, of the form: archetype_id, path, meaning
        return ala.locatablePathMap(true).map { (pathStr, node) ->
            val path = OgPath(pathStr)
            val idCode = if (path.isRoot) terminology.conceptCode else path.last().objectId
            val bindings = terminology.termBindings.mapNotNull { (terminologyId, codes) ->
                (codes[idCode] ?: codes[pathStr])?.let { it -> terminologyId to it }
            }.toMap()

            // build the text: start with archetype concept
            val description = if (path.isRoot) conceptDesc else conceptDesc + TEXT_FIELD_DELIMITER + (locatableDescriptions[pathStr] ?: ITEM_NOT_FOUND)

            // if it is a C_ARCHETYPE_ROOT node, get the reference
            val useRef = if (node is CArchetypeRoot)
                context.library.archetypeMatchingRef(node.archetypeRef)?.id?.physicalId ?: UNMATCHED_USE_REFERENCE
            else
                ""
            LocatablePathInfo(pathStr, node, idCode, terminology.hasCode(idCode), bindings, description, useRef)
        }
    }
}

/**
 * Report of all id-coded locatable nodes in the archetypes of a library. Converted from the
 * Eiffel `LIBRARY_ELEMENTS_REPORT`, with a column of the bindings of each node in all
 * terminologies (`<terminology id>::<code>`, separated by [BINDINGS_DELIMITER]) rather than of
 * its LOINC code.
 */
class LibraryElementsReport : LocatablePathsReport() {

    override val id: String = "library_elements_report"

    override val title: String = "All id-coded nodes in archetype library"

    override val columns: List<String>
        get() = listOf("arch_id", "id_code", "path", "use_ref", "description", "bindings")

    /** If the terminal id-code in the path is defined in the terminology, report it, else ignore this path. */
    override fun processPath(ala: ArchLibArchetype, info: LocatablePathInfo) {
        if (info.isCoded)
            addRow(ala.id.physicalId, info.idCode, info.path, info.useRef, info.description,
                info.bindings.entries.joinToString(BINDINGS_DELIMITER) { (terminologyId, code) -> "$terminologyId$TERMINOLOGY_DELIMITER$code" })
    }

    companion object {
        const val BINDINGS_DELIMITER: String = "; "
        const val TERMINOLOGY_DELIMITER: String = "::"
    }
}

/**
 * Maps of the codes of each terminology the archetypes of a library bind to (with the terminology
 * ids as in the archetypes, e.g. `SNOMED-CT`, `LOINC`) to the locatable nodes that bind to them,
 * via their id-code or their path: one table per terminology, in the file
 * `<terminology id>-archetype_id_map.csv` ([FILE_NAME_SUFFIX]). Converted from the Eiffel
 * `LOINC_ARCHETYPE_MAP_REPORT`, for all terminologies rather than LOINC.
 */
class TerminologyArchetypeMapReport : LocatablePathsReport() {

    companion object {
        /** End of the names of the files, after the terminology id. */
        const val FILE_NAME_SUFFIX: String = "-archetype_id_map"
    }

    override val id: String = "archetype_id_map"

    override val title: String = "Terminology to Archetype id maps"

    override val columns: List<String> = listOf("code", "arch_id", "id_code", "path", "use_ref", "description")

    /** The rows of the table of each terminology, by terminology id, in the order found. */
    val terminologyRows: MutableMap<String, MutableList<List<String>>> = linkedMapOf()

    override fun clear() {
        super.clear()
        terminologyRows.clear()
    }

    /** Report the path in the table of each terminology its terminal id-code, or else the whole path, is bound in. */
    override fun processPath(ala: ArchLibArchetype, info: LocatablePathInfo) {
        info.bindings.forEach { (terminologyId, code) ->
            terminologyRows.getOrPut(terminologyId) { mutableListOf() }
                .add(listOf(code, ala.id.physicalId, info.idCode, info.path, info.useRef, info.description))
        }
    }

    /** All the tables, one after the other. */
    override fun output(): String = outputFiles().values.joinToString("")

    override fun outputFiles(): Map<String, String> =
        terminologyRows.entries.associate { (terminologyId, rows) ->
            fileName(terminologyId) to ReportFormats.toCsv(columns, rows)
        }

    override fun isOutputFile(name: String): Boolean = name.endsWith(FILE_NAME_SUFFIX + fileExtension)

    /** The name of the file of the table of [terminologyId], with the characters not safe in file names replaced by `_`. */
    fun fileName(terminologyId: String): String =
        terminologyId.replace(Regex("[^A-Za-z0-9._-]"), "_") + FILE_NAME_SUFFIX + fileExtension
}
