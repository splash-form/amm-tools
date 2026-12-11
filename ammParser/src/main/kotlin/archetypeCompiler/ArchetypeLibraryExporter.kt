package org.splashform.archetypeCompiler

import org.splashform.aom2.model.archetype.OperationalTemplate
import org.splashform.aom2.model.archetype.OptFilter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.splashform.adl14Coding.Adl14CodeRestorer
import org.splashform.aom2.common.AmmDefinitions
import org.splashform.aom2.persistence.AomForm
import org.splashform.aom2.persistence.AomFormat
import org.splashform.aom2.persistence.ArchetypeDtoSerialiser
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchLibAuthoredArchetype
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.archetypeLibrary.ArchetypeLibrary
import org.splashform.archetypeLibrary.ArchetypeLibraryInterface
import org.splashform.grammarUtils.compilerUtils.BuildManager
import org.splashform.swt.SwtGenerator
import org.splashform.swt.SwtRmAttributes
import org.splashform.swt.SwtWriter
import java.io.File

/**
 * Syntaxes archetypes can be exported in: ADL2, or the JSON form of [ArchetypeDtoSerialiser],
 * for fast materialisation.
 */
enum class ExportSyntax {
    ADL2,
    JSON,

    /** The SPLASH web template (swt) of an OPT, flat form (see [org.splashform.swt.SwtGenerator]). */
    SWT_FLAT,

    /** The SPLASH web template of an OPT, structured form. */
    SWT_STRUCTURED;

    /** True for the forms of the SPLASH web template, of OPTs only, written in `gen/swt`. */
    val isSwt: Boolean
        get() = this == SWT_FLAT || this == SWT_STRUCTURED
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
 * The kinds of the files of an export: the differential and flat forms of archetypes, and the
 * operational templates of templates, each in its own directory ([dirName]) of the export
 * directory, and each the serialisation of an [aomForm] in JSON.
 */
enum class ExportFileKind(val dirName: String, val aomForm: AomForm) {
    DIFF(ArchetypeLibraryInterface.DIFF_FILES_DIR, AomForm.SRC),
    FLAT(ArchetypeLibraryInterface.FLAT_FILES_DIR, AomForm.FLAT),
    OPT(ArchetypeLibraryInterface.OPT_FILES_DIR, AomForm.OPT)
}

/**
 * The type of the files of an export of [kind], in [syntax], with RM multiplicities if
 * [includeRm], in the directory [dirName] of the export directory: that of the [kind], e.g.
 * `opt`, or with the RM, its own, e.g. `opt+rm`. Its files are named
 * `<archetype id><extension>`, with the [extension]
 * - in ADL2: `.adls` (differential), `.adl` (flat), `.opt.adl` (operational template);
 * - in JSON: `.diff.json`, `.flat.json`, `.opt.json`;
 *
 * with `+rm` before the syntax extension if the RM is included, e.g. `.opt+rm.json`, `+rm.adl`.
 */
data class ExportFileType(val kind: ExportFileKind, val syntax: ExportSyntax, val includeRm: Boolean) {

    /** The end of the names of the files of this type, after the archetype id, e.g. `.opt+rm.json`. */
    val extension: String
        get() = formSuffix + (if (includeRm) RM_TAG else "") + syntaxExtension

    private val formSuffix: String
        get() = when (syntax) {
            ExportSyntax.ADL2 -> if (kind == ExportFileKind.OPT) AomForm.OPT.fileSuffix else ""
            ExportSyntax.JSON -> kind.aomForm.fileSuffix
            ExportSyntax.SWT_FLAT -> SWT_FLAT_SUFFIX
            ExportSyntax.SWT_STRUCTURED -> SWT_STRUCTURED_SUFFIX
        }

    private val syntaxExtension: String
        get() = when (syntax) {
            ExportSyntax.ADL2 -> if (kind == ExportFileKind.DIFF) AmmDefinitions.FILE_EXTENSION_ARCHETYPE_SOURCE else AmmDefinitions.FILE_EXTENSION_ARCHETYPE_FLAT
            ExportSyntax.JSON, ExportSyntax.SWT_FLAT, ExportSyntax.SWT_STRUCTURED -> AomFormat.JSON.fileExtension
        }

    /** The directory of the files of this type in an export directory, e.g. `opt`, `opt+rm`. */
    val dirName: String
        get() = kind.dirName + (if (includeRm) RM_TAG else "")

    /** The name of the file of this type of the archetype whose id, as a file name, is [idFileName]. */
    fun fileName(idFileName: String): String = idFileName + extension

    /** True if [name] is the name of a file of this type (not of the same type with or without the RM). */
    fun isFileOfType(name: String): Boolean =
        name.endsWith(extension) && (includeRm || !name.removeSuffix(extension).endsWith(RM_TAG))

