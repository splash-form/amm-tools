import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.splashform.amm2Materializer.DescriptionDto
import org.splashform.amm2Materializer.DescriptionItemDto
import org.splashform.amm2Materializer.LanguageDto
import org.splashform.amm2Materializer.MATERIALIZER_JSON
import org.splashform.amm2Materializer.TermDto
import org.splashform.amm2Materializer.materializeAuthoredArchetype
import org.splashform.amm2Materializer.materializeTerminology
import org.splashform.amm2Materializer.toResourceDescription
import org.splashform.amm2Materializer.toResourceDescriptionItem
import org.splashform.adl2Shredder.ArchetypeShredder
import org.splashform.resource.ResourceAnnotations
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Shreds the same fixture [ArchetypeShredderTest] does, then decodes every non-model shredded
 * JSON fragment (metadata, language, description, terminology, annotations) through the
 * DTOs/naming strategy in [org.splashform.adl2Materializer] and assembles a real
 * [org.splashform.aom2.model.archetype.AuthoredArchetype] from them — i.e. everything short of
 * `model/definition.cdl`/`rules.el`, which stay raw text pending cADL2/EL parser integration.
 */
class SectionMaterializerTest {

    // the shredder skips archetypes whose reference model isn't loaded
    @BeforeEach
    fun loadReferenceModel() {
        TestReferenceModels.load()
    }

    @Test
    fun materializesNonModelSections(@TempDir tempDir: File) {
        val sourceFile = File(
            requireNotNull(javaClass.classLoader.getResource(FIXTURE_RESOURCE_PATH)) {
                "test fixture not found on classpath: $FIXTURE_RESOURCE_PATH"
            }.toURI()
        )
        ArchetypeShredder.shred(sourceFile, tempDir)
        val archetypeDir = File(tempDir, "openEHR-EHR-COMPOSITION.annotations_rm_path/v1")

        val languageDto = decode<LanguageDto>(File(archetypeDir, "language.json"))
        assertEquals("en", languageDto.originalLanguage)

        val descriptionDto = decode<DescriptionDto>(File(archetypeDir, "description/description.json"))
        val detailsEn = decode<DescriptionItemDto>(File(archetypeDir, "description/details/en.json")).toResourceDescriptionItem("en")
        assertEquals(listOf("ADL", "test"), detailsEn.keywords)
        val description = descriptionDto.toResourceDescription(languageDto.originalLanguage, mapOf("en" to detailsEn))
        assertEquals("published", description.lifecycleState)
        assertEquals(detailsEn, description.detailForLanguage("en"))

        val termDefinitionsEn = decode<Map<String, Map<String, String>>>(File(archetypeDir, "terminology/term_definitions/en.json")).mapValues { (_, items) -> TermDto.fromItems(items) }
        val termBindingsOpenehr = decode<Map<String, String>>(File(archetypeDir, "terminology/term_bindings/openehr.json"))
        val terminology = materializeTerminology(
            originalLanguage = languageDto.originalLanguage,
            conceptCode = "id1",
            termDefinitions = mapOf("en" to termDefinitionsEn),
            termBindings = mapOf("openehr" to termBindingsOpenehr),
            valueSets = emptyMap()
        )
        assertEquals("Prescription", terminology.termDefinition("en", "id1").text)
        assertEquals("http://openehr.org/id/433", terminology.termBinding("openehr", "at1"))

        val annotations = ResourceAnnotations().also { it ->
            it.addAnnotationTable(decode<Map<String, Map<String, String>>>(File(archetypeDir, "annotations/documentation/en.json")), "en")
        }

        val metadata = MATERIALIZER_JSON.parseToJsonElement(File(archetypeDir, "metadata.json").readText()).jsonObject

        // Assemble into a real AuthoredArchetype: everything except model/definition.cdl + rules.el.
        val archetype = materializeAuthoredArchetype(metadata, languageDto, description, terminology, annotations)

        assertEquals("openEHR-EHR-COMPOSITION.annotations_rm_path.v1.0.0", archetype.archetypeId.physicalId)
        assertEquals("2.0.5", archetype.adlVersion)
        assertEquals("1.0.2", archetype.rmRelease)
        assertEquals("en", archetype.originalLanguage)
        assertEquals("published", archetype.description.lifecycleState)
        assertEquals("Prescription", archetype.terminology.termDefinition("en", "id1").text)
        assertTrue(archetype.hasAnnotations())
        assertEquals(mapOf("test" to "XXXX", "local_name" to "consultation start time"), archetype.annotationsAtPath("en", "/context/start_time"))
    }

    private inline fun <reified T> decode(file: File): T = MATERIALIZER_JSON.decodeFromString(file.readText())

    companion object {
        private const val FIXTURE_RESOURCE_PATH =
            "adl2/pass/description/annotations/openEHR-EHR-COMPOSITION.annotations_rm_path.v1.0.0.adls"
    }
}
