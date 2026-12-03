import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.AfterAll
import org.splashform.adl14Converter.Adl14RepositoryConversionSummary
import org.splashform.adl14Converter.Adl14RepositoryConverter
import org.splashform.bmmCompiler.BmmEnv
import org.splashform.terminology.TerminologyEnv
import java.io.File
import kotlin.test.assertTrue

/**
 * The conversion of the defaults of OET rules (`default="..."`) to ADL 2 default values: of
 * primitive constraints (`; = value`) and of data value objects (`.default matches {...}`); and
 * the errors of defaults malformed, or not allowed by their constraints. On a repository made
 * here of one archetype of the Karolinska test repository, `translation_requirements`, whose
 * `ELEMENT[at0003]` is a `DV_BOOLEAN`, a `DV_TEXT` or a `DV_CODED_TEXT` of `local::at0005,
 * at0006`, and whose `ELEMENT[at0004]` is a `DV_TEXT`.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OetDefaultsTest {

    private lateinit var repo: File

    private lateinit var summary: Adl14RepositoryConversionSummary

    @BeforeAll
    fun convert() {
        val archetype = File(Adl14TestRepositories.karolinskaRepoPath, "adl14/CKM-mirror/local/archetypes/entry/admin_entry/$ARCHETYPE_ID.adl")
        assumeTrue(archetype.isFile, "no archetype $archetype")
        loadReferenceModels()
        repo = kotlin.io.path.createTempDirectory("oet-defaults-test").toFile()
        File(repo, "_repo.json").writeText("""{ "name": "oet-defaults-test", "id_coding": "adl14" }""")
        archetype.copyTo(File(repo, "adl14/archetypes/${archetype.name}"))
        TEMPLATES.forEach { (name, rules) -> File(repo, "adl14/templates/$name.oet").also { it -> it.parentFile.mkdirs() }.writeText(oet(name, rules)) }
        summary = Adl14RepositoryConverter(repo, TerminologyEnv.availableAccess).convert()
    }

    @AfterAll
    fun deleteRepository() {
        if (::repo.isInitialized) repo.deleteRecursively()
    }

    @Test
    fun localCodeAndText() {
        val adl = template("Defaults code")
        assertContains(adl, "; = at0006]", "}.default matches {", "value matches {\"No comment\"}")
        assertTrue(messages("Defaults code").none { it -> it.isError }, messages("Defaults code").toString())
    }

    @Test
    fun booleanAndExternalCode() {
        val adl = template("Defaults boolean")
        // the DV_BOOLEAN has no constraint, so its default is of the object
        assertContains(adl, "value matches {true}")
        // the DV_TEXT is replaced by a DV_CODED_TEXT, with the code as its default
        assertContains(adl, "DV_CODED_TEXT[", "value matches {\"Something\"}", "code_string matches {\"12345\"}")
    }

    @Test
    fun textOfATerm() {
        assertContains(template("Defaults text"), "; = at0005]")
    }

    @Test
    fun malformedAndNotValid() {
        val errors = messages("Defaults bad").filter { it -> it.isError }.map { it -> it.text } +
            messages("Defaults bad code").filter { it -> it.isError }.map { it -> it.text }
        listOf(
            "default \"local::at0099::Nope\": no value code at0099 in the archetype",
            "default \"SNOMEDCT::\" is not a well-formed coded term",
            // a node code
            "default \"local::at0004::Comment\": no value code at0004 in the archetype"
        ).forEach { expected ->
            assertTrue(errors.any { it -> expected in it }, "no error with \"$expected\" in:\n${errors.joinToString("\n")}")
        }
        // the template is converted still, without those defaults
        assertTrue(!template("Defaults bad").contains(".default matches"))
    }

    // ---- Implementation ----

    private fun template(name: String): String =
        File(repo, "adl2/templates/openEHR-EHR-ADMIN_ENTRY.${conceptId(name)}.v1.0.0.adls").readText()

    private fun messages(name: String) = summary.warnings["templates/$name.oet"] ?: emptyList()

    private fun conceptId(name: String): String = "t_" + name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

    private fun assertContains(adl: String, vararg expected: String) {
        expected.forEach { it -> assertTrue(it in adl, "no \"$it\" in:\n$adl") }
    }

    private fun oet(name: String, rules: List<Pair<String, String>>): String = """
        <?xml version="1.0"?>
        <template xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xmlns:xsd="http://www.w3.org/2001/XMLSchema" xmlns="openEHR/v1/Template">
          <id>${name.hashCode()}</id>
          <name>$name</name>
          <description>
            <lifecycle_state>Initial</lifecycle_state>
            <details>
              <purpose>Test of defaults.</purpose>
            </details>
          </description>
          <definition xsi:type="ADMIN_ENTRY" archetype_id="$ARCHETYPE_ID" concept_name="Translation requirement">
        %RULES%
          </definition>
        </template>
    """.trimIndent().replace("%RULES%", rules.joinToString("\n") { (path, default) -> """    <Rule path="$path" default="$default" />""" })

    private fun loadReferenceModels() {
        if (BmmEnv.bmmModels.isNotEmpty()) return
        val repository = requireNotNull(BmmEnv.registerRepository("openehr", File(System.getProperty("user.home"), "openEHR/openehr-bmm").absolutePath))
        repository.bmmCompiler.loadRepository()
    }

    private companion object {
        const val ARCHETYPE_ID: String = "openEHR-EHR-ADMIN_ENTRY.translation_requirements.v1"
        const val REQUIRED: String = "/data[at0001]/items[at0003]"
        const val COMMENT: String = "/data[at0001]/items[at0004]"

        val TEMPLATES: Map<String, List<Pair<String, String>>> = mapOf(
            "Defaults code" to listOf(REQUIRED to "local::at0006::Interpreter needed", COMMENT to "No comment"),
            "Defaults boolean" to listOf(REQUIRED to "true", COMMENT to "SNOMED-CT::12345::Something"),
            "Defaults text" to listOf(REQUIRED to "Interpreter not needed"),
            "Defaults bad" to listOf(REQUIRED to "local::at0099::Nope", COMMENT to "SNOMEDCT::"),
            "Defaults bad code" to listOf(REQUIRED to "local::at0004::Comment")
        )
    }
}
