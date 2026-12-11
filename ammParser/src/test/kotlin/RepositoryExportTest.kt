import org.junit.jupiter.api.Test
import org.splashform.aom2.model.archetype.OptFilter
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.aom2.common.AmmDefinitions
import org.splashform.archetypeCompiler.ArchetypeExportSummary
import org.splashform.archetypeCompiler.ExportFileKind
import org.splashform.archetypeCompiler.ExportFileType
import org.splashform.archetypeCompiler.ExportForm
import org.splashform.archetypeCompiler.ExportOutput
import org.splashform.archetypeCompiler.ExportSyntax
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.archetypeLibrary.ArchetypeLibraryInterface
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Export of a whole library (the SPLASH demonstration templates, and the archetypes they use) via
 * [ArchetypeLibraryInterface.export], to the library's `gen/adl2` directory: the flat forms in
 * `flat`, the OPTs in `opt`.
 */
class RepositoryExportTest {

    private val repoPath: File = TestRepositories.templateRepoPath

    private val adl2Dir: File = ArchetypeLibraryInterface.libraryLegacyDir(repoPath.absolutePath)

    private val genDir: File = ArchetypeLibraryInterface.libraryGeneratedDir(repoPath.absolutePath, ExportSyntax.ADL2)

    private val flatDir: File = File(genDir, ArchetypeLibraryInterface.FLAT_FILES_DIR)

    private val optDir: File = File(genDir, ArchetypeLibraryInterface.OPT_FILES_DIR)

    @Test
    fun generatedDirectoryIsThatOfTheSyntax() {
        assertEquals(File(File(repoPath.absolutePath, "gen"), "adl2"), genDir)
        assertEquals("gen/json", ArchetypeLibraryInterface.generatedDirName(ExportSyntax.JSON))
    }

    @Test
    fun optsOnlyThenFlatExportMirrorsAdl2Structure() {
        TestRepositories.registerTemplates()

        // an OPT left over from an earlier export must not survive; other files must
        val staleFile = File(optDir, "stale/old-name.v1.0.0$OPT_EXTENSION")
        staleFile.parentFile.mkdirs()
        staleFile.writeText("stale")
        val otherFile = File(genDir, "${ArchetypeLibraryInterface.DIFF_FILES_DIR}/kept/other.v1.0.0.adls")
        otherFile.parentFile.mkdirs()
        otherFile.writeText("kept")

        // OPTs only
        try {
            val optsSummary = export(ExportForm.OPTS_ONLY, false)
            assertFalse(staleFile.exists(), "stale file not removed")
            assertFalse(staleFile.parentFile.exists(), "empty directory not removed")
            assertTrue(otherFile.isFile, "file of another form removed")
            val optsFiles = generatedFiles(optDir)
            assertTrue(optsFiles.isNotEmpty())
            assertTrue(optsFiles.all { it -> it.name.endsWith(OPT_EXTENSION) }, optsFiles.toString())
            assertEquals(validTemplateCount(), optsSummary.filesWritten)
            assertEquals(validTemplateCount(), optsFiles.size)
        } finally {
            otherFile.parentFile.deleteRecursively()
            otherFile.parentFile.parentFile.delete()  // the diff directory, if now empty
        }

        // flat, with an OPT for each template
        val flatSummary = export(ExportForm.FLAT, false)
        val flatFiles = generatedFiles(flatDir)
        val optFiles = generatedFiles(optDir)
        assertEquals(flatSummary.filesWritten, flatFiles.size + optFiles.size)
        assertTrue(flatFiles.all { it -> it.name.endsWith(AmmDefinitions.FILE_EXTENSION_ARCHETYPE_FLAT) && !it.name.endsWith(OPT_EXTENSION) }, flatFiles.toString())
        assertEquals(validTemplateCount(), optFiles.size)
        assertTrue(flatFiles.size > validTemplateCount())

        assertMirrorsAdl2(flatDir, flatFiles)
        assertMirrorsAdl2(optDir, optFiles)

        // the template is in the directory corresponding to its source file, under its id-based name
        val flatTemplate = File(File(flatDir, TEMPLATE_SOURCE_DIR), CLINICAL_INFO_ID + AmmDefinitions.FILE_EXTENSION_ARCHETYPE_FLAT)
        val opt = File(File(optDir, TEMPLATE_SOURCE_DIR), CLINICAL_INFO_ID + OPT_EXTENSION)
        assertTrue(flatTemplate.isFile, "missing $flatTemplate")
        assertTrue(opt.isFile, "missing $opt")
        val flatTemplateText = flatTemplate.readText()
        assertTrue(flatTemplateText.startsWith("template ("))
        // the flat template includes its overlays, in flat form
        assertEquals(CLINICAL_INFO_OVERLAY_COUNT, Regex("^template_overlay$", RegexOption.MULTILINE).findAll(flatTemplateText).count())
        assertTrue(opt.readText().startsWith("operational_template ("))
    }

