package org.splashform.archetypeCompiler

import org.splashform.archetypeLibrary.ArchetypeLibrary
import org.splashform.archetypeLibrary.ArchetypeLibraryInterface
import java.io.File
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.splashform.grammarUtils.compilerUtils.BuildManager
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Boilerplate coverage for the Task05 ARCHETYPE_COMPILER conversion, pending real integration. */
class ArchetypeCompilerTest {

    @Test
    fun testArchetypeCompilersAreIndependent() {
        val compiler = ArchetypeLibraryCompiler()
        compiler.setupBuild(ArchetypeCompilerBuildArgs(emptyLibrary(), fromScratch = true))
        assertEquals(BuildManager.ExecutionState.IS_SETUP, compiler.executionState)
        assertEquals(BuildManager.ExecutionState.INITIAL, ArchetypeLibraryCompiler().executionState)
    }

    @Test
    fun testNewArchetypeCompilerStartsInInitialState() {
        val compiler = ArchetypeLibraryCompiler()
        assertEquals(BuildManager.ExecutionState.INITIAL, compiler.executionState)
        assertTrue(compiler.isInInitialState)
    }

    @Test
    fun testCompilationStateCodesAreDistinct() {
        val codes = CompilationState.entries.map { it -> it.code }
        assertEquals(codes.size, codes.toSet().size)
    }

    @Test
    fun testBuildArgsHoldFromScratchFlag() {
        val args = ArchetypeCompilerBuildArgs(emptyLibrary(), fromScratch = true)
        assertTrue(args.fromScratch)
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
