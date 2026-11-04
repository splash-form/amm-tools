package org.splashform.archetypeCompiler

import org.splashform.adl2Common.ArchetypeEnv
import org.junit.jupiter.api.Test
import org.splashform.grammarUtils.compilerUtils.BuildManager
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Boilerplate coverage for the Task05 ARCHETYPE_COMPILER conversion, pending real integration. */
class ArchetypeCompilerTest {

    @Test
    fun testSharedArchetypeCompilerIsASingleton() {
        assertSame(ArchetypeEnv.archetypeLibraryCompiler, ArchetypeEnv.archetypeLibraryCompiler)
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
        val args = ArchetypeCompilerBuildArgs(fromScratch = true)
        assertTrue(args.fromScratch)
    }
}
