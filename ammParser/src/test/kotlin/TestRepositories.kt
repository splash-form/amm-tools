import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.archetypeLibrary.ArchetypeLibrary
import org.splashform.archetypeLibrary.ArchetypeLibraryInterface
import java.io.File

/**
 * Registers the real archetype libraries (repositories) used by tests - the `openEHR-CKM`
 * checkout and the ADL 1.4-coded CKM archetypes (`CKM-adl2`), under `~/openEHR`, and the SPLASH
 * reference (regression test) archetypes (`archetypes-reference`) and demonstration templates
 * (`archetypes-adl2-tpl-demo`), under `~/Splash/splashlang` - once each per test JVM. Each
 * library's shredded area is wiped first, so that it is always regenerated from the current
 * shredder: until archetype write-back exists, the shredded form is purely derived from the
 * legacy `adl2` sources.
 */
object TestRepositories {

    val ckmRepoPath: File = File(System.getProperty("user.home"), "openEHR/openEHR-CKM")

    /** CKM archetypes in ADL 2 syntax with ADL 1.4 codes, converted when shredded (Task10). */
    val ckmAdl2RepoPath: File = File(System.getProperty("user.home"), "openEHR/CKM-adl2")

    /** SPLASH ADL 2 reference archetypes: the regression tests. */
    val referenceRepoPath: File = File(System.getProperty("user.home"), "Splash/splashlang/archetypes-reference")

    /** SPLASH ADL 2 demonstration templates, and the archetypes they use. */
    val templateRepoPath: File = File(System.getProperty("user.home"), "Splash/splashlang/archetypes-adl2-tpl-demo")

    /** The SPLASH libraries. */
    val splashRepoPaths: List<File> = listOf(referenceRepoPath, templateRepoPath)

    fun registerCkmAdl2() {
        register(ckmAdl2RepoPath)
    }

    fun registerCkm() {
        register(ckmRepoPath)
    }

    fun registerReference() {
        register(referenceRepoPath)
    }

    fun registerTemplates() {
        register(templateRepoPath)
    }

    fun registerSplash() {
        splashRepoPaths.forEach { it -> register(it) }
    }

    /** The interface of the (registered) library at [repoPath]. */
    fun libraryInterface(repoPath: File): ArchetypeLibraryInterface = ArchetypeEnv.libraries.itemAtPath(repoPath.absolutePath)

    /** The key of the (registered) CKM library: from the issuer and name in its `_repo.json`. */
    val ckmLibraryKey: String
        get() = libraryInterface(ckmRepoPath).key

    /** Make the (registered) library at [repoPath] the current library, rebuilt if [refresh], and return it. */
    fun useLibrary(repoPath: File, refresh: Boolean): ArchetypeLibrary {
        ArchetypeEnv.libraries.useLibrary(libraryInterface(repoPath).key, refresh)
        return ArchetypeEnv.libraries.currentLibrary
    }

    /** Shredded area of the library at [repoPath]. */
    fun shreddedDir(repoPath: File): File = ArchetypeLibraryInterface.libraryShreddedDir(repoPath.absolutePath)

    private fun register(repoPath: File) {
        TestReferenceModels.load()
        require(repoPath.isDirectory) { "archetype repository checkout not found at $repoPath" }
        // ArchetypeEnv is process-wide, so another test in this JVM may already have registered it
        val libraries = ArchetypeEnv.libraries
        if (!libraries.hasPath(repoPath.absolutePath)) {
            shreddedDir(repoPath).deleteRecursively()
            libraries.extend(repoPath.absolutePath)
        }
    }
}
