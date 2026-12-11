import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.aom2.model.archetype.OperationalTemplate
import org.splashform.aom2.model.archetype.OptFilter
import org.splashform.aom2.model.terminology.ArchetypeTerm
import org.splashform.aom2.persistence.AomFormat
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.ArchetypeLibraryCompiler
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeLibrary.ArchLibTemplate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The OPT filters (Task24): the languages and term binding terminologies an operational template
 * is reduced to ([OptFilter], [OperationalTemplate.filtered]), on the templates of the
 * `adl2_template` library of the external SPLASH regression repository, whose archetypes have
 * several languages (`en`, `pt-br`, `de`, ...; the OPTs of its templates are in `en` only) and, two of them, `openehr` bindings.
 */
class OptFilterTest {

    @BeforeEach
    fun loadLibrary() {
        TestRepositories.registerTemplates()
        TestRepositories.useLibrary(TestRepositories.templateRepoPath, true)
    }

    // ---------------- Matching ----------------

    @Test
    fun languagesAreMadeFromTheirSourcesIgnoringCase() {
        val available = listOf("en", "en-gb", "de")
        // a language with no region is itself only
        assertEquals(mapOf("en" to listOf("en")), OptFilter(setOf("EN"), emptySet()).sources(available).mapKeys { it -> it.key.lowercase() })
        // a regional variant is its language, then its own terms
        assertEquals(mapOf("en-GB" to listOf("en", "en-gb")), OptFilter(setOf("en-GB"), emptySet()).sources(available))
        // ... or its language alone, in an archetype with no variant
        assertEquals(mapOf("de-AT" to listOf("de")), OptFilter(setOf("de-AT"), emptySet()).sources(available))
        // languages made from none of those available are left out
        assertEquals(mapOf("en" to listOf("en")), OptFilter(setOf("en", "fr", "fr-CA"), emptySet()).sources(available))

        val terminologies = OptFilter(emptySet(), setOf("snomed"))
        assertTrue(terminologies.keepsTerminology("snomed"))
        assertFalse(terminologies.keepsTerminology("SNOMED-CT"))
    }

    // ---------------- Filtering ----------------

    @Test
    fun optIsReducedToTheLanguagesOfTheFilter() {
        val opt = multilingual(compileTemplate(PATIENT_ID).opt)
        assertEquals(setOf("de", "en", "en-GB", "pt-br"), opt.allLanguages)

        // a language with no region is itself only
        val en = opt.filtered(OptFilter(setOf("en"), opt.bindingTerminologies))
        assertEquals(setOf("en"), en.allLanguages)
        assertEquals("en", en.defaultLanguage)

        // languages as spelled in the filter; the language its terms default to becomes one of them
        val enGb = opt.filtered(OptFilter(setOf("en-GB", "pt-BR"), emptySet()))
        assertEquals(setOf("en-GB", "pt-BR"), enGb.allLanguages)
        assertEquals("en-GB", enGb.terminology.originalLanguage)
        assertEquals("en-GB", enGb.defaultLanguage)

        // the OPT filtered is a copy: the OPT itself is unchanged
        assertEquals(setOf("de", "en", "en-GB", "pt-br"), opt.allLanguages)
    }

    @Test
    fun regionalVariantIsItsLanguageWithItsOwnTerms() {
        val opt = multilingual(compileTemplate(PATIENT_ID).opt)
        val enGb = opt.filtered(OptFilter(setOf("en-GB"), emptySet()))
        (listOf(opt.terminology to enGb.terminology) +
            opt.componentTerminologies.map { (archId, it) -> it to enGb.componentTerminology(archId) }).forEach { (source, filtered) ->
            assertEquals(setOf("en-GB"), filtered.languagesAvailable)
            val en = source.termDefinitionsForLanguage("en")
            val terms = filtered.termDefinitionsForLanguage("en-GB")
            assertEquals(en.keys, terms.keys)
            terms.forEach { (code, term) ->
                val expected = if (code == source.conceptCode) GB_TEXT else en.getValue(code).text
                assertEquals(expected, term.text, code)
            }
        }

        // in an OPT with no variant, the variant is its language's terms
        val plain = compileTemplate(PATIENT_ID).opt
        val enUs = plain.filtered(OptFilter(setOf("en-US"), emptySet()))
        assertEquals(setOf("en-US"), enUs.allLanguages)
        assertEquals(plain.terminology.termDefinitionsForLanguage("en").mapValues { it -> it.value.text },
            enUs.terminology.termDefinitionsForLanguage("en-US").mapValues { it -> it.value.text })
    }

