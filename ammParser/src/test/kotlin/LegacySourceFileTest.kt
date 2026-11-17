import org.junit.jupiter.api.Test
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchLibTemplateOverlay
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** [org.splashform.archetypeLibrary.ArchetypeLibraryInterface.legacySourceFile]: the `adl2` source file of a shredded archetype. */
class LegacySourceFileTest {

    @Test
    fun eachArchetypeHasItsSourceFile() {
        TestRepositories.registerTemplates()
        val repoPath = TestRepositories.templateRepoPath
        val libraryInterface = TestRepositories.libraryInterface(repoPath)
        val archetypes = mutableListOf<ArchLibArchetype>()
        TestRepositories.useLibrary(repoPath, false).doAllArchetypes { it -> if (it !is ArchLibTemplateOverlay) archetypes.add(it) }
        assertTrue(archetypes.size > 20, "only ${archetypes.size} archetypes")

        val legacyDir = libraryInterface.legacyDir.canonicalFile
        val missing = archetypes.filter { it ->
            val file = libraryInterface.legacySourceFile(File(it.sourcePath), it.id)
            file == null || !file.canonicalPath.startsWith(legacyDir.path) || it.id.physicalId !in file.readText()
        }
        assertEquals(emptyList(), missing.map { it -> it.id.physicalId })
    }

    @Test
    fun noSourceFileOutsideTheShreddedArea() {
        TestRepositories.registerTemplates()
        val libraryInterface = TestRepositories.libraryInterface(TestRepositories.templateRepoPath)
        val archetype = mutableListOf<ArchLibArchetype>().also { list ->
            TestRepositories.useLibrary(TestRepositories.templateRepoPath, false).doAllArchetypes { it -> list.add(it) }
        }.first()
        assertNull(libraryInterface.legacySourceFile(File("/tmp/x/y/z"), archetype.id))
    }
}