    @Test
    fun flatExportWithRmIsNamedApart() {
        TestRepositories.registerTemplates()
        export(ExportForm.FLAT, false)
        val summary = export(ExportForm.FLAT, true)

        // the files with RM multiplicities are named apart from (and leave) those without, in their own directories
        val flatRmDir = File(genDir, ArchetypeLibraryInterface.FLAT_FILES_DIR + RM_TAG)
        val optRmDir = File(genDir, ArchetypeLibraryInterface.OPT_FILES_DIR + RM_TAG)
        val rmFiles = generatedFiles(flatRmDir, withRm = true) + generatedFiles(optRmDir, withRm = true)
        assertEquals(summary.filesWritten, rmFiles.size)
        assertMirrorsAdl2(flatDir, generatedFiles(flatDir))
        assertMirrorsAdl2(flatRmDir, rmFiles.filter { it -> it.startsWith(flatRmDir) })
        assertTrue(File(File(flatRmDir, TEMPLATE_SOURCE_DIR), "$CLINICAL_INFO_ID$RM_TAG${AmmDefinitions.FILE_EXTENSION_ARCHETYPE_FLAT}").isFile)
        assertTrue(File(File(flatDir, TEMPLATE_SOURCE_DIR), "$CLINICAL_INFO_ID${AmmDefinitions.FILE_EXTENSION_ARCHETYPE_FLAT}").isFile)
        assertTrue(File(File(optDir, TEMPLATE_SOURCE_DIR), "$CLINICAL_INFO_ID$OPT_EXTENSION").isFile)

        // RM multiplicities are included: there are more existence constraints than in the source
        val optRm = File(File(optRmDir, TEMPLATE_SOURCE_DIR), "$CLINICAL_INFO_ID.opt$RM_TAG${AmmDefinitions.FILE_EXTENSION_ARCHETYPE_FLAT}").readText()
        val source = File(adl2Dir, "$TEMPLATE_SOURCE_DIR/$CLINICAL_INFO_ID${AmmDefinitions.FILE_EXTENSION_ARCHETYPE_SOURCE}").readText()
        assertTrue(EXISTENCE.findAll(optRm).count() > EXISTENCE.findAll(source).count())
    }

    @Test
    fun outputsAreExportedEachInItsDirectory() {
        TestRepositories.registerTemplates()
        val libraryInterface = TestRepositories.libraryInterface(repoPath)
        val outputs = listOf(ExportOutput.ADL2_OPT_RM, ExportOutput.JSON_DIFF, ExportOutput.JSON_OPT_RM)
        outputs.forEach { it -> File(repoPath, it.dirName).deleteRecursively() }
        val summary = libraryInterface.export(outputs)
        assertEquals(0, summary.failed, "export failures: $summary")

        val files = outputs.associateWith { it -> File(repoPath, it.dirName).walkTopDown().filter { file -> file.isFile }.toList() }
        assertEquals(summary.filesWritten, files.values.sumOf { it -> it.size })
        outputs.forEach { output ->
            assertTrue(files.getValue(output).isNotEmpty(), "no files in ${output.dirName}")
            assertTrue(files.getValue(output).all { it -> output.fileType.isFileOfType(it.name) }, "other files in ${output.dirName}")
        }
        assertEquals(validTemplateCount(), files.getValue(ExportOutput.ADL2_OPT_RM).size)
        assertEquals(validTemplateCount(), files.getValue(ExportOutput.JSON_OPT_RM).size)
        assertTrue(files.getValue(ExportOutput.JSON_DIFF).size > validTemplateCount())
        assertEquals(listOf("gen/adl2/opt+rm", "gen/json/diff", "gen/json/opt+rm"), outputs.map { it -> it.dirName })
    }

