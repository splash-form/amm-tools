package org.splashform.archetypeReporting

import kotlinx.serialization.json.JsonElement
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchetypeLibrary

/** What a report run applies to: the library, and the language of descriptions. */
data class ReportContext(
    val library: ArchetypeLibrary,
    val language: String = DEFAULT_LANGUAGE
) {
    companion object {
        const val DEFAULT_LANGUAGE: String = "en"
    }
}

/**
 * Abstract report that runs on an archetype library: [ArchetypeLibraryReporter] calls
 * [initialise], then [processArchetype] on each valid archetype, then [finalise], then writes
 * its [outputFiles]: by default the [output] to a file named from [id] and [fileExtension]. Converted from the Eiffel
 * `ARCHETYPE_LIBRARY_REPORT`; the Eiffel `output_table` and `output_tree` are replaced by the
 * subclasses [TableReport] and [JsonReport].
 */
sealed class ArchetypeLibraryReport {

    companion object {
        /** Delimiter of the segments of a description of a path. */
        const val TEXT_FIELD_DELIMITER: String = "/"
    }

    // ---------------- Access ----------------

    abstract val id: String

    abstract val title: String

    /** Extension of the output file, e.g. `.csv`. */
    abstract val fileExtension: String

    /** The report output, in the format of [fileExtension]. */
    abstract fun output(): String

    /** The files of the report output, by name: by default, the [output] in [fileName]. */
    open fun outputFiles(): Map<String, String> = mapOf(fileName to output())

    /** The name of the file of the [output]. */
    val fileName: String
        get() = id + fileExtension

    /** True if [name] is that of a file of this report (e.g. to remove those of an earlier run). */
    open fun isOutputFile(name: String): Boolean = name == fileName

    // ---------------- Processing ----------------

    fun initialise(context: ReportContext) {
        contextBacking = context
        clear()
    }

    open fun finalise() {}

    /** Process [ala], which is valid. */
    abstract fun processArchetype(ala: ArchLibArchetype)

    // ---------------- Implementation ----------------

    /** The context of the current run; requires [initialise] to have been called. */
    protected val context: ReportContext
        get() = checkNotNull(contextBacking) { "report $id not initialised" }

    private var contextBacking: ReportContext? = null

    /** Clear the output of any previous run. */
    protected abstract fun clear()

    /**
     * The language of descriptions from [terminology]: the context language if available, else
     * the original language (the Eiffel original assumes the default language is available).
     */
    protected fun reportLanguage(terminology: ArchetypeTerminology): String =
        if (terminology.hasLanguage(context.language)) context.language else terminology.originalLanguage

    /** Text of [code] in [terminology], in [reportLanguage], or empty if it has no definition. */
    protected fun termText(terminology: ArchetypeTerminology, code: String): String =
        termDefinition(terminology, code)?.text ?: ""

    /** Description of [code] in [terminology], in [reportLanguage], or empty if it has no definition. */
    protected fun termDescription(terminology: ArchetypeTerminology, code: String): String =
        termDefinition(terminology, code)?.description ?: ""

    private fun termDefinition(terminology: ArchetypeTerminology, code: String) =
        terminology.definitionForCode(reportLanguage(terminology), code) ?: terminology.definitionForCode(terminology.originalLanguage, code)
}

/** A report whose output is a table, written as CSV with a header row of [columns]. */
abstract class TableReport : ArchetypeLibraryReport() {

    /** Names of the columns. */
    abstract val columns: List<String>

    /** Rows of the table, each with a value for each of [columns]. */
    val rows: MutableList<List<String>> = mutableListOf()

    override val fileExtension: String = ReportFormats.CSV_EXTENSION

    override fun output(): String = ReportFormats.toCsv(columns, rows)

    override fun clear() {
        rows.clear()
    }

    protected fun addRow(vararg values: String) {
        check(values.size == columns.size) { "row of ${values.size} values for ${columns.size} columns in report $id" }
        rows.add(values.toList())
    }
}

/** A report whose output is a JSON structure. */
abstract class JsonReport : ArchetypeLibraryReport() {

    override val fileExtension: String = ReportFormats.JSON_EXTENSION

    override fun output(): String = ReportFormats.toJson(toJson())

    abstract fun toJson(): JsonElement
}
