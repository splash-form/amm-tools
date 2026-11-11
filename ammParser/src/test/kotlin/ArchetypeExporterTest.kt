package org.splashform.archetypeCompiler

import org.splashform.archetypeLibrary.ArchetypeLibrary
import org.splashform.archetypeLibrary.ArchetypeLibraryInterface
import java.io.File
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.splashform.grammarUtils.compilerUtils.BuildManager
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Boilerplate coverage for the ARCHETYPE_EXPORTER conversion, pending real integration. */
class ArchetypeExporterTest {

    @Test
    fun testArchetypeExportersAreIndependent() {
        val exporter = ArchetypeLibraryExporter()
        exporter.setupBuild(ArchetypeExporterBuildArgs(emptyLibrary(), tempDir.path, tempDir.path, ExportSyntax.ADL2, ExportForm.FLAT, false))
        assertEquals(BuildManager.ExecutionState.IS_SETUP, exporter.executionState)
        assertEquals(BuildManager.ExecutionState.INITIAL, ArchetypeLibraryExporter().executionState)
    }

    @Test
    fun testNewArchetypeExporterStartsInInitialState() {
        val exporter = ArchetypeLibraryExporter()
        assertEquals(BuildManager.ExecutionState.INITIAL, exporter.executionState)
        assertTrue(exporter.isInInitialState)
    }

    @Test
    fun testBuildArgsHoldExportSettings() {
        val args = ArchetypeExporterBuildArgs(
            library = emptyLibrary(),
            exportDir = "/tmp",
            sourceRootDir = "/tmp",
            syntax = ExportSyntax.ADL2,
            form = ExportForm.FLAT,
            exportWithRm = false
        )
        assertEquals(ExportSyntax.ADL2, args.syntax)
        assertEquals(ExportForm.FLAT, args.form)
    }

    @Test
    fun testExportSummariesAdd() {
        val total = ArchetypeExportSummary(3, 1, 0) + ArchetypeExportSummary(2, 0, 1)
        assertEquals(ArchetypeExportSummary(5, 1, 1), total)
    }

    @TempDir
    lateinit var tempDir: File

    /** An empty library, in [tempDir]. */
    private fun emptyLibrary(): ArchetypeLibrary {
        File(tempDir, ArchetypeLibraryInterface.DEFINITION_FILE_NAME).writeText("{}")
        File(tempDir, "adl2").mkdir()
        return ArchetypeLibrary(ArchetypeLibraryInterface(tempDir.path))
    }
}
