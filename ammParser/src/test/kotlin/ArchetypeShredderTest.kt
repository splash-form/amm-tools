import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.splashform.adl2Shredder.ArchetypeShredder
import org.splashform.grammarUtils.LogLevel
import org.splashform.grammarUtils.Logger
import org.splashform.grammarUtils.LoggerSink
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Shreds one real archetype fixture (chosen for covering most of the shredded form in a single
 * file: header metadata, language, description with `details`/`other_details`, a cADL
 * `definition`, terminology with `term_definitions`/`term_bindings`, and `annotations` — only
 * `rules`, `rm_overlay`, `specialise` and `value_sets` aren't exercised here) and checks the
 * output files Task04 specifies.
 */
class ArchetypeShredderTest {

    // the shredder skips archetypes whose reference model isn't loaded
    @BeforeEach
    fun loadReferenceModel() {
        TestReferenceModels.load()
    }

    @Test
    fun whyAFileIsSkippedGoesToTheLoggerGiven(@TempDir tempDir: File) {
        val sourceFile = File(tempDir, "bad.adls").also { it -> it.writeText("not an archetype") }
        val lines = mutableListOf<String>()
        val logger = Logger(LoggerSink { level, message -> lines.add("$level ${message()}") })
        val global = mutableListOf<String>()
        val savedSink = Logger.sink
        try {
            Logger.sink = LoggerSink { level, message -> if (level == LogLevel.WARN || level == LogLevel.ERROR) global.add(message()) }
            ArchetypeShredder.shred(sourceFile, File(tempDir, "out"), logger = logger)
        } finally {
            Logger.sink = savedSink
        }
        assertTrue(lines.isNotEmpty() && lines.all { it -> it.startsWith("WARN skipping ${sourceFile.path}") }, lines.toString())
        assertTrue(global.isEmpty(), global.toString())
    }

    @Test
    fun shredsOneArchetype(@TempDir tempDir: File) {
        val sourceFile = File(
            requireNotNull(javaClass.classLoader.getResource(FIXTURE_RESOURCE_PATH)) {
                "test fixture not found on classpath: $FIXTURE_RESOURCE_PATH"
            }.toURI()
        )

        ArchetypeShredder.shred(sourceFile, tempDir)

        val archetypeDir = File(tempDir, "openEHR-EHR-COMPOSITION.annotations_rm_path/v1")
        assertTrue(archetypeDir.isDirectory, "expected $archetypeDir to have been created")

        val metadata = readJsonObject(File(archetypeDir, "metadata.json"))
        assertEquals("openEHR-EHR-COMPOSITION.annotations_rm_path.v1.0.0", metadata["id"]?.jsonPrimitive?.content)
        assertEquals("archetype", metadata["artefact_type"]?.jsonPrimitive?.content)
        assertEquals("2.0.5", metadata["adl_version"]?.jsonPrimitive?.content)
        assertEquals("1.0.2", metadata["rm_release"]?.jsonPrimitive?.content)

        assertTrue(File(archetypeDir, "model/definition.cdl").readText().contains("COMPOSITION[id1]"))

        val languages = readJsonObject(File(archetypeDir, "language.json"))
        assertEquals("en", languages["original_language"]?.jsonPrimitive?.content)

        val description = readJsonObject(File(archetypeDir, "description/description.json"))
        assertEquals("published", description["lifecycle_state"]?.jsonPrimitive?.content)
        assertFalse(description.containsKey("details"))

        val detailsEn = readJsonObject(File(archetypeDir, "description/details/en.json"))
        assertEquals(listOf("ADL", "test"), detailsEn["keywords"]?.jsonArray?.map { it -> it.jsonPrimitive.content })

        val termDefinitionsEn = readJsonObject(File(archetypeDir, "terminology/term_definitions/en.json"))
        assertEquals("Prescription", termDefinitionsEn["id1"]?.jsonObject?.get("text")?.jsonPrimitive?.content)

        val termBindingsOpenehr = readJsonObject(File(archetypeDir, "terminology/term_bindings/openehr.json"))
        assertEquals("http://openehr.org/id/433", termBindingsOpenehr["at1"]?.jsonPrimitive?.content)

        val annotationsEn = readJsonObject(File(archetypeDir, "annotations/documentation/en.json"))
        assertEquals(listOf("/context/start_time", "/context/location", "/context/health_care_facility/name"), annotationsEn.keys.toList())
        assertEquals("consultation start time", annotationsEn["/context/start_time"]?.jsonObject?.get("local_name")?.jsonPrimitive?.content)
        assertFalse(File(archetypeDir, "annotations.json").exists())
    }

    private fun readJsonObject(file: File) = Json.parseToJsonElement(file.readText()).jsonObject

    companion object {
        private const val FIXTURE_RESOURCE_PATH =
            "adl2/pass/description/annotations/openEHR-EHR-COMPOSITION.annotations_rm_path.v1.0.0.adls"
    }
}
