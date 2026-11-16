import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.ArchetypeLibraryCompiler
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeLibrary.ArchetypeWorkspace
import org.splashform.grammarUtils.LogLevel
import org.splashform.grammarUtils.Logger
import org.splashform.grammarUtils.LoggerSink
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Independence of workspaces: the same repository read in two workspaces gives two independent libraries. */
class ArchetypeWorkspaceTest {

    @BeforeEach
    fun registerTemplates() {
        // shreds the repository, if not already done
        TestRepositories.registerTemplates()
    }

    @Test
    fun workspacesHaveIndependentLibraries() {
        val (first, second) = List(2) { _ -> workspaceWithTemplates() }
        val firstLibrary = first.libraries.library(first.libraries.keys.single())
        val secondLibrary = second.libraries.library(second.libraries.keys.single())

        assertNotSame(firstLibrary, secondLibrary)
        val firstAra = firstLibrary.archetypeWithId(TEMPLATE_ID)
        val secondAra = secondLibrary.archetypeWithId(TEMPLATE_ID)
        assertNotSame(firstAra, secondAra)
        assertSame(firstLibrary, firstAra.library)
        assertSame(secondLibrary, secondAra.library)
    }

    @Test
    fun librariesOfWorkspacesCompileConcurrently() {
        val libraries = List(2) { _ -> workspaceWithTemplates() }.map { it -> it.libraries.single().library }
        val executor = Executors.newFixedThreadPool(libraries.size)
        try {
            executor.invokeAll(libraries.map { library ->
                Callable {
                    val compiler = ArchetypeLibraryCompiler()
                    compiler.setupBuild(ArchetypeCompilerBuildArgs(library, fromScratch = true))
                    compiler.buildAll()
                }
            }).forEach { it -> it.get() }
        } finally {
            executor.shutdown()
        }
        libraries.forEach { library ->
            val ara = library.archetypeWithId(TEMPLATE_ID)
            assertEquals(CompilationState.VALIDATED, ara.compilationState, "${ara.id.physicalId} not validated")
        }
    }

    @Test
    fun theMessagesOfALibraryGoToItsLogger() {
        val lines = mutableListOf<String>()
        val logger = Logger(LoggerSink { level, message -> lines.add("$level ${message()}") })
        val global = mutableListOf<String>()
        val savedSink = Logger.sink
        try {
            Logger.sink = LoggerSink { level, message -> if (level == LogLevel.WARN || level == LogLevel.ERROR) global.add(message()) }
            val workspace = ArchetypeWorkspace().also { it -> it.libraries.extend(TestRepositories.templateRepoPath.absolutePath, logger) }
            val libraryInterface = workspace.libraries.single()
            assertSame(logger, libraryInterface.logger)
            libraryInterface.reportingLevel = LogLevel.WARN
            val compiler = ArchetypeLibraryCompiler()
            compiler.setupBuild(ArchetypeCompilerBuildArgs(libraryInterface.library, fromScratch = true))
            compiler.buildAll()

            // (the library compiles without errors or warnings) a warning of an archetype
            val ara = libraryInterface.library.archetypeWithId(TEMPLATE_ID)
            ara.errors.reportWarning("archetype", ara.id.physicalId, 1, "a warning")
            ara.logErrors()
        } finally {
            Logger.sink = savedSink
        }
        assertTrue(lines.any { it -> it.startsWith("WARN") && TEMPLATE_ID in it } && lines.any { it -> "a warning" in it }, lines.toString())
        assertTrue(global.isEmpty(), global.take(5).toString())
    }

    @Test
    fun compilingALibraryReportsEachArchetype() {
        val libraryInterface = workspaceWithTemplates().libraries.single()
        val attempted = mutableSetOf<String>()
        libraryInterface.compile(fromScratch = true) { it -> attempted.add(it.qualifiedName) }
        val library = libraryInterface.library
        assertEquals(library.archetypeCount, attempted.size)
        assertEquals(CompilationState.VALIDATED, library.archetypeWithId(TEMPLATE_ID).compilationState)
    }

    @Test
    fun aCompileCancelledStops() {
        val libraryInterface = workspaceWithTemplates().libraries.single()
        val attempted = mutableSetOf<String>()
        libraryInterface.compile(fromScratch = true, isCancelled = { attempted.isNotEmpty() }) { it -> attempted.add(it.qualifiedName) }
        assertTrue(attempted.size < libraryInterface.library.archetypeCount, "${attempted.size} of ${libraryInterface.library.archetypeCount}")
        // and the library can be compiled again
        libraryInterface.compile()
        assertEquals(CompilationState.VALIDATED, libraryInterface.library.archetypeWithId(TEMPLATE_ID).compilationState)
    }

    @Test
    fun anArchetypeIsCompiledWithItsLineage() {
        val libraryInterface = workspaceWithTemplates().libraries.single()
        val ara = libraryInterface.library.archetypeWithId(TEMPLATE_ID)
        libraryInterface.compile(ara)
        assertEquals(CompilationState.VALIDATED, ara.compilationState)
    }

    private fun workspaceWithTemplates(): ArchetypeWorkspace =
        ArchetypeWorkspace().also { it -> it.libraries.extend(TestRepositories.templateRepoPath.absolutePath) }

    companion object {
        private const val TEMPLATE_ID: String = "openEHR-EHR-COMPOSITION.t_clinical_info_ds_sf.v1.0.0"
    }
}
