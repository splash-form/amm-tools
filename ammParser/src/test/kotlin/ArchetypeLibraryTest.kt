import archetypeLibrary.ArchetypeEnv
import org.junit.jupiter.api.Test
import org.splashform.archetypeLibrary.ArchetypeLibraries
import org.splashform.bmmCompiler.BmmCompiler
import org.splashform.bmmModel.modelAccess.BmmModelAccess
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Populates an [org.splashform.aom2.archLibrary.ArchetypeLibrary] from the real
 * `openEHR-CKM-ADL2` archetype repository checkout (a sibling of `amm-tools`, under `~/openEHR`),
 * against the real openEHR RM BMM schema set already used by `bmm-tools`' own `BmmBuilderTest`
 * (so [org.splashform.aom2.archLibrary.SharedArchetypeRmAccess]'s model gate passes
 * for real archetype ids) — exercising the full chain described in Task03:
 * `ArchetypeRepositoryInterfaces.extend` -> `ArchetypeLibraryInterface.createLibrary` ->
 * `ArchetypeLibrary.populate` -> `ArchetypeFileSource.populate`.
 */
class ArchetypeLibraryTest {

    @Test
    fun populatesLibraryFromCkmAdl2() {
        BmmModelAccess.reset()
        val bmmSchemaPath = File(
            System.getProperty("user.home"),
            "Splash/splashform/bmm-tools/bmmParser/src/test/resources/bmml/pass/openEHR"
        )
        require(bmmSchemaPath.isDirectory) { "bmm-tools sibling checkout not found at $bmmSchemaPath" }
        BmmCompiler.loadRepository(bmmSchemaPath.absolutePath)
        assertTrue(BmmModelAccess.foundValidModels)

        val repoPath = File(System.getProperty("user.home"), "openEHR/openEHR-CKM-ADL2")
        require(repoPath.isDirectory) { "openEHR-CKM-ADL2 checkout not found at $repoPath" }

        val repositoryInterfaces = ArchetypeEnv.repositoryInterfaces
        repositoryInterfaces.extend(repoPath.absolutePath)
        val repositoryInterface = repositoryInterfaces.item(repoPath.absolutePath)
        assertEquals("openEHR-CKM-mirror", repositoryInterface.key)
        assertTrue(repositoryInterface.hasLibraries)

        val libraryKey = repositoryInterface.libraryInterfaces.keys.first()
        assertEquals("openEHR-CKM", libraryKey)

        ArchetypeEnv.libraries.currentLibraryName = libraryKey
        ArchetypeEnv.libraries.useCurrentLibrary(false)
        val library = ArchetypeEnv.libraries.currentLibrary

        assertTrue(library.archetypeCount > 500)
        assertTrue(library.hasArchetypeWithId("openEHR-EHR-CLUSTER.exam-inspection.v0.0.1-alpha"))
    }
}