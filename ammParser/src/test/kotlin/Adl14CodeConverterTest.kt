import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Test
import org.splashform.adl14Coding.Adl14CodeConverter
import org.splashform.adl14Coding.Adl14CodeRestorer
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Tests [Adl14CodeConverter] on small ADL 1.4-coded definition and terminology fragments, modelled on
 * the CKM-adl2 archetypes (Task10).
 */
class Adl14CodeConverterTest {

    @Test
    fun detectsAdl14Coding() {
        assertTrue(Adl14CodeConverter.isAdl14Coded(DEFINITION))
        assertTrue(Adl14CodeConverter.isAdl14Coded("    -- comment [id1]\n    CLUSTER[at0000.1] matches {*}"))
        assertFalse(Adl14CodeConverter.isAdl14Coded("    CLUSTER[id1] matches {\n        items matches {[at4]}\n    }"))
    }

    @Test
    fun convertsAndRestoresTheCodesOfDefaultValues() {
        val definition = """
            ELEMENT[at0000] matches {
                value matches {
                    DV_CODED_TEXT[at0001] matches {
                        defining_code matches {[local::at0055]}
                    }
                }
                /value/_default = (json) {
                    "_type": "DV_CODED_TEXT",
                    "value": "at0054 is not converted in a text",
                    "defining_code": {
                        "terminology_id": {
                            "value": "local"
                        },
                        "code_string": "at0054"
                    }
                }
            }
        """.trimIndent()
        val converter = Adl14CodeConverter(definition, emptySet())
        val converted = converter.convertDefinition()
        assertTrue("\"code_string\": \"at54\"" in converted, converted)
        assertTrue("\"at0054 is not converted in a text\"" in converted, converted)
        // a code used only in a default value is a value code
        assertTrue("at0054" in converter.valueCodes, converter.valueCodes.toString())

        val adl = "archetype (adl_version=2.4.0; rm_release=1.1.0)\n\topenEHR-EHR-ELEMENT.test.v1.0.0\n\ndefinition\n$converted\n"
        val restored = Adl14CodeRestorer(null).restoreAdl(adl, "openEHR-EHR-ELEMENT.test.v1.0.0", listOf(converter.codeMap))
        assertTrue("\"code_string\": \"at0054\"" in restored, restored)
    }

    @Test
    fun convertsDefinition() {
        val converter = Adl14CodeConverter(DEFINITION, emptySet())
        val converted = converter.convertDefinition()

        // node ids, including generic types, paths and order markers
        assertTrue("ACTION[id1] matches {" in converted)
        assertTrue("ISM_TRANSITION[id11] matches {" in converted)
        assertTrue("DV_INTERVAL<DV_QUANTITY>[id9003]" in converted)
        assertTrue("/data[id2]/items matches {" in converted)
        assertTrue("after [id4]" in converted)
        assertTrue("allow_archetype CLUSTER[id40] matches {" in converted)

        // value codes and value set codes
        assertTrue("careflow_step matches {[at10]}" in converted)
        assertTrue("current_state matches {[at9000]}" in converted)
        assertTrue("defining_code matches {[ac9001; at8]}" in converted)
        assertTrue("defining_code matches {[ac4]}" in converted)

        // comments and strings unchanged
        assertTrue("-- at0010 stays" in converted)
        assertTrue("\"at0010 text\"" in converted)
        assertTrue(converter.takeErrors().isEmpty())
    }

