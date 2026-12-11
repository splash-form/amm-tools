import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.aom2.model.archetype.RmVisibility
import org.splashform.aom2.model.archetype.VisibilityType
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.ArchetypeLibraryCompiler
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.grammarUtils.LogLevel
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The rm_overlay test template of the reference library (`adl2/templates`): the history node of
 * the body temperature archetype hidden, and its protocol attribute aliased to 'method' (at0.1),
 * in the template, its flat form and its OPT.
 */
class RmOverlayTemplateTest {

    @BeforeEach
    fun loadLibrary() {
        TestRepositories.registerReference()
        TestRepositories.useLibrary(TestRepositories.referenceRepoPath, true)
    }

    @Test
    fun rmOverlayIsInTheTemplateAndItsOpt() {
        val library = ArchetypeEnv.libraries.currentLibrary
        val compiler = ArchetypeLibraryCompiler()
        compiler.setupBuild(ArchetypeCompilerBuildArgs(library, fromScratch = true))
        compiler.buildMatchingArtefacts(Regex.escape(TEMPLATE_ID))
        compiler.finaliseBuild()
        val template = assertIs<ArchLibTemplate>(library.archetypeWithId(TEMPLATE_ID))
        assertEquals(CompilationState.VALIDATED, template.compilationState, template.errors.statuses.toString())
        // the alias code is used (not WOUC)
        val warnings = template.errors.statuses.values.flatten().filter { it -> it.level == LogLevel.WARN }.map { it -> it.message }
        assertTrue(warnings.none { it -> "WOUC" in it }, warnings.toString())

        val expected = mapOf(
            "/data[id3]" to RmVisibility(VisibilityType.HIDE, null),
            "/protocol" to RmVisibility(null, "local::at0.1")
        )
        assertEquals(expected, assertNotNull(template.safeDifferentialArchetyped.rmOverlay).rmVisibility)
        assertEquals(expected, assertNotNull(template.opt.rmOverlay).rmVisibility)
        assertEquals("method", template.opt.terminology.termDefinitions["en"]?.get("at0.1")?.text)
        assertTrue(template.opt.hasPath("/data[id3]"))
    }

    private companion object {
        const val TEMPLATE_ID: String = "openEHR-EHR-OBSERVATION.t_body_temp_rm_overlay_test.v1.0.0"
    }
}
