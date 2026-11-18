package org.splashform.archetypeStatistics

import org.splashform.archetypeLibrary.ArchetypeLibrary
import org.splashform.archetypeReporting.ReportFormats
import java.io.File

/**
 * Writer of the statistics of an archetype library (see [ArchetypeLibrary.buildStatistics]) to
 * the files `library-statistics.json` and `library-statistics.md`. Converted from the Eiffel
 * adlc `ARCHETYPE_LIBRARY_STATS_REPORT_BUILDER`, which wrote JSON only, and only the
 * compilation statistics and the archetype metrics; the RM class breakdown and terminology
 * bindings (displayed by the Eiffel GUI) are added.
 */
object ArchetypeLibraryStatsReporter {

    /** Base name of the statistics files. */
    const val FILE_BASE_NAME: String = "library-statistics"

    /** The statistical report of [library], named [libraryName], building its statistics first. */
    fun statsReport(library: ArchetypeLibrary, libraryName: String): ArchetypeLibraryStatsReport {
        library.buildStatistics()
        return ArchetypeLibraryStatsReport(
            ArchetypeLibraryStatsReport.REPORT_ID,
            libraryName,
            library.compilationStatistics.toMap(),
            library.terminologyBindingsStatistics.toSortedMap().mapValues { (_, archIds) -> archIds.sorted() },
            library.archetypeStatistics.mapValues { (modelId, stats) -> ArchetypeLibraryStatistics.make(libraryName, modelId, stats) }
        )
    }

    /** Name of the JSON statistics file. */
    const val JSON_FILE_NAME: String = FILE_BASE_NAME + ReportFormats.JSON_EXTENSION

    /** Name of the markdown statistics file. */
    const val MARKDOWN_FILE_NAME: String = FILE_BASE_NAME + ReportFormats.MARKDOWN_EXTENSION

    /**
     * Write the statistics of [library], named [libraryName], to [outputDir]: in JSON if [isJson],
     * in markdown if [isMarkdown]; return the files written.
     */
    fun writeReport(library: ArchetypeLibrary, libraryName: String, outputDir: File,
                    isJson: Boolean = true, isMarkdown: Boolean = true): List<File> {
        if (!isJson && !isMarkdown)
            return emptyList()
        outputDir.mkdirs()
        val report = statsReport(library, libraryName)
        val jsonFile = File(outputDir, JSON_FILE_NAME).takeIf { _ -> isJson }
        jsonFile?.writeText(ReportFormats.json.encodeToString(ArchetypeLibraryStatsReport.serializer(), report))
        val mdFile = File(outputDir, MARKDOWN_FILE_NAME).takeIf { _ -> isMarkdown }
        mdFile?.writeText(toMarkdown(report))
        return listOfNotNull(jsonFile, mdFile)
    }

    /** [report] as a markdown document. */
    fun toMarkdown(report: ArchetypeLibraryStatsReport): String = buildString {
        appendLine("# Statistics of archetype library ${report.libraryName}")
        appendLine()

        appendLine("## Compilation")
        appendLine()
        table(listOf("Metric", "Count"), report.compilationStatistics.map { (name, count) -> listOf(name, count.toString()) })

        appendLine("## Terminology bindings")
        appendLine()
        if (report.terminologyBindings.isEmpty()) {
            appendLine("No archetypes have terminology bindings.")
            appendLine()
        } else
            table(listOf("Terminology", "Archetypes"), report.terminologyBindings.map { (terminologyId, archIds) -> listOf(terminologyId, archIds.size.toString()) })

        report.modelsReports.forEach { (modelId, modelStats) ->
            appendLine("## Reference model $modelId")
            appendLine()

            appendLine("### Archetype metrics")
            appendLine()
            table(
                listOf("Metric", "Total", "Minimum", "Maximum", "Average"),
                modelStats.modelStatistics.values.map { it -> listOf(it.name, it.total.toString(), it.minimum.toString(), it.maximum.toString(), it.average.toString()) }
            )

            modelStats.rmClassGroups.filterValues { it -> it.isNotEmpty() }.forEach { (groupName, classTable) ->
                appendLine("### RM classes: $groupName")
                appendLine()
                table(
                    listOf("Class", "Occurrences", "Archetype root", "Attributes"),
                    classTable.map { (className, classStats) ->
                        listOf(
                            className,
                            classStats.rmClassCount.toString(),
                            if (classStats.isArchetypeRootClass) "yes" else "",
                            classStats.rmAttributes.entries.joinToString(", ") { (attrName, count) -> "$attrName ($count)" }
                        )
                    }
                )
            }
        }
    }

    /** Append a markdown table with [header] and [rows], followed by a blank line. */
    private fun StringBuilder.table(header: List<String>, rows: List<List<String>>) {
        appendLine(header.joinToString(" | ", "| ", " |") { it -> ReportFormats.markdownCell(it) })
        appendLine(header.joinToString(" | ", "| ", " |") { _ -> "---" })
        rows.forEach { row -> appendLine(row.joinToString(" | ", "| ", " |") { it -> ReportFormats.markdownCell(it) }) }
        appendLine()
    }
}
