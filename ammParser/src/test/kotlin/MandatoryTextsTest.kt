import org.splashform.adl2Common.ArchetypeEnv
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.ArchetypeLibraryCompiler
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.grammarUtils.LogLevel
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Empty descriptive texts (description `purpose` and `use`, term definition `description`) are
 * allowed in draft (v0) archetypes. In released (v1+) ones they are errors in the original
 * language (VDTE), and warnings in translations (WDTE). Checked by phase 1 validation, on real
 * CKM archetypes from the external `openEHR-CKM` repository.
 */
class MandatoryTextsTest {

    @BeforeEach
    fun loadLibrary() {
        TestRepositories.registerCkm()
        ArchetypeEnv.libraries.currentLibraryName = CKM_LIBRARY_KEY
        ArchetypeEnv.libraries.useCurrentLibrary(true)
    }

    @Test
    fun draftArchetypeMayHaveEmptyTexts() {
        // its 'en' description details have an empty purpose
        val ara = compile(DRAFT_ARCHETYPE_ID)
        assertEquals(CompilationState.VALIDATED, ara.compilationState, ara.errors.statuses.toString())
        assertTrue(messagesWithCode(ara, "VDTE", isWarning = false).isEmpty())
    }

    @Test
    fun releasedArchetypeMayNotHaveEmptyOriginalLanguageTexts() {
        // 3 terms in its original language ('en') have an empty description
        val ara = compile(RELEASED_ARCHETYPE_ID)
        assertEquals(CompilationState.VALIDATED, ara.compilationState)
        val errors = messagesWithCode(ara, "WDTE", isWarning = true)
        assertEquals(6, errors.size, errors.toString())
        assertTrue(errors.all { it -> it.startsWith("description of term ") }, errors.toString())
    }

    private fun compile(archetypeId: String): ArchLibArchetype {
        val compiler = ArchetypeLibraryCompiler()
        compiler.setupBuild(ArchetypeCompilerBuildArgs(ArchetypeEnv.libraries.currentLibrary, fromScratch = true))
        compiler.buildMatchingArtefacts(Regex.escape(archetypeId))
        compiler.finaliseBuild()
        return ArchetypeEnv.libraries.currentLibrary.archetypeWithId(archetypeId)
    }

    /** Messages of [ara]'s errors (or warnings, if [isWarning]) that have [code]. */
    private fun messagesWithCode(ara: ArchLibArchetype, code: String, isWarning: Boolean): List<String> =
        ara.errors.statuses.values.flatten()
            .filter { it -> (if (isWarning) it.level == LogLevel.WARN else true) && it.message.endsWith("[$code]") }
            .map { it -> it.message }

    companion object {
        private const val CKM_LIBRARY_KEY: String = "openEHR-CKM-mirror"

        private const val DRAFT_ARCHETYPE_ID: String = "openEHR-EHR-CLUSTER.country_visited.v0.0.1-alpha"
        private const val RELEASED_ARCHETYPE_ID: String = "openEHR-EHR-OBSERVATION.capillary_refill.v1.0.0"
        private const val TRANSLATION_GAPS_ARCHETYPE_ID: String = "openEHR-EHR-CLUSTER.anatomical_location.v1.2.2"
    }
}