    @Test
    fun convertsTerminologyByUse() {
        val converter = Adl14CodeConverter(DEFINITION, setOf("at0020"))
        converter.convertDefinition()
        val terminology = converter.convertTerminology(Json.parseToJsonElement(TERMINOLOGY))
        val definitions = terminology.jsonObject.getValue("term_definitions").jsonObject.getValue("en").jsonObject

        assertEquals(
            listOf("id1", "id11", "at10", "id40", "id21.1", "at5", "at0.1"),
            definitions.keys.toList()
        )

        val bindings = terminology.jsonObject.getValue("term_bindings").jsonObject.getValue("SNOMED-CT").jsonObject
        assertEquals(listOf("id1", "at5", "/data[id2]/items[id40]"), bindings.keys.toList())

        val valueSet = terminology.jsonObject.getValue("value_sets").jsonObject.getValue("ac4").jsonObject
        assertEquals("ac4", valueSet.getValue("id").jsonPrimitive.content)
        assertEquals(listOf("at5", "at0.1"), valueSet.getValue("members").jsonArray.map { it -> it.jsonPrimitive.content })
        assertTrue(converter.takeErrors().isEmpty())

        // every conversion is recorded, from the new code to the original one
        mapOf("id1" to "at0000", "id11" to "at0010", "at10" to "at0010", "id9003" to "at9003", "ac9001" to "ac9001",
            "ac4" to "ac0004", "id21.1" to "at0020.1", "at5" to "at0005", "at0.1" to "at0.1", "id40" to "at0039"
        ).forEach { (code, original) -> assertEquals(original, converter.codeMap[code], code) }
    }

    @Test
    fun convertsAnnotationPaths() {
        val converter = Adl14CodeConverter(DEFINITION, emptySet())
        val annotations: JsonElement = Json.parseToJsonElement(
            """{ "documentation": { "en": { "/data[at0001]/items[at0039]": { "design note": "at0039 here" } } } }"""
        )
        val converted = converter.convertAnnotations(annotations)
        val en = converted.jsonObject.getValue("documentation").jsonObject.getValue("en").jsonObject
        assertEquals(listOf("/data[id2]/items[id40]"), en.keys.toList())
        assertEquals("at0039 here", en.getValue("/data[id2]/items[id40]").jsonObject.getValue("design note").jsonPrimitive.content)
    }

    @Test
    fun reportsCollisions() {
        val converter = Adl14CodeConverter("    CLUSTER[at0000] matches {\n        items matches {\n            ELEMENT[at0999]\n            ELEMENT[at1000]\n        }\n    }", emptySet())
        converter.convertDefinition()
        val errors = converter.takeErrors()
        assertEquals(1, errors.size, errors.toString())
        assertTrue("id1000" in errors.first())
    }

    private companion object {
        val DEFINITION: String = """
            |    ACTION[at0000] matches {    -- Action
            |        ism_transition matches {
            |            ISM_TRANSITION[at0010] matches {    -- Planned
            |                current_state matches {[at9000]}
            |                careflow_step matches {[at0010]}    -- at0010 stays
            |            }
            |        }
            |        description matches {
            |            ITEM_TREE[at0001] matches {
            |                items matches {
            |                    ELEMENT[at0003] matches {
            |                        value matches {
            |                            DV_TEXT matches {"at0010 text"}
            |                            DV_INTERVAL<DV_QUANTITY>[at9003]
            |                            DV_CODED_TEXT[at9004] matches {
            |                                defining_code matches {[ac9001; at8]}
            |                            }
            |                            DV_CODED_TEXT[at9005] matches {
            |                                defining_code matches {[ac0004]}
            |                            }
            |                        }
            |                    }
            |                    after [at0003]
            |                    allow_archetype CLUSTER[at0039] matches {
            |                        include
            |                            archetype_id/value matches {/.*/}
            |                    }
            |                }
            |            }
            |        }
            |        /data[at0001]/items matches {*}
            |    }
            |""".trimMargin()

        /** Terminology: a dual-use code (at0010), a lineage node id (at0020.1), a value code (at0005), an unused code (at0.1). */
        val TERMINOLOGY: String = """
            {
              "term_definitions": { "en": {
                "at0000": { "text": "Action" },
                "at0010": { "text": "Planned" },
                "at0039": { "text": "Slot" },
                "at0020.1": { "text": "Redefined parent node" },
                "at0005": { "text": "A value" },
                "at0.1": { "text": "Unused" }
              } },
              "term_bindings": { "SNOMED-CT": {
                "at0000": "http://snomed.info/id/1",
                "at0005": "http://snomed.info/id/2",
                "/data[at0001]/items[at0039]": "http://snomed.info/id/3"
              } },
              "value_sets": { "ac0004": { "id": "ac0004", "members": ["at0005", "at0.1"] } }
            }
        """.trimIndent()
    }
}
