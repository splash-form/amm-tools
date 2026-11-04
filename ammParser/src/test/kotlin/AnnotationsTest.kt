import org.splashform.adl2Common.ArchetypeEnv
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeLibrary.ArchLibArchetype
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

/**
 * Annotations: materialisation from `annotations/documentation/<lang>.json`, path validation
 * (VRANP1/VRANP2), and merging into flat archetypes, on the annotation test archetypes of the
 * external SPLASH regression repository.
 */
class AnnotationsTest {

    @BeforeEach
    fun loadLibrary() {
        TestRepositories.registerSplash()
        val repositoryInterface = ArchetypeEnv.repositoryInterfaces.item(TestRepositories.splashRepoPath.absolutePath)
        ArchetypeEnv.librariesGlobalIndex.currentLibraryName = repositoryInterface.libraryInterfaces.keys.first()
        ArchetypeEnv.librariesGlobalIndex.useCurrentLibrary(true)
    }

    @Test
    fun rmPathAnnotationsValidate() {
        val ara = compile(RM_PATH_ID)
        assertEquals(CompilationState.VALIDATED, ara.compilationState, ara.errors.statuses.toString())
        val annotations = (ara.safeDifferentialArchetype as AuthoredArchetype).annotations
        assertEquals(listOf("/context/start_time", "/context/location", "/context/health_care_facility/name"), annotations?.paths?.toList())
    }

    @Test
    fun flatChildAnnotationsMergeOverParent() {
        val ara = compile(ONLY_CHILD_ID)
        assertEquals(CompilationState.VALIDATED, ara.compilationState, ara.errors.statuses.toString())
        val flat = ara.safeFlatArchetype
        val flatParent = ara.ancestors.first().safeFlatArchetype

        // inherited unchanged
        assertEquals(mapOf("ui" to "passthrough"), flat.annotationsAtPath("en", "/data[id2]"))

        // child values replace parent values with the same key, other parent values are kept
        assertEquals(
            mapOf(
                "design note" to "this is a SPECIALISED design note on Statement",
                "requirements note" to "this is a requirements note on Statement",
                "medline ref" to "this is a medline ref on Statement",
                "NEW TAG" to "this is a SPECIALISED design note on Statement"
            ),
            flat.annotationsAtPath("en", STATEMENT_PATH)
        )

        // the flat parent is unchanged
        assertEquals("this is a design note on Statement", flatParent.annotationsAtPath("en", STATEMENT_PATH)?.get("design note"))
        assertNotSame(flatParent.annotations, flat.annotations)
    }

    @Test
    fun childAnnotationsOnNewNodesAreAddedToFlat() {
        val ara = compile(FIRST_CHILD_ID)
        assertEquals(CompilationState.VALIDATED, ara.compilationState, ara.errors.statuses.toString())
        val flat = ara.safeFlatArchetype
        assertTrue(flat.hasAnnotationsAtPath("en", "/data[id2]/items[id0.8]"))
        assertTrue(flat.hasAnnotationsAtPath("en", "/data[id2]/items[id0.10]"))
        assertTrue(flat.hasAnnotationsAtPath("en", STATEMENT_PATH))
    }

    @Test
    fun invalidAnnotationPathsAreReported() {
        listOf(WRONG_PATH_ID, WRONG_RM_PATH_ID).forEach { id ->
            val ara = compile(id)
            assertEquals(CompilationState.VALIDATE_FAILED, ara.compilationState, id)
            assertTrue(errorMessages(ara).any { it -> it.contains("[VRANP1]") }, "$id: ${errorMessages(ara)}")
        }
    }

    private fun errorMessages(ara: ArchLibArchetype): List<String> = ara.errors.statuses.values.flatten().map { it -> it.message }

    private fun compile(archetypeId: String): ArchLibArchetype {
        val compiler = ArchetypeEnv.archetypeLibraryCompiler
        compiler.setupBuild(ArchetypeCompilerBuildArgs(fromScratch = true))
        compiler.buildMatchingArtefacts(Regex.escape(archetypeId))
        compiler.finaliseBuild()
        return ArchetypeEnv.librariesGlobalIndex.currentLibrary.archetypeWithId(archetypeId)
    }

    companion object {
        private const val RM_PATH_ID: String = "openEHR-EHR-COMPOSITION.annotations_rm_path.v1.0.0"
        private const val ONLY_CHILD_ID: String = "openEHR-EHR-EVALUATION.annotations_only_child.v1.0.0"
        private const val FIRST_CHILD_ID: String = "openEHR-EHR-EVALUATION.annotations_1st_child.v1.0.0"
        private const val WRONG_PATH_ID: String = "openEHR-EHR-EVALUATION.VRANP_annotations_wrong_path.v1.0.0"
        private const val WRONG_RM_PATH_ID: String = "openEHR-EHR-COMPOSITION.VRANP_annotations_wrong_rm_path.v1.0.0"

        private const val STATEMENT_PATH: String = "/data[id2]/items[id3]"
    }
}
