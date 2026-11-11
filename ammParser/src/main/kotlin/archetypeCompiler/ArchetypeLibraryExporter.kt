package org.splashform.archetypeCompiler

import org.splashform.adl14Coding.Adl14CodeRestorer
import org.splashform.aom2.common.AmmDefinitions
import org.splashform.aom2.persistence.AomForm
import org.splashform.aom2.persistence.AomFormat
import org.splashform.aom2.persistence.ArchetypeDtoSerialiser
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchLibAuthoredArchetype
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.archetypeLibrary.ArchetypeLibrary
import org.splashform.grammarUtils.Logger
import org.splashform.grammarUtils.compilerUtils.BuildManager
import java.io.File

/**
 * Syntaxes archetypes can be exported in: ADL2, or the JSON form of [ArchetypeDtoSerialiser],
 * for fast materialisation.
 */
enum class ExportSyntax {
    ADL2,
    JSON
}

/**
 * Forms archetypes can be exported in: differential (source) form, with a template's overlays
 * included in its file; flat form, with an operational template also generated for each
 * template; operational templates only.
 */
enum class ExportForm {
    DIFFERENTIAL,
    FLAT,
    OPTS_ONLY
}

/**
 * Build-setup arguments for [ArchetypeLibraryExporter]. Converted from Eiffel's
 * `TUPLE[export_dir, syntax: STRING; export_flat, export_with_rm, opts_only: BOOLEAN]`, with
 * the syntax as an [ExportSyntax], `export_flat` and `opts_only` replaced by [form], and the
 * addition of the [library] to export (the Eiffel original exports the current library) and of
 * [sourceRootDir].
 *
 * [sourceRootDir] is the root of the shredded form the library was read from (the repository's
 * `adl2-shredded` directory): each archetype is written under [exportDir] in the directory that
 * mirrors the one its shredded form is in, relative to [sourceRootDir]. [exportWithRm] applies
 * to the flat forms in ADL2, and to the OPTs only in JSON (see [ArchetypeDtoSerialiser]).
 *
 * If [restoreAdl14Codes], the ADL 1.4 codes of the archetypes that were ADL 1.4-coded in their
 * source are restored in the output (see [Adl14CodeRestorer]).
 */
data class ArchetypeExporterBuildArgs(
    val library: ArchetypeLibrary,
    val exportDir: String,
    val sourceRootDir: String,
    val syntax: ExportSyntax,
    val form: ExportForm,
    val exportWithRm: Boolean,
    val restoreAdl14Codes: Boolean = false
)

/** Counts of the outcomes of an export run, and the ADL 1.4 code restoration done, if any. */
data class ArchetypeExportSummary(
    /** Number of files written. */
    val filesWritten: Int = 0,
    /** Number of archetypes not exported because they are not valid. */
    val invalidSkipped: Int = 0,
    /** Number of archetypes whose serialisation or writing failed. */
    val failed: Int = 0,
    /** True if the ADL 1.4 codes were restored in the output (see [Adl14CodeRestorer]). */
    val adl14CodesRestored: Boolean = false,
    /** ADL 2 codes that couldn't be restored, keyed by archetype id (see [Adl14CodeRestorer.unrestoredCodes]). */
    val unrestoredCodes: Map<String, Set<String>> = emptyMap()
) {
    operator fun plus(other: ArchetypeExportSummary): ArchetypeExportSummary =
        ArchetypeExportSummary(filesWritten + other.filesWritten, invalidSkipped + other.invalidSkipped, failed + other.failed,
            adl14CodesRestored || other.adl14CodesRestored, unrestoredCodes + other.unrestoredCodes)
}

/**
 * Archetype exporter. This object knows how to export a system of archetypes found in an
 * [ArchetypeLibrary], the one given at build setup ([ArchetypeExporterBuildArgs.library]).
 * Converted from the Eiffel `ARCHETYPE_EXPORTER`.
 *
 * Only valid archetypes and templates are exported; template overlays are not exported on their
 * own, since a template's differential form includes its overlays, and its flat and operational
 * forms have them applied. Files are named from the archetype id, with the extension of the form
 * (ADL2: `.adls`, `.adl`, `.opt2`; JSON: `.src.json`, `.flat.json`, `.opt.json`).
 *
 * As in the Eiffel original (`rescue`/`retry`), an exception in the export of an archetype is
 * caught, logged and counted in [summary], and the export goes on with the next archetype.
 */
class ArchetypeLibraryExporter : BuildManager<ArchLibArchetype>() {

    // ------------ Build State ------------

    /** Export directory. */
    private var outputDir: File = File("")

    /** Root of the shredded form the library was read from. */
    private var sourceRootDir: File = File("")

    /** Library being exported, set at build setup. */
    private lateinit var library: ArchetypeLibrary

    /** Syntax to export in. */
    private var syntax: ExportSyntax = ExportSyntax.ADL2

    /** Form to export in. */
    private var form: ExportForm = ExportForm.FLAT

    /** True if exporting flat forms with the RM included. */
    private var exportWithRm: Boolean = false

    /** Restorer of ADL 1.4 codes, if they are restored in this export (applied to the serialised output). */
    var adl14CodeRestorer: Adl14CodeRestorer? = null
        private set

    /** Outcomes of the export since the last build setup. */
    var summary: ArchetypeExportSummary = ArchetypeExportSummary()
        private set

    // ------------ Commands ------------

    override fun buildArtefact(artefact: ArchLibArchetype) {
        processArchetype(artefact)
    }

    // ------------ Commands (BuildManager hooks) ------------

