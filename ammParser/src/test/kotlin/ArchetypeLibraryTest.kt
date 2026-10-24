import archetypeLibrary.ArchetypeEnv
import org.junit.jupiter.api.Test
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchLibClass
import org.splashform.bmmCompiler.BmmCompiler
import org.splashform.bmmModel.modelAccess.BmmModelAccess
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Populates an [org.splashform.archetypeLibrary.ArchetypeLibrary] from the real
 * `openEHR-CKM-ADL2` archetype repository checkout and the real `openehr-bmm` RM/profile
 * repository (both siblings of `amm-tools`, under `~/openEHR`) — exercising the full chain
 * described in Task03: `ArchetypeRepositoryInterfaces.extend` ->
 * `ArchetypeLibraryInterface.createLibrary` -> `ArchetypeLibrary.populate` ->
 * `ArchetypeFileSource.populate`/`ArchetypeLibrary.initialiseItemTree`.
 */
class ArchetypeLibraryTest {

    @Test
    fun populatesLibraryFromCkmAdl2() {
        BmmModelAccess.reset()
        val bmmRepoPath = File(System.getProperty("user.home"), "openEHR/openehr-bmm")
        require(bmmRepoPath.isDirectory) { "openehr-bmm sibling checkout not found at $bmmRepoPath" }
        BmmCompiler.loadRepository(bmmRepoPath.absolutePath)
        assertTrue(BmmModelAccess.foundValidModels)

        // the amm_profile.json at the repo root should have been picked up by every loaded model
        val modelWithProfile = BmmModelAccess.bmmModels.values.firstOrNull { it -> it.ammProfile != null }
        assertEquals("LOCATABLE", modelWithProfile?.ammProfile?.archetypeParentClass)

        val repoPath = File(System.getProperty("user.home"), "openEHR/openEHR-CKM")
        require(repoPath.isDirectory) { "openEHR-CKM checkout not found at $repoPath" }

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

        // the semantic tree has one top-level node per BMM domain model loaded from openehr-bmm
        // (the clinical "healthcare" domain, kept separate from the "languages"/"test" domains
        // that this repo also happens to define), each of which then has one child per rm_package
        // actually used by this library's archetypes (keeping e.g. EHR and DEMOGRAPHIC CLUSTER
        // archetypes in separate hierarchies), each in turn rooted at LOCATABLE's immediate
        // descendants rather than every primitive/leaf type under `Any`
        val domainNames = library.semanticTree.children.map { it -> it.name }.toSet()
        assertEquals(setOf("healthcare", "languages", "test"), domainNames)

        val healthcareDomain = library.semanticTree.childWithName("healthcare")
        val rmPackageNames = healthcareDomain.children.map { it -> it.name }.toSet()
        assertEquals(setOf("EHR", "DEMOGRAPHIC", "EHR_EXTRACT"), rmPackageNames)
        healthcareDomain.children.forEach { packageNode ->
            assertEquals(setOf("LOCATABLE"), packageNode.children.map { it -> it.name }.toSet())
        }

        // every indexed archetype should have found a real parent (RM class or specialisation
        // parent) in the semantic tree, i.e. none were dropped as orphans during populate()
        var attachedArchetypeCount = 0
        library.doAllSemantic({ item -> if (item is ArchLibArchetype) attachedArchetypeCount++ })
        assertEquals(library.archetypeCount, attachedArchetypeCount)

        // and a concrete, known archetype's specialisation lineage should bottom out at its own
        // RM class node (rather than, say, being silently left unattached)
        val cluster = library.archetypeWithId("openEHR-EHR-CLUSTER.exam-inspection.v0.0.1-alpha")
        val rootAncestor = cluster.ancestors.lastOrNull() ?: cluster
        assertEquals("CLUSTER", (rootAncestor.parent as? ArchLibClass)?.name)
    }
}