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
            syntax = "ADL",
            exportFlat = true,
            exportWithRm = false,
            optsOnly = false
        )
        assertEquals("ADL", args.syntax)
        assertTrue(args.exportFlat)
    }
}
