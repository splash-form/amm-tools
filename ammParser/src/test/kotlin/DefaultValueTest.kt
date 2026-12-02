import org.antlr.v4.kotlinruntime.CharStreams
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.amm2Materializer.Adl2Cadl2Listener
import org.splashform.amm2Materializer.Cadl2BuilderVisitor
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.elParser.cadlReader.Cadl2Reader
import org.splashform.grammarUtils.LogLevel
import org.splashform.grammarUtils.logger.CompileStatusReporter
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Default values of object nodes (`_default = (json) {...}`): their JSON built and checked
 * ([org.splashform.amm2Materializer.CadlJsonBuilder]), and checked against the openEHR RM
 * ([org.splashform.amm2Materializer.DefaultValueValidator]), by the cADL builder.
 */
class DefaultValueTest {

    @BeforeEach
    fun loadReferenceModel() {
        TestReferenceModels.load()
    }

    // ---- Valid ----

    @Test
    fun defaultOfTheObjectItself() {
        val (root, errors) = build("""DV_TEXT[id5] matches { _default = (json) {"value": "Snus"} }""", "DV_TEXT")
        assertEquals(emptyList(), errors)
        val default = assertNotNull(root.defaultValue)
        assertEquals("", default.path)
        assertEquals("Snus", default.value["value"].toString().trim('"'))
    }

    @Test
    fun defaultsPinnedAtPaths() {
        val (root, errors) = build("""
            ELEMENT[id3] matches {
                value matches { DV_CODED_TEXT[id4] }
                /value/_default = (json) {"_type": "DV_CODED_TEXT", "value": "Rökare",
                    "defining_code": {"terminology_id": {"value": "local"}, "code_string": "at1"}}
                /null_flavour/_default = (json) {"value": "unknown",
                    "defining_code": {"terminology_id": {"value": "openehr"}, "code_string": "253"}}
            }
        """, "ELEMENT")
        assertEquals(emptyList(), errors)
        assertEquals(listOf("/value", "/null_flavour"), root.defaultValues.keys.toList())
        assertEquals(1, root.attributes.size)
    }

    @Test
    fun emptyObjectWithATypeForcesAnInstance() {
        assertEquals(emptyList(), build("""ELEMENT[id3] matches { /value/_default = (json) {"_type": "DV_CODED_TEXT"} }""", "ELEMENT").second)
    }

    @Test
    fun numbersBooleansArraysAndGenerics() {
        val (_, errors) = build("""
            CLUSTER[id2] matches {
                items matches {
                    ELEMENT[id3] matches { value matches { DV_QUANTITY[id13] matches { _default = (json) {"magnitude": -1.5, "units": "kg", "precision": 1} } } }
                    ELEMENT[id4] matches { value matches { DV_BOOLEAN[id14] matches { _default = (json) {"value": true} } } }
                    ELEMENT[id5] matches { value matches { DV_DURATION[id15] matches { _default = (json) {"value": "P14D"} } } }
                    ELEMENT[id6] matches { value matches { DV_INTERVAL<DV_DURATION>[id16] matches { _default = (json) {
                        "lower": {"value": "P1D"}, "upper": {"value": "P2D"},
                        "lower_unbounded": false, "upper_unbounded": false, "lower_included": true, "upper_included": true} } } }
                }
            }
        """, "CLUSTER")
        assertEquals(emptyList(), errors)
    }

    @Test
    fun pinnedDefaultsAreCheckedOnceFlat() {
        // a pinned default is only built here: its path, and its type, depend on the archetype (phase 3)
        assertEquals(emptyList(), build("""ELEMENT[id3] matches { /no_such/_default = (json) {"value": 3} }""", "ELEMENT").second)
    }

    // ---- JSON ----

    @Test
    fun jsonErrors() {
        val errors = build("""
            DV_TEXT[id5] matches { _default = (json) {"value": "a", "value": "b", "formatting": "plain", "language": null} }
        """, "DV_TEXT").second + build("""DV_BOOLEAN[id5] matches { _default = (json) {"value": True} }""", "DV_BOOLEAN").second +
            build("""DV_TEXT[id5] matches { _default = (odin) {"value": "a"} }""", "DV_TEXT").second +
            build("""DV_COUNT[id5] matches { _default = (json) {"magnitude": 007} }""", "DV_COUNT").second
        assertContains(errors, "key \"value\" repeated", "True is not valid JSON", "unknown format 'odin'", "007 is not valid JSON")
    }

