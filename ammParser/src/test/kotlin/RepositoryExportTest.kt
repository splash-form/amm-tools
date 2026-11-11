import org.junit.jupiter.api.Test
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.aom2.common.AmmDefinitions
import org.splashform.archetypeCompiler.ArchetypeExportSummary
import org.splashform.archetypeCompiler.ExportForm
import org.splashform.archetypeCompiler.ExportSyntax
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.archetypeLibrary.ArchetypeLibraryInterface
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Export of a whole library (the SPLASH demonstration templates, and the archetypes they use) via
 * [ArchetypeLibraryInterface.export], to the library's `adl2-gen` / `adl2-gen+rm` directories.
 */
class RepositoryExportTest {

    private val repoPath: File = TestRepositories.templateRepoPath

    private val adl2Dir: File = ArchetypeLibraryInterface.libraryLegacyDir(repoPath.absolutePath)

    @Test
    fun optsOnlyThenFlatExportMirrorsAdl2Structure() {
        TestRepositories.registerTemplates()
        val genDir = ArchetypeLibraryInterface.libraryGeneratedDir(repoPath.absolutePath, false)

        // a file left over from an earlier export must not survive
        val staleFile = File(genDir, "stale/old-name.v1.0.0.adl")
        staleFile.parentFile.mkdirs()
        staleFile.writeText("stale")

        // OPTs only
        val optsSummary = export(ExportForm.OPTS_ONLY, false)
        assertFalse(staleFile.exists(), "stale file not removed")
        val optsFiles = generatedFiles(genDir)
        assertTrue(optsFiles.isNotEmpty())
        assertTrue(optsFiles.all { it -> it.name.endsWith(AmmDefinitions.FILE_EXTENSION_OPERATIONAL_TEMPLATE) }, optsFiles.toString())
        assertEquals(validTemplateCount(), optsSummary.filesWritten)

        // flat, with an OPT for each template
        val flatSummary = export(ExportForm.FLAT, false)
        val files = generatedFiles(genDir)
        assertEquals(flatSummary.filesWritten, files.size)
        assertTrue(files.none { it -> it.name.endsWith(AmmDefinitions.FILE_EXTENSION_ARCHETYPE_SOURCE) })
        assertEquals(validTemplateCount(), files.count { it -> it.name.endsWith(AmmDefinitions.FILE_EXTENSION_OPERATIONAL_TEMPLATE) })
        assertTrue(files.count { it -> it.name.endsWith(AmmDefinitions.FILE_EXTENSION_ARCHETYPE_FLAT) } > validTemplateCount())

        assertMirrorsAdl2(genDir, files)

        // the template is in the directory corresponding to its source file, under its id-based name
        val templateDir = File(genDir, TEMPLATE_SOURCE_DIR)
        val flatTemplate = File(templateDir, CLINICAL_INFO_ID + AmmDefinitions.FILE_EXTENSION_ARCHETYPE_FLAT)
        val opt = File(templateDir, CLINICAL_INFO_ID + AmmDefinitions.FILE_EXTENSION_OPERATIONAL_TEMPLATE)
        assertTrue(flatTemplate.isFile, "missing $flatTemplate")
        assertTrue(opt.isFile, "missing $opt")
        val flatTemplateText = flatTemplate.readText()
        assertTrue(flatTemplateText.startsWith("template ("))
        // the flat template includes its overlays, in flat form
        assertEquals(CLINICAL_INFO_OVERLAY_COUNT, Regex("^template_overlay$", RegexOption.MULTILINE).findAll(flatTemplateText).count())
        assertTrue(opt.readText().startsWith("operational_template ("))
    }

    @Test
    fun flatExportWithRmGoesToSeparateDirectory() {
        TestRepositories.registerTemplates()
        val genRmDir = ArchetypeLibraryInterface.libraryGeneratedDir(repoPath.absolutePath, true)
        assertEquals(ArchetypeLibraryInterface.GENERATED_FILES_WITH_RM_DIR, genRmDir.name)

        val summary = export(ExportForm.FLAT, true)
        val files = generatedFiles(genRmDir)
        assertEquals(summary.filesWritten, files.size)
        assertMirrorsAdl2(genRmDir, files)

        // RM multiplicities are included: there are more existence constraints than in the source
        val optRm = File(File(genRmDir, TEMPLATE_SOURCE_DIR), CLINICAL_INFO_ID + AmmDefinitions.FILE_EXTENSION_OPERATIONAL_TEMPLATE).readText()
        val source = File(adl2Dir, "$TEMPLATE_SOURCE_DIR/$CLINICAL_INFO_ID${AmmDefinitions.FILE_EXTENSION_ARCHETYPE_SOURCE}").readText()
        assertTrue(EXISTENCE.findAll(optRm).count() > EXISTENCE.findAll(source).count())
    }

    // ---------------- Implementation ----------------

    private fun export(form: ExportForm, includeRm: Boolean): ArchetypeExportSummary {
        val summary = TestRepositories.libraryInterface(repoPath).export(form, ExportSyntax.ADL2, includeRm)
        assertEquals(0, summary.failed, "export failures: $summary")
        assertTrue(summary.filesWritten > 0)
        return summary
    }

    /** All generated artefact files under [dir]. */
    private fun generatedFiles(dir: File): List<File> =
        dir.walkTopDown()
            .filter { it -> it.isFile }
            .toList()

    /** Every generated file is in a directory that also exists in `adl2`. */
    private fun assertMirrorsAdl2(genDir: File, files: List<File>) {
        files.forEach { file ->
            val relDir = file.parentFile.relativeTo(genDir).path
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
        private val EXISTENCE = Regex("""\bexistence matches \{""")
    }
}
