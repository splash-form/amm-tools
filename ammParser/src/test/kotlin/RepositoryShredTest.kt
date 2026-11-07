import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.archetypeRepository.ArchetypeRepositoryInterface
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Tests the incremental shredding of a repository by [ArchetypeRepositoryInterface.shred], on a
 * temporary repository containing two versions of a CKM archetype with the same major version.
 */
class RepositoryShredTest {

    // the shredder skips archetypes whose reference model isn't loaded
    @BeforeEach
    fun loadReferenceModel() {
        TestReferenceModels.load()
    }

    @Test
    fun shredsNewestVersionOfEachMajorVersion(@TempDir repoDir: File) {
        val repo = makeRepository(repoDir)
        repo.shred()

        // v1.0.1 has a German translation that v1.0.0 doesn't
        val targetDir = shreddedDir(repoDir)
        assertEquals(NEWER_ID, File(targetDir, "id").readText().trim())
        assertTrue(File(targetDir, "description/details/de.json").isFile)
    }

    @Test
    fun shredsOnlyChangedSources(@TempDir repoDir: File) {
        val repo = makeRepository(repoDir)
        repo.shred()
        val targetDir = shreddedDir(repoDir)
        val idFile = File(targetDir, "id")

        // unchanged source: not re-shredded
        idFile.setLastModified(PAST_TIME)
        repo.shred()
        assertEquals(PAST_TIME, idFile.lastModified())

        // changed source: re-shredded
        File(repoDir, "adl2/$NEWER_ID.adls").setLastModified(System.currentTimeMillis() + 10_000)
        repo.shred()
        assertTrue(idFile.lastModified() > PAST_TIME)
    }

    @Test
    fun readsIdAfterLeadingComments(@TempDir repoDir: File) {
        val repo = makeRepository(repoDir)
        val sourceFile = File(repoDir, "adl2/$NEWER_ID.adls")
        sourceFile.writeText("--\n-- leading comment\n--\n\n" + sourceFile.readText())
        repo.shred()
        val idFile = File(shreddedDir(repoDir), "id")
        assertEquals(NEWER_ID, idFile.readText().trim())

        // the id is found, so an unchanged source is not re-shredded
        idFile.setLastModified(PAST_TIME)
        repo.shred()
        assertEquals(PAST_TIME, idFile.lastModified())
    }

    @Test
    fun replacesOlderShreddedVersion(@TempDir repoDir: File) {
        val repo = makeRepository(repoDir)
        repo.shred()
        val targetDir = shreddedDir(repoDir)

        // simulate a shredded area holding the older version, e.g. from an earlier shred, with a
        // file only the newer version has
        File(targetDir, "id").writeText(OLDER_ID)
        val leftover = File(targetDir, "leftover.json").also { it -> it.writeText("{}") }
        targetDir.setLastModified(System.currentTimeMillis() + 10_000)

        repo.shred()
        assertEquals(NEWER_ID, File(targetDir, "id").readText().trim())
        assertTrue(!leftover.exists(), "files of another version should be removed")
    }

    @Test
    fun comparesVersions() {
        val ids = listOf("v1.0.3", "v1.0.4-alpha", "v1.0.4-rc.2", "v1.0.4", "v1.1.0", "v2.0.0")
            .map { it -> ArchetypeHrid.makeFromString("openEHR-EHR-CLUSTER.test.$it") }
        ids.zipWithNext().forEach { (older, newer) ->
            assertTrue(older.compareVersionTo(newer) < 0, "$older < $newer")
            assertTrue(newer.compareVersionTo(older) > 0, "$newer > $older")
        }
        assertEquals(0, ids[0].compareVersionTo(ArchetypeHrid.makeFromString("openEHR-EHR-CLUSTER.test.v1.0.3")))
    }

    // ---------------- Implementation ----------------

    /** A repository in [repoDir] with both versions of the CKM `education_record` archetype. */
    private fun makeRepository(repoDir: File): ArchetypeRepositoryInterface {
        File(repoDir, "_repo.json").writeText("""{ "name": "test", "description": "test", "maintainer": "test" }""")
        val srcDir = File(repoDir, "adl2").also { it -> it.mkdirs() }
        listOf(OLDER_ID, NEWER_ID).forEach { it ->
            File(CKM_SOURCE_DIR, "$it.adls").copyTo(File(srcDir, "$it.adls"))
        }
        return ArchetypeRepositoryInterface(repoDir.path)
    }

    private fun shreddedDir(repoDir: File): File =
        File(repoDir, "adl2-shredded/openEHR-EHR-CLUSTER.education_record/v1")

    private companion object {
        val CKM_SOURCE_DIR: File = File(TestRepositories.ckmRepoPath, "adl2/local/archetypes/cluster")
        const val OLDER_ID: String = "openEHR-EHR-CLUSTER.education_record.v1.0.0"
        const val NEWER_ID: String = "openEHR-EHR-CLUSTER.education_record.v1.0.1"
        const val PAST_TIME: Long = 1_000_000_000_000L
    }
}
