import archetypeLibrary.ArchetypeEnv
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeLibrary.ArchLibArchetype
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
        assertEquals(CompilationState.VALIDATE_FAILED, ara.compilationState)
        val errors = messagesWithCode(ara, "VDTE", isWarning = false)
        assertEquals(3, errors.size, errors.toString())
        assertTrue(errors.all { it -> it.startsWith("description of term ") }, errors.toString())
    }

    @Test
    fun releasedArchetypeGetsWarningsForEmptyTranslationTexts() {
        // 'use' is empty in its 'ar-sy' and 'sl' translations, but not in its original language; it
        // also has no keywords, which are optional
        val ara = compile(TRANSLATION_GAPS_ARCHETYPE_ID)
        assertEquals(CompilationState.VALIDATED, ara.compilationState, ara.errors.statuses.toString())
        val warnings = messagesWithCode(ara, "WDTE", isWarning = true)
        assertTrue(warnings.any { it -> it.startsWith("use is empty in translation ar-sy") }, warnings.toString())
        assertTrue(warnings.any { it -> it.startsWith("use is empty in translation sl") }, warnings.toString())
    }

    private fun compile(archetypeId: String): ArchLibArchetype {
        val compiler = ArchetypeEnv.archetypeLibraryCompiler
        compiler.setupBuild(ArchetypeCompilerBuildArgs(fromScratch = true))
        compiler.buildMatchingArtefacts(Regex.escape(archetypeId))
        compiler.finaliseBuild()
        return ArchetypeEnv.libraries.currentLibrary.archetypeWithId(archetypeId)
    }

    /** Messages of [ara]'s errors (or warnings, if [isWarning]) that have [code]. */
    private fun messagesWithCode(ara: ArchLibArchetype, code: String, isWarning: Boolean): List<String> =
        ara.errors.statuses.values.flatten()
            .filter { it -> it.isWarning == isWarning && it.message.endsWith("[$code]") }
            .map { it -> it.message }

    companion object {
        private const val CKM_LIBRARY_KEY: String = "openEHR-CKM"

        private const val DRAFT_ARCHETYPE_ID: String = "openEHR-EHR-CLUSTER.country_visited.v0.0.1-alpha"
        private const val RELEASED_ARCHETYPE_ID: String = "openEHR-EHR-OBSERVATION.capillary_refill.v1.0.0"
        private const val TRANSLATION_GAPS_ARCHETYPE_ID: String = "openEHR-EHR-CLUSTER.anatomical_location.v1.2.2"
    }
}
