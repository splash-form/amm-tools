import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.archetypeRepository.ArchetypeRepositoryInterface
import java.io.File

/**
 * Registers the real archetype repositories used by tests - the `openEHR-CKM` checkout (under
 * `~/openEHR`), the SPLASH regression test archetypes (`splash-archetypes`, under
 * `~/Splash/splashlang`), and the ADL 1.4-coded CKM archetypes (`CKM-adl2`, under `~/openEHR`) -
 * once each per test JVM. Each repository's shredded area is wiped
 * first, so that it is always regenerated from the current shredder: until archetype write-back
 * exists, the shredded form is purely derived from the legacy `adl2` sources.
 */
object TestRepositories {

    val ckmRepoPath: File = File(System.getProperty("user.home"), "openEHR/openEHR-CKM")

    val splashRepoPath: File = File(System.getProperty("user.home"), "Splash/splashlang/splash-archetypes")

    /** CKM archetypes in ADL 2 syntax with ADL 1.4 codes, converted when shredded (Task10). */
    val ckmAdl2RepoPath: File = File(System.getProperty("user.home"), "openEHR/CKM-adl2")

    fun registerCkmAdl2() {
        register(ckmAdl2RepoPath)
    }

    fun registerCkm() {
        register(ckmRepoPath)
    }

    fun registerSplash() {
        register(splashRepoPath)
    }

    /** Shredded area of the repository at [repoPath]. */
    fun shreddedDir(repoPath: File): File = ArchetypeRepositoryInterface.repositoryShreddedDir(repoPath.absolutePath)

    private fun register(repoPath: File) {
        TestReferenceModels.load()
        require(repoPath.isDirectory) { "archetype repository checkout not found at $repoPath" }
        // ArchetypeEnv is process-wide, so another test in this JVM may already have registered it
        val repositoryInterfaces = ArchetypeEnv.repositoryInterfaces
        if (!repositoryInterfaces.has(repoPath.absolutePath)) {
            shreddedDir(repoPath).deleteRecursively()
            repositoryInterfaces.extend(repoPath.absolutePath)
        }
    }
}