    /** The OPT outputs are reduced by the OPT filter given (Task24): here, to no term bindings. */
    @Test
    fun optOutputsAreFiltered() {
        TestRepositories.registerTemplates()
        val libraryInterface = TestRepositories.libraryInterface(repoPath)
        val outputs = listOf(ExportOutput.ADL2_OPT, ExportOutput.JSON_OPT)
        fun optFiles(filter: OptFilter?): List<File> {
            val summary = libraryInterface.export(outputs, optFilter = filter)
            assertEquals(0, summary.failed, "export failures: $summary")
            return outputs.flatMap { it -> File(repoPath, it.dirName).walkTopDown().filter { file -> file.isFile }.toList() }
        }
        fun hasBindings(file: File): Boolean = file.readText().let { it -> it.contains("term_bindings = <") || it.contains("\"openehr\":") }

        val filtered = optFiles(OptFilter(setOf("en"), emptySet()))
        assertEquals(2 * validTemplateCount(), filtered.size)
        filtered.forEach { it -> assertFalse(hasBindings(it), it.path) }
        // and unfiltered, last, so that the repository's generated OPTs are left whole
        assertTrue(optFiles(null).any { it -> hasBindings(it) }, "no OPT with bindings")
    }

    @Test
    fun exportFilesAreNamedByFormSyntaxAndRm() {
        val id = "openEHR-EHR-OBSERVATION.x.v1.0.0"
        fun names(form: ExportForm, syntax: ExportSyntax, includeRm: Boolean): List<String> =
            ExportFileType.ofExport(form, syntax, includeRm).map { it -> "${it.dirName}/${it.fileName(id)}" }

        assertEquals(listOf("diff/$id.adls"), names(ExportForm.DIFFERENTIAL, ExportSyntax.ADL2, true))
        assertEquals(listOf("flat/$id.adl", "opt/$id.opt.adl"), names(ExportForm.FLAT, ExportSyntax.ADL2, false))
        assertEquals(listOf("flat+rm/$id+rm.adl", "opt+rm/$id.opt+rm.adl"), names(ExportForm.FLAT, ExportSyntax.ADL2, true))
        assertEquals(listOf("diff/$id.diff.json"), names(ExportForm.DIFFERENTIAL, ExportSyntax.JSON, false))
        assertEquals(listOf("flat/$id.flat.json", "opt+rm/$id.opt+rm.json"), names(ExportForm.FLAT, ExportSyntax.JSON, true))
        assertEquals(listOf("opt/$id.opt.json"), names(ExportForm.OPTS_ONLY, ExportSyntax.JSON, false))

        // a type recognises only its own files, with or without the RM
        val flatAdl = ExportFileType(ExportFileKind.FLAT, ExportSyntax.ADL2, false)
        assertTrue(flatAdl.isFileOfType("$id.adl"))
        assertFalse(flatAdl.isFileOfType("$id+rm.adl"))
        assertTrue(ExportFileType(ExportFileKind.FLAT, ExportSyntax.ADL2, true).isFileOfType("$id+rm.adl"))
    }

    // ---------------- Implementation ----------------

    private fun export(form: ExportForm, includeRm: Boolean): ArchetypeExportSummary {
        val summary = TestRepositories.libraryInterface(repoPath).export(form, ExportSyntax.ADL2, includeRm)
        assertEquals(0, summary.failed, "export failures: $summary")
        assertTrue(summary.filesWritten > 0)
        return summary
    }

    /** The generated artefact files under [dir], without RM multiplicities (or with them, if [withRm]). */
    private fun generatedFiles(dir: File, withRm: Boolean = false): List<File> =
        dir.walkTopDown()
            .filter { it -> it.isFile && it.name.contains("$RM_TAG.") == withRm }
            .toList()

    /** Every generated file is in a directory (relative to the directory [formDir] of its form) that also exists in `adl2`. */
    private fun assertMirrorsAdl2(formDir: File, files: List<File>) {
        files.forEach { file ->
            val relDir = file.parentFile.relativeTo(formDir).path
            assertTrue(File(adl2Dir, relDir).isDirectory, "$file has no corresponding directory in $adl2Dir")
        }
    }

    /** Number of valid templates in the library. */
    private fun validTemplateCount(): Int {
        var count = 0
        ArchetypeEnv.libraries.library(TestRepositories.libraryInterface(repoPath).key).doAllArchetypes { it ->
            if (it is ArchLibTemplate && it.isValid) count++
        }
        return count
    }

    companion object {
        private const val CLINICAL_INFO_ID = "openEHR-EHR-COMPOSITION.t_clinical_info_ds_sf.v1.0.0"
        private const val CLINICAL_INFO_OVERLAY_COUNT = 8
        private const val TEMPLATE_SOURCE_DIR = "templates"
        private const val OPT_EXTENSION = ".opt.adl"
        private const val RM_TAG = "+rm"
        private val EXISTENCE = Regex("""\bexistence matches \{""")
    }
}