    @Test
    fun optWithNoneOfTheFilterLanguagesKeepsItsDefaultLanguage() {
        val opt = multilingual(compileTemplate(PATIENT_ID).opt)
        val filtered = opt.filtered(OptFilter(setOf("fr"), emptySet()))
        assertEquals(setOf("en"), filtered.allLanguages)
        filtered.componentTerminologies.forEach { (archId, terminology) ->
            assertEquals(setOf("en"), terminology.languagesAvailable, archId)
        }
    }

    @Test
    fun optIsReducedToTheTerminologiesOfTheFilter() {
        val opts = TEMPLATE_IDS.map { it -> compileTemplate(it).opt }
        val withBindings = opts.filter { it -> it.bindingTerminologies.isNotEmpty() }
        assertTrue(withBindings.isNotEmpty(), "no OPT with bindings")
        withBindings.forEach { opt ->
            val bindings = opt.bindingTerminologies
            assertTrue(opt.filtered(OptFilter(opt.allLanguages, emptySet())).bindingTerminologies.isEmpty(), opt.archetypeId.physicalId)
            val kept = opt.filtered(OptFilter(opt.allLanguages, bindings))
            assertEquals(bindings, kept.bindingTerminologies)
            assertEquals(opt.terminology.termBindings, kept.terminology.termBindings)
            // the OPT itself is unchanged
            assertEquals(bindings, opt.bindingTerminologies)
        }
    }

    @Test
    fun theSerialisedOptsAreFiltered() {
        val template = TEMPLATE_IDS.map { it -> compileTemplate(it) }.first { it -> it.opt.bindingTerminologies.isNotEmpty() }
        val noBindings = OptFilter(setOf("en"), emptySet())
        listOf(false, true).forEach { includeRm ->
            assertTrue(template.serialiseOptAdl2(includeRm = includeRm).contains("term_bindings = <"))
            assertFalse(template.serialiseOptAdl2(includeRm = includeRm, filter = noBindings).contains("term_bindings = <"))
            assertTrue(template.serialiseOptDto(AomFormat.JSON, includeRm).toString(Charsets.UTF_8).contains("\"openehr\""))
            assertFalse(template.serialiseOptDto(AomFormat.JSON, includeRm, noBindings).toString(Charsets.UTF_8).contains("\"openehr\""))
        }
        // a language asked for that the filtered OPT has not got: its default language
        assertTrue(template.serialiseOptAdl2("de", filter = noBindings).isNotEmpty())
    }

    // ---------------- The library's items ----------------

    @Test
    fun libraryLanguagesAndTerminologiesAreReadFromTheShreddedForms() {
        val items = ArchetypeEnv.libraries.currentLibrary.optFilterItems()
        assertTrue(items.languages.containsAll(setOf("en", "pt-br", "de")), items.languages.toString())
        assertEquals(setOf("openehr"), items.terminologies)
    }

    // ---------------- Implementation ----------------

    /**
     * A copy of [opt] with `de` and `pt-br` added to all its terminologies (the test OPTs are in
     * `en` only), and `en-GB`, with only the term of the concept, of text [GB_TEXT].
     */
    private fun multilingual(opt: OperationalTemplate): OperationalTemplate = opt.deepCopy().also { copy ->
        (listOf(copy.terminology) + copy.componentTerminologies.values).forEach { it ->
            listOf("de", "pt-br").forEach { lang -> it.addLanguage(lang) }
            it.termDefinitions["en-GB"] = mutableMapOf(it.conceptCode to ArchetypeTerm.makeAll(it.conceptCode, GB_TEXT, GB_TEXT))
        }
    }

    private fun compileTemplate(templateId: String): ArchLibTemplate {
        val compiler = ArchetypeLibraryCompiler()
        compiler.setupBuild(ArchetypeCompilerBuildArgs(ArchetypeEnv.libraries.currentLibrary, fromScratch = true))
        compiler.buildMatchingArtefacts(Regex.escape(templateId))
        compiler.finaliseBuild()
        val template = assertIs<ArchLibTemplate>(ArchetypeEnv.libraries.currentLibrary.archetypeWithId(templateId))
        assertEquals(CompilationState.VALIDATED, template.compilationState, template.errors.statuses.toString())
        return template
    }

    companion object {
        private const val GB_TEXT = "Patient (GB)"

        private const val PATIENT_ID = "openEHR-DEMOGRAPHIC-PERSON.t_patient_ds_sf.v1.0.0"

        private val TEMPLATE_IDS = listOf(
            PATIENT_ID,
            "openEHR-EHR-COMPOSITION.t_clinical_info_ds_sf.v1.0.0",
            "openEHR-EHR_EXTRACT-EXTRACT.t_basic_discharge_summary_sf.v1.0.0"
        )
    }
}
