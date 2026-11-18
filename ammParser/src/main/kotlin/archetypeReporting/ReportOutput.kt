package org.splashform.archetypeReporting

import org.splashform.archetypeStatistics.ArchetypeLibraryStatsReporter

/**
 * The outputs of the reports of a library that can be chosen (e.g. in the reports dialog of the
 * workbench): the statistics of the library ([ArchetypeLibraryStatsReporter]) in JSON and in
 * markdown, and each of the standard reports of [ArchetypeLibraryReporter]. All are chosen by
 * default.
 */
enum class ReportOutput {
    STATS_JSON,
    STATS_MARKDOWN,
    LIBRARY_ELEMENTS,
    SPECIALISATION_GRAPH,
    ARCHETYPE_TEMPLATE_MAP,
    VALUE_SETS,
    TERMINOLOGY_BINDINGS,
    TEMPLATE_MISSING_CODES;

    /** The report of this output, a new one; null for the statistics. */
    fun report(): ArchetypeLibraryReport? =
        when (this) {
            STATS_JSON, STATS_MARKDOWN -> null
            LIBRARY_ELEMENTS -> LibraryElementsReport()
            SPECIALISATION_GRAPH -> SpecialisationGraphReport()
            ARCHETYPE_TEMPLATE_MAP -> ArchIdToTplIdMapReport()
            VALUE_SETS -> ValueSetsReport()
            TERMINOLOGY_BINDINGS -> TerminologyArchetypeMapReport()
            TEMPLATE_MISSING_CODES -> TemplateMissingCodesReport()
        }

    /** The name of the file of this output, e.g. `library-statistics.json`; with `<terminology_id>` for the bindings. */
    val fileName: String
        get() = when (this) {
            STATS_JSON -> ArchetypeLibraryStatsReporter.JSON_FILE_NAME
            STATS_MARKDOWN -> ArchetypeLibraryStatsReporter.MARKDOWN_FILE_NAME
            TERMINOLOGY_BINDINGS -> "<terminology_id>" + TerminologyArchetypeMapReport.FILE_NAME_SUFFIX + ReportFormats.CSV_EXTENSION
            else -> checkNotNull(report()).fileName
        }

    /** True if [name] is that of a file of this output (e.g. to remove those of an earlier run). */
    fun isOutputFile(name: String): Boolean = report()?.isOutputFile(name) ?: (name == fileName)

    companion object {
        val defaults: Set<ReportOutput> = entries.toSet()
    }
}