    /**
     * Remove the files of this type from its directory ([dirName]) in [exportDir] (e.g. those of
     * an earlier export, of since renamed archetypes), and the directories left empty; the other
     * files are kept.
     */
    fun removeFiles(exportDir: File) {
        val dir = File(exportDir, dirName)
        if (dir.isDirectory) {
            dir.walkTopDown().filter { it -> it.isFile && isFileOfType(it.name) }.toList().forEach { it -> it.delete() }
            dir.walkBottomUp().filter { it -> it.isDirectory && it.list().isNullOrEmpty() }.forEach { it -> it.delete() }
        }
    }

    companion object {
        /** Marks the names of files with RM multiplicities included. */
        const val RM_TAG: String = "+rm"

        /** The ends of the names of the files of the SPLASH web templates, before `.json`. */
        const val SWT_FLAT_SUFFIX: String = ".swt.flat"
        const val SWT_STRUCTURED_SUFFIX: String = ".swt.structured"

        /**
         * The types of the files of an export in [form] and [syntax], with RM multiplicities if
         * [includeRm]: these apply to the flat forms in ADL2, and to the OPTs (see
         * [ArchetypeExporterBuildArgs]).
         */
        fun ofExport(form: ExportForm, syntax: ExportSyntax, includeRm: Boolean): List<ExportFileType> =
            when (form) {
                ExportForm.DIFFERENTIAL -> listOf(ExportFileType(ExportFileKind.DIFF, syntax, false))
                ExportForm.FLAT -> listOf(
                    ExportFileType(ExportFileKind.FLAT, syntax, includeRm && syntax == ExportSyntax.ADL2),
                    ExportFileType(ExportFileKind.OPT, syntax, includeRm)
                )
                ExportForm.OPTS_ONLY -> listOf(ExportFileType(ExportFileKind.OPT, syntax, includeRm))
            }
    }
}

/**
 * The outputs of an export that can be chosen (e.g. in the export dialog of the workbench), each
 * of the [fileType] of [kind], [syntax], with the RM or not ([includeRm]). If
 * [isAlwaysAdl2Coded], the output has ADL 2 coding whatever the coding asked for: the
 * differential JSON is the compiler cache, so must match the compiler's (ADL 2-coded)
 * archetypes. [isDefault] if chosen by default.
 */
enum class ExportOutput(val kind: ExportFileKind, val syntax: ExportSyntax, val includeRm: Boolean,
                        val isAlwaysAdl2Coded: Boolean, val isDefault: Boolean) {
    ADL2_DIFF(ExportFileKind.DIFF, ExportSyntax.ADL2, false, false, true),
    ADL2_FLAT(ExportFileKind.FLAT, ExportSyntax.ADL2, false, false, false),
    ADL2_OPT(ExportFileKind.OPT, ExportSyntax.ADL2, false, false, true),
    ADL2_OPT_RM(ExportFileKind.OPT, ExportSyntax.ADL2, true, false, true),
    JSON_DIFF(ExportFileKind.DIFF, ExportSyntax.JSON, false, true, true),
    JSON_FLAT(ExportFileKind.FLAT, ExportSyntax.JSON, false, false, true),
    JSON_OPT(ExportFileKind.OPT, ExportSyntax.JSON, false, false, false),
    JSON_OPT_RM(ExportFileKind.OPT, ExportSyntax.JSON, true, false, true),
    SWT_FLAT(ExportFileKind.OPT, ExportSyntax.SWT_FLAT, false, false, false),
    SWT_STRUCTURED(ExportFileKind.OPT, ExportSyntax.SWT_STRUCTURED, false, false, false);

    val fileType: ExportFileType
        get() = ExportFileType(kind, syntax, includeRm)

    /** The directory of the files of this output, relative to the library root, e.g. `gen/json/opt+rm`. */
    val dirName: String
        get() = "${ArchetypeLibraryInterface.generatedDirName(syntax)}/${fileType.dirName}"

    companion object {
        val defaults: Set<ExportOutput> = entries.filter { it -> it.isDefault }.toSet()
    }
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
 *
 * If [fileTypes] is given, the files written are of those types (all in [syntax]), rather than
 * those of [form] and [exportWithRm] (see [ExportFileType.ofExport]).
 *
 * [swtRmAttributes]: the RM attributes not constrained generated in the SPLASH web templates.
 *
 * [optFilter], if given, reduces every OPT output (ADL2, JSON, with or without the RM, and the
 * SPLASH web templates) to its languages and terminologies (see [OperationalTemplate.filtered]).
 */
data class ArchetypeExporterBuildArgs(
    val library: ArchetypeLibrary,
    val exportDir: String,
    val sourceRootDir: String,
    val syntax: ExportSyntax,
    val form: ExportForm,
    val exportWithRm: Boolean,
    val restoreAdl14Codes: Boolean = false,
    val fileTypes: List<ExportFileType>? = null,
    val swtRmAttributes: SwtRmAttributes = SwtRmAttributes.MANDATORY,
    val optFilter: OptFilter? = null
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
 * forms have them applied. Each form goes in its own directory of the export directory, with
 * files named from the archetype id, with the extension of the form (see [ExportFileType]).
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

    /** The types of the files written. */
    private var fileTypes: List<ExportFileType> = emptyList()

    /** The RM attributes not constrained generated in the SPLASH web templates. */
    private var swtRmAttributes: SwtRmAttributes = SwtRmAttributes.MANDATORY

    private var optFilter: OptFilter? = null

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
        fileTypes = exportArgs.fileTypes ?: ExportFileType.ofExport(form, syntax, exportWithRm)
        swtRmAttributes = exportArgs.swtRmAttributes
        optFilter = exportArgs.optFilter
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

    override fun consoleStartProgressMessage(): String =
        "Exporting archetypes as $syntax (${fileTypes.joinToString(", ") { it -> it.dirName }}) to $outputDir"

    override fun consoleFinishProgressMessage(): String = "Finished exporting archetypes"

    override fun consoleInterruptedMessage(): String = "Archetype export interrupted"

    // ------------ Implementation ------------

    /** Generate serialised output under [outputDir] from [ara]. */
    private fun processArchetype(ara: ArchLibArchetype) {
        if (!isInterrupted) {
            if (ara is ArchLibAuthoredArchetype && (fileTypes.any { it -> it.kind != ExportFileKind.OPT } || ara is ArchLibTemplate)) {
                if (ara.isValid)
                    try {
                        exportArchetype(ara)
                    } catch (e: Exception) {
                        ara.library.logger.error { "export of ${ara.id.physicalId} failed: ${e.message}" }
                        summary = summary.copy(failed = summary.failed + 1)
                    }
                else
                    summary = summary.copy(invalidSkipped = summary.invalidSkipped + 1)
            }
            updateProgress()
        }
    }

    /** Write the files of the [fileTypes] for [ara]: those of the operational templates only for a template. */
    private fun exportArchetype(ara: ArchLibAuthoredArchetype) {
        fileTypes.filter { it -> it.kind != ExportFileKind.OPT || ara is ArchLibTemplate }.forEach { it ->
            writeFile(ara, it, serialise(ara, it))
        }
    }

    /** [ara] serialised as a file of [type], with the ADL 1.4 codes restored if requested. */
    private fun serialise(ara: ArchLibAuthoredArchetype, type: ExportFileType): ByteArray =
        when (type.syntax) {
            ExportSyntax.ADL2 -> {
                val text = when (type.kind) {
                    ExportFileKind.DIFF -> ara.serialiseDifferentialAdl2()
                    ExportFileKind.FLAT -> ara.serialiseFlatAdl2(includeRm = type.includeRm)
                    ExportFileKind.OPT -> (ara as ArchLibTemplate).serialiseOptAdl2(includeRm = type.includeRm, filter = optFilter)
                }
                (adl14CodeRestorer?.restoreAdl(text, ara) ?: text).toByteArray(Charsets.UTF_8)
            }

            ExportSyntax.JSON -> {
                val content = if (type.kind == ExportFileKind.OPT)
                    (ara as ArchLibTemplate).serialiseOptDto(AomFormat.JSON, type.includeRm, optFilter)
                else
                    ara.serialiseDto(type.kind.aomForm, AomFormat.JSON, type.includeRm)
                adl14CodeRestorer?.restoreJson(content, ara) ?: content
            }

            ExportSyntax.SWT_FLAT, ExportSyntax.SWT_STRUCTURED -> {
                val template = ara as ArchLibTemplate
                val restorer = adl14CodeRestorer
                val generator = SwtGenerator(template.optFiltered(filter = optFilter), template.refModel, null, swtRmAttributes,
                    { code, archetypeRef -> restorer?.adl14Code(code, archetypeRef) ?: code })
                val root = generator.generate()
                if (generator.pathsTruncated > 0)
                    ara.library.logger.warn { "web template of ${ara.id.physicalId}: ${generator.pathsTruncated} elements deeper than ${SwtGenerator.MAX_PATH_DEPTH} path segments left out" }
                val json = if (type.syntax == ExportSyntax.SWT_FLAT) SwtWriter.flat(root) else SwtWriter.structured(root)
                SWT_JSON.encodeToString(JsonObject.serializer(), json).toByteArray(Charsets.UTF_8)
            }
        }

    /** Write [content] to the file of [type] for [ara], in the directory of [type] mirroring its source location. */
    private fun writeFile(ara: ArchLibArchetype, type: ExportFileType, content: ByteArray) {
        val targetDir = File(File(outputDir, type.dirName), mirroredRelativeDir(ara))
        targetDir.mkdirs()
        File(targetDir, type.fileName(ara.id.asFilename())).writeBytes(content)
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

/** The JSON format of the SPLASH web templates written. */
private val SWT_JSON: Json = Json { prettyPrint = true }
