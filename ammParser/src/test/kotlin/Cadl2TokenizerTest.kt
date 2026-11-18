import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.splashform.adlLanguage.Cadl2Tokenizer
import org.splashform.adlLanguage.CadlToken
import org.splashform.adlLanguage.CadlTokenCategory

class Cadl2TokenizerTest {

    private fun categories(text: String, tokens: List<CadlToken>): List<Pair<String, CadlTokenCategory>> =
        tokens.map { it -> text.substring(it.start, it.end) to it.category }

    @Test
    fun theTokensOfCadlHaveTheirCategories() {
        val text = """
            OBSERVATION[id1] matches {    -- blood pressure
                data matches {
                    ELEMENT[id5] occurrences matches {0..1} matches {
                        value matches {
                            DV_CODED_TEXT[id6] matches { defining_code matches {[ac2]} }
                            DV_TEXT[id7] matches { value matches {/.+/} }
                            DV_DATE_TIME[id8] matches { value matches {yyyy-mm-ddTHH:MM:SS} }
                        }
                    }
                    allow_archetype CLUSTER[id9] matches { include archetype_id/value matches {/openEHR-EHR-CLUSTER\.device\.v1/} }
                    use_node ELEMENT[id10] /data[id2]/events[id3]
                }
            }
        """.trimIndent()
        val tokens = categories(text, Cadl2Tokenizer.tokens(text)).toMap()
        assertEquals(CadlTokenCategory.RM_TYPE, tokens["OBSERVATION"])
        assertEquals(CadlTokenCategory.NODE_ID, tokens["id1"])
        assertEquals(CadlTokenCategory.KEYWORD, tokens["matches"])
        assertEquals(CadlTokenCategory.COMMENT, tokens["-- blood pressure\n"])
        assertEquals(CadlTokenCategory.ATTRIBUTE, tokens["data"])
        assertEquals(CadlTokenCategory.KEYWORD, tokens["occurrences"])
        assertEquals(CadlTokenCategory.NUMBER, tokens["0"])
        assertEquals(CadlTokenCategory.OPERATOR, tokens[".."])
        assertEquals(CadlTokenCategory.TERM_CODE, tokens["ac2"])
        assertEquals(CadlTokenCategory.REGEX, tokens[".+"])
        val regexAt = text.indexOf("{/.+/}")
        val regexTokens = Cadl2Tokenizer.tokens(text).filter { it -> it.start >= regexAt && it.end <= regexAt + 6 }
        assertEquals(
            listOf(CadlTokenCategory.PUNCTUATION, CadlTokenCategory.REGEX, CadlTokenCategory.REGEX, CadlTokenCategory.REGEX, CadlTokenCategory.PUNCTUATION),
            regexTokens.map { it -> it.category }
        )
        assertEquals(CadlTokenCategory.NUMBER, tokens["yyyy-mm-ddTHH:MM:SS"])
        assertEquals(CadlTokenCategory.KEYWORD, tokens["allow_archetype"])
        assertEquals(CadlTokenCategory.KEYWORD, tokens["use_node"])
        assertEquals(CadlTokenCategory.PUNCTUATION, tokens["{"])
        assertTrue(tokens.values.none { it -> it == CadlTokenCategory.BAD_CHARACTER }, "bad characters: $tokens")
    }

    @Test
    fun textNotRecognisedIsBadCharacters() {
        val text = "ELEMENT[id1] matches { § }"
        val bad = Cadl2Tokenizer.tokens(text).filter { it -> it.category == CadlTokenCategory.BAD_CHARACTER }
        assertEquals(listOf("§"), bad.map { it -> text.substring(it.start, it.end) })
    }

    @Test
    fun onlyTheDefinitionSectionsOfAdlHaveCadlTokens() {
        val text = """
            archetype (adl_version=2.0.6; rm_release=1.1.0)
                openEHR-EHR-OBSERVATION.test.v1.0.0

            language
                original_language = <[ISO_639-1::en]>

            description
                lifecycle_state = <"published">

            definition
                OBSERVATION[id1] matches {
                    data matches {*}
                }

            terminology
                term_definitions = <
                    ["en"] = <
                        ["id1"] = <text = <"Test">; description = <"Test">>
                    >
                >
        """.trimIndent()
        val tokens = Cadl2Tokenizer.adlTokens(text)
        val keywords = tokens.filter { it -> it.category == CadlTokenCategory.KEYWORD }.map { it -> text.substring(it.start, it.end) }
        assertEquals(listOf("archetype", "language", "description", "definition", "matches", "matches", "terminology"), keywords)
        val definitionStart = text.indexOf("OBSERVATION[id1]")
        val terminologyStart = text.indexOf("terminology")
        assertTrue(tokens.filter { it -> it.category != CadlTokenCategory.KEYWORD }.all { it -> it.start >= definitionStart && it.end <= terminologyStart })
        assertEquals(CadlTokenCategory.RM_TYPE, tokens.first { it -> it.start == definitionStart }.category)
    }

    /** Every ADL source file of the test libraries (but the reference ones, some of which are wrong on purpose) has no bad characters. */
    @Test
    fun theDefinitionsOfTheLibrariesHaveNoBadCharacters() {
        val roots = listOf(TestRepositories.ckmRepoPath, TestRepositories.ckmAdl2RepoPath, TestRepositories.templateRepoPath)
        val files = roots.flatMap { it -> File(it, "adl2").walk().filter { file -> file.isFile && file.extension in ADL_EXTENSIONS }.toList() }
        assertTrue(files.size > 100, "too few files: ${files.size}")
        val bad = files.mapNotNull { file ->
            val text = file.readText()
            Cadl2Tokenizer.adlTokens(text).firstOrNull { it -> it.category == CadlTokenCategory.BAD_CHARACTER }?.let { it ->
                val line = text.substring(0, it.start).count { ch -> ch == '\n' } + 1
                "${file.path}:$line: '${text.substring(it.start, it.end)}'"
            }
        }
        println("${files.size} ADL files tokenised, ${bad.size} with bad characters")
        assertEquals(emptyList(), bad.take(20))
    }

    companion object {
        private val ADL_EXTENSIONS: Set<String> = setOf("adls", "adlt", "adl")
    }
}