    // ---- Reference model ----

    @Test
    fun referenceModelErrors() {
        val errors = build("""
            CLUSTER[id2] matches {
                items matches {
                    ELEMENT[id3] matches { value matches { DV_TEXT[id13] matches { _default = (json) {"value": 3} } } }
                    ELEMENT[id4] matches { value matches { DV_TEXT[id14] matches { _default = (json) {"valeur": "x", "value": "x"} } } }
                    ELEMENT[id6] matches { value matches { DV_TEXT[id16] matches { _default = (json) {"_type": "PARTY_IDENTIFIED", "name": "x"} } } }
                    ELEMENT[id7] matches { value matches { DV_TEXT[id17] matches { _default = (json) {"_type": "NO_SUCH_TYPE"} } } }
                    ELEMENT[id8] matches { value matches { DATA_VALUE[id18] matches { _default = (json) {"value": "x"} } } }
                    ELEMENT[id9] matches { value matches { DV_DURATION[id19] matches { _default = (json) {"value": "14 days"} } } }
                    ELEMENT[id10] matches { value matches { DV_CODED_TEXT[id20] matches { _default = (json) {"value": "x"} } } }
                    ELEMENT[id11] matches { value matches { DV_TEXT[id21] matches { _default = (json) {"value": null} } } }
                    ELEMENT[id12] matches { value matches { DV_TEXT[id22] matches { _default = (json) {"value": "x", "mappings": {}} } } }
                }
            }
        """, "CLUSTER").second
        assertContains(
            errors,
            "id13 at /value: a string expected",
            "id14 at /: 'valeur' is not a property of type DV_TEXT",
            "id16 at /: type 'PARTY_IDENTIFIED' does not conform",
            "id17 at /: type 'NO_SUCH_TYPE' unknown",
            "id18 at /: type DATA_VALUE is abstract",
            "id19 at /value: an ISO 8601 duration expected",
            "id20 at /: mandatory property 'defining_code' of type DV_CODED_TEXT missing",
            "id21 at /value: null for mandatory property",
            "id22 at /mappings: an array expected"
        )
        assertEquals(9, errors.size, errors.joinToString("\n"))
    }

    @Test
    fun twoDefaultsAtTheSamePath() {
        val errors = build("""ELEMENT[id3] matches { /value/_default = (json) {"_type": "DV_TEXT", "value": "a"} /value/_default = (json) {"_type": "DV_TEXT", "value": "b"} }""", "ELEMENT").second
        assertContains(errors, "two default values at path '/value'")
    }

    // ---- Implementation ----

    private fun assertContains(errors: List<String>, vararg expected: String) {
        expected.forEach { it -> assertTrue(errors.any { error -> it in error }, "no error with \"$it\" in:\n${errors.joinToString("\n")}") }
    }

    /** The object built from [cadl] (with an RM type of the model of [rmClass]), and the errors reported. */
    private fun build(cadl: String, rmClass: String): Pair<CComplexObject, List<String>> {
        val bmmModel = ArchetypeEnv.modelForArchetypeId(ArchetypeHrid.makeFromString("openEHR-EHR-$rmClass.test.v1.0.0"))
        val reader = Cadl2Reader(logging = false, keepAntlrErrors = false)
        val listener = Adl2Cadl2Listener()
        reader.read(CharStreams.fromString(cadl.trimIndent(), "test.cdl"), "definition", 0, listener)
        assertTrue(!reader.errors.hasErrors(), "syntax errors: ${reader.errors.errors().map { it -> it.qualifiedMessage() }}")
        val statusReporter = CompileStatusReporter("test")
        val visitor = Cadl2BuilderVisitor(statusReporter, "archetype", "definition.cdl", bmmModel)
        visitor.visitCRootObject(assertNotNull(listener.result))
        val errors = statusReporter.statuses.values.flatten().filter { it -> it.level == LogLevel.ERROR }.map { it -> it.message }
        return visitor.result to errors
    }
}
