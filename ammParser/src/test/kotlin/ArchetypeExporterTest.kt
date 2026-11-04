package org.splashform.archetypeCompiler

import org.splashform.adl2Common.ArchetypeEnv
import org.junit.jupiter.api.Test
import org.splashform.grammarUtils.compilerUtils.BuildManager
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Boilerplate coverage for the ARCHETYPE_EXPORTER conversion, pending real integration. */
class ArchetypeExporterTest {

    @Test
    fun testSharedArchetypeExporterIsASingleton() {
        assertSame(ArchetypeEnv.archetypeLibraryExporter, ArchetypeEnv.archetypeLibraryExporter)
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
}