    override fun doSetupBuild(args: Any) {
        val exportArgs = args as ArchetypeExporterBuildArgs
        library = exportArgs.library
        outputDir = File(exportArgs.exportDir)
        sourceRootDir = File(exportArgs.sourceRootDir)
        syntax = exportArgs.syntax
        form = exportArgs.form
        exportWithRm = exportArgs.exportWithRm
        adl14CodeRestorer = if (exportArgs.restoreAdl14Codes) Adl14CodeRestorer(library) else null
        summary = ArchetypeExportSummary()

        artefactCount = library.archetypeCount
    }

    override fun validSetupArgs(args: Any): Boolean {
        val exportArgs = args as ArchetypeExporterBuildArgs
        val dir = File(exportArgs.exportDir)
        if (!dir.exists())
            dir.mkdirs()
        return dir.isDirectory
    }

    override fun doBuildAll() {
        library.doAllArchetypes { ara -> processArchetype(ara) }
    }

    override fun consoleStartProgressMessage(): String = "Exporting archetypes as $syntax ($form) to $outputDir"

    override fun consoleFinishProgressMessage(): String = "Finished exporting archetypes"

    override fun consoleInterruptedMessage(): String = "Archetype export interrupted"

    // ------------ Implementation ------------

    /** Generate serialised output under [outputDir] from [ara]. */
    private fun processArchetype(ara: ArchLibArchetype) {
        if (!isInterrupted) {
            if (ara is ArchLibAuthoredArchetype && (form != ExportForm.OPTS_ONLY || ara is ArchLibTemplate)) {
                if (ara.isValid)
                    try {
                        exportArchetype(ara)
                    } catch (e: Exception) {
                        Logger.error { "export of ${ara.id.physicalId} failed: ${e.message}" }
                        summary = summary.copy(failed = summary.failed + 1)
                    }
                else
                    summary = summary.copy(invalidSkipped = summary.invalidSkipped + 1)
            }
            updateProgress()
        }
    }

    /** Write the files of the form being exported for [ara]. */
    private fun exportArchetype(ara: ArchLibAuthoredArchetype) {
        when (syntax) {
            ExportSyntax.ADL2 -> exportArchetypeAdl2(ara)
            ExportSyntax.JSON -> exportArchetypeDto(ara, AomFormat.JSON)
        }
    }

    private fun exportArchetypeAdl2(ara: ArchLibAuthoredArchetype) {
        when (form) {
            ExportForm.DIFFERENTIAL ->
                writeFile(ara, AmmDefinitions.FILE_EXTENSION_ARCHETYPE_SOURCE, ara.serialiseDifferentialAdl2())

            ExportForm.FLAT -> {
                writeFile(ara, AmmDefinitions.FILE_EXTENSION_ARCHETYPE_FLAT, ara.serialiseFlatAdl2(includeRm = exportWithRm))
                if (ara is ArchLibTemplate)
                    writeFile(ara, AmmDefinitions.FILE_EXTENSION_OPERATIONAL_TEMPLATE, ara.serialiseOptAdl2(includeRm = exportWithRm))
            }

            ExportForm.OPTS_ONLY ->
                if (ara is ArchLibTemplate)
                    writeFile(ara, AmmDefinitions.FILE_EXTENSION_OPERATIONAL_TEMPLATE, ara.serialiseOptAdl2(includeRm = exportWithRm))
        }
    }

    /** Export in [format]; the source and flat forms never include the RM, only the OPTs can. */
    private fun exportArchetypeDto(ara: ArchLibAuthoredArchetype, format: AomFormat) {
        when (form) {
            ExportForm.DIFFERENTIAL ->
                writeDtoFile(ara, AomForm.SRC, format, false)

            ExportForm.FLAT -> {
                writeDtoFile(ara, AomForm.FLAT, format, false)
                if (ara is ArchLibTemplate)
                    writeDtoFile(ara, AomForm.OPT, format, exportWithRm)
            }

            ExportForm.OPTS_ONLY ->
                if (ara is ArchLibTemplate)
                    writeDtoFile(ara, AomForm.OPT, format, exportWithRm)
        }
    }

    private fun writeDtoFile(ara: ArchLibArchetype, dtoForm: AomForm, format: AomFormat, includeRm: Boolean) {
        val content = ara.serialiseDto(dtoForm, format, includeRm)
        writeFile(ara, dtoForm.fileSuffix + format.fileExtension, adl14CodeRestorer?.restoreJson(content, ara) ?: content)
    }

    /**
     * Write [text], ADL2, to the file for [ara] with [extension], in the directory mirroring its
     * source location, with the ADL 1.4 codes restored if requested.
     */
    private fun writeFile(ara: ArchLibArchetype, extension: String, text: String) {
        writeFile(ara, extension, (adl14CodeRestorer?.restoreAdl(text, ara) ?: text).toByteArray(Charsets.UTF_8))
    }

    /** Write [content] to the file for [ara] with [extension], in the directory mirroring its source location. */
    private fun writeFile(ara: ArchLibArchetype, extension: String, content: ByteArray) {
        val targetDir = File(outputDir, mirroredRelativeDir(ara))
        targetDir.mkdirs()
        File(targetDir, ara.id.asFilename() + extension).writeBytes(content)
        summary = summary.copy(filesWritten = summary.filesWritten + 1)
    }

    /**
     * Directory of the source file of [ara], relative to the source root: its shredded form is
     * at `<source root>/<relative dir>/<archetype id root>/vN`.
     */
    private fun mirroredRelativeDir(ara: ArchLibArchetype): String {
        val sourceDir = checkNotNull(File(ara.sourcePath).parentFile?.parentFile) { "invalid source path ${ara.sourcePath} for ${ara.id.physicalId}" }
        return sourceDir.canonicalFile.relativeTo(sourceRootDir.canonicalFile).path
    }
}
