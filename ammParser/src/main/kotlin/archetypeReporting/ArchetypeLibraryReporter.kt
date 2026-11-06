package org.splashform.archetypeReporting

import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchetypeLibrary
import org.splashform.grammarUtils.Logger
import org.splashform.grammarUtils.compilerUtils.BuildManager
import java.io.File

/**
 * Build-setup arguments for [ArchetypeLibraryReporter]. Converted from the Eiffel
 * `TUPLE[export_dir, syntax: STRING]`: the syntax is no longer needed, since each report has its
 * own format, and the binding terminology and language of the reports are added.
 */
data class ArchetypeReporterBuildArgs(
    /** Directory to write the report files to. */
    val outputDir: String,
    val bindingTerminology: BindingTerminology = BindingTerminology.SNOMED_CT,
    val language: String = ReportContext.DEFAULT_LANGUAGE
)

/** Counts of the outcomes of a report run. */
data class ArchetypeReportSummary(
    /** Number of report files written. */
    val filesWritten: Int = 0,
    /** Number of archetypes processed, i.e. valid archetypes. */
    val archetypesProcessed: Int = 0,
    /** Number of (report, archetype) pairs whose processing failed. */
    val failed: Int = 0
) {
    operator fun plus(other: ArchetypeReportSummary): ArchetypeReportSummary =
        ArchetypeReportSummary(filesWritten + other.filesWritten, archetypesProcessed + other.archetypesProcessed, failed + other.failed)
}

/**
 * Archetype reporter: generates the [reports] on the valid archetypes of the current
 * [ArchetypeLibrary], and writes each one to a file in the output directory, named from its id,
 * in its own format (CSV for tables, JSON for trees). Converted from the Eiffel
 * `ARCHETYPE_REPORTER`.
 *
 * As in the Eiffel original (`rescue`/`retry`), an exception in the processing of an archetype
 * by a report is caught, logged and counted in [summary], and reporting goes on.
 */
class ArchetypeLibraryReporter : BuildManager<ArchLibArchetype>() {

    // ------------ Access ------------

    /** The reports generated, in order. */
    val reports: List<ArchetypeLibraryReport> = listOf(
        LibraryElementsReport(),
        TerminologyArchetypeMapReport(),
        ArchIdToTplIdMapReport(),
        ValueSetsReport(),
        SpecialisationGraphReport(),
        TemplateMissingCodesReport()
    )

    /** Outcomes of the report run since the last build setup. */
    var summary: ArchetypeReportSummary = ArchetypeReportSummary()
        private set

    /** Files written by the last report run. */
    val filesWritten: MutableList<File> = mutableListOf()

    // ------------ Build State ------------

    /** Output directory. */
    private var outputDir: File = File("")

    // ------------ Commands ------------

    override fun buildArtefact(artefact: ArchLibArchetype) {
        processArchetype(artefact)
    }

    // ------------ Commands (BuildManager hooks) ------------

    override fun doSetupBuild(args: Any) {
        val reportArgs = args as ArchetypeReporterBuildArgs
        outputDir = File(reportArgs.outputDir)
        summary = ArchetypeReportSummary()
        filesWritten.clear()
        val context = ReportContext(currentLibrary, reportArgs.bindingTerminology, reportArgs.language)
        reports.forEach { it -> it.initialise(context) }

        artefactCount = currentLibrary.archetypeCount
    }

    override fun validSetupArgs(args: Any): Boolean {
        val reportArgs = args as ArchetypeReporterBuildArgs
        val dir = File(reportArgs.outputDir)
        if (!dir.exists())
            dir.mkdirs()
        return dir.isDirectory
    }

    override fun doBuildAll() {
        currentLibrary.doAllArchetypes { ara -> processArchetype(ara) }
        reports.forEach { it -> it.finalise() }
    }

    /** Write each report to a file, named from its id and format. */
    override fun doFinaliseBuild() {
        reports.forEach { rpt ->
            val file = File(outputDir, rpt.id + rpt.fileExtension)
            file.writeText(rpt.output())
            filesWritten.add(file)
            summary = summary.copy(filesWritten = summary.filesWritten + 1)
        }
    }

    override fun consoleStartProgressMessage(): String = "Generating archetype library reports in $outputDir"

    override fun consoleFinishProgressMessage(): String = "Finished generating archetype library reports"

    override fun consoleInterruptedMessage(): String = "Archetype library reporting interrupted"

    // ------------ Implementation ------------

    private val currentLibrary: ArchetypeLibrary
        get() = ArchetypeEnv.librariesGlobalIndex.currentLibrary

    /** Run each report on [ara], if it is valid. */
    private fun processArchetype(ara: ArchLibArchetype) {
        if (!isInterrupted) {
            if (ara.isValid) {
                reports.forEach { rpt ->
                    try {
                        rpt.processArchetype(ara)
                    } catch (e: Exception) {
                        Logger.error { "report ${rpt.id} on ${ara.id.physicalId} failed: ${e::class.simpleName}: ${e.message}" }
                        summary = summary.copy(failed = summary.failed + 1)
                    }
                }
                summary = summary.copy(archetypesProcessed = summary.archetypesProcessed + 1)
            }
            updateProgress()
        }
    }
}
