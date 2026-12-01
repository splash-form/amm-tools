import org.splashform.amm2Materializer.ArchetypeSection
import org.splashform.amm2Materializer.ArchetypeTodo
import org.splashform.amm2Materializer.ShreddedTodoFinder
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * The TODOs and FIXMEs of the shredded form of an archetype ([ShreddedTodoFinder]): in its texts
 * that can be translated, through the DTOs of its files, and in the comments of its definition.
 */
class ShreddedTodosTest {

    private lateinit var dir: File

    @BeforeTest
    fun shredded() {
        dir = Files.createTempDirectory("shredded-todos").toFile()
        write("language.json", """{"original_language": "[ISO_639-1::en]", "translations": {"de": {"language": "[ISO_639-1::de]", "accreditation": "FIXME: who?"}}}""")
        write("description/description.json", """{"copyright": "TODO the year", "other_details": {"note": "x\nTODO: check"}}""")
        write("description/details/en.json", """{"language": "[ISO_639-1::en]", "purpose": "To record. TODO more", "keywords": ["a", "FIXME b"]}""")
        write("model/definition.cdl", """
            OBSERVATION[id1] matches {    -- TODO: the root
                data matches {
                    HISTORY[id2] matches {    -- not a todo
                        events matches {"-- TODO in a string"}
                        -- FIXME events
                    }
                }
            }
        """.trimIndent())
        write("terminology/term_definitions/en.json", """{"id1": {"text": "Obs", "description": "TODO describe", "comment": "FIXME: comment"}}""")
        write("annotations/documentation/en.json", """{"/data[id2]": {"design note": "TODO: annotate"}}""")
    }

    @AfterTest
    fun delete() {
        dir.deleteRecursively()
    }

    private fun write(path: String, text: String) {
        File(dir, path).also { it -> it.parentFile.mkdirs() }.writeText(text)
    }

    @Test
    fun todosOfTextsAndDefinition() {
        assertEquals(
            listOf(
                ArchetypeTodo("FIXME", "who?", ArchetypeSection.LANGUAGE, "language.translations[de].accreditation"),
                ArchetypeTodo("TODO", "the year", ArchetypeSection.DESCRIPTION, "description.copyright"),
                ArchetypeTodo("TODO", "check", ArchetypeSection.DESCRIPTION, "description.other_details[note]"),
                ArchetypeTodo("TODO", "more", ArchetypeSection.DESCRIPTION, "description.details[en].purpose"),
                ArchetypeTodo("FIXME", "b", ArchetypeSection.DESCRIPTION, "description.details[en].keywords[2]"),
                ArchetypeTodo("TODO", "the root", ArchetypeSection.DEFINITION, "definition", 1, "id1"),
                ArchetypeTodo("FIXME", "events", ArchetypeSection.DEFINITION, "definition", 5, "id2"),
                ArchetypeTodo("TODO", "describe", ArchetypeSection.TERMINOLOGY, "terminology.term_definitions[en][id1].description"),
                ArchetypeTodo("FIXME", "comment", ArchetypeSection.TERMINOLOGY, "terminology.term_definitions[en][id1].comment"),
                ArchetypeTodo("TODO", "annotate", ArchetypeSection.ANNOTATIONS, "annotations[en][/data[id2]][design note]")
            ),
            ShreddedTodoFinder.todos(dir)
        )
    }

    @Test
    fun stampsChangeWithTheFiles() {
        val before = ShreddedTodoFinder.stamps(dir)
        File(dir, "terminology/term_definitions/en.json").setLastModified(1000)
        assertNotEquals(before, ShreddedTodoFinder.stamps(dir))
    }
}
