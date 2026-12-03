import org.junit.jupiter.api.Test
import org.splashform.adl14Converter.AdJsonReader
import org.splashform.adl14Converter.AdJsonTemplateConverter
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** The reading of Archetype Designer templates (`.t.json`), and the versions of the templates made. */
class AdJsonTemplateTest {

    @Test
    fun theVersionIsTheSemVer() {
        assertEquals("1.0.0-alpha.37", AdJsonTemplateConverter.version("1.0.0-alpha.37"))
        assertEquals("2.0.0", AdJsonTemplateConverter.version("2.0.0"))
        // AD's 1.0.0-alpha7, without the dot
        assertEquals("1.0.0-alpha.7", AdJsonTemplateConverter.version("1.0.0-alpha7"))
        assertNull(AdJsonTemplateConverter.version("draft"))
    }

    @Test
    fun aTemplateIsReadWithItsOverlays() {
        val template = AdJsonReader.read("""
            {
              "@type": "TEMPLATE", "templateId": "Amniotomy",
              "archetypeId": { "@type": "ARCHETYPE_HRID", "value": "openEHR-EHR-ACTION.t_procedure.v1" },
              "parentArchetypeId": "openEHR-EHR-ACTION.procedure.v1",
              "originalLanguage": { "terminologyId": { "value": "ISO_639-1" }, "codeString": "sv" },
              "description": { "otherDetails": { "sem_ver": "1.0.0-alpha.2", "licence": "CC-BY-SA" } },
              "definition": { "@type": "C_COMPLEX_OBJECT", "rmTypeName": "ACTION", "nodeId": "at0000.1", "attributes": [], "attributeTuples": [] },
              "terminology": {
                "termDefinitions": { "sv": { "at0.1": { "@type": "ARCHETYPE_TERM", "code": "at0.1", "text": "Fostervatten", "description": "" } } },
                "valueSets": { "ac0.1": { "@type": "VALUE_SET", "id": "ac0.1", "members": ["at0027", "at0028"] } }
              },
              "templateOverlays": [ {
                "@type": "TEMPLATE_OVERLAY",
                "archetypeId": { "@type": "ARCHETYPE_HRID", "value": "openEHR-EHR-CLUSTER.ovl-inspection_body_fluid-002.v0" },
                "parentArchetypeId": "openEHR-EHR-CLUSTER.inspection_body_fluid.v0",
                "definition": { "@type": "C_COMPLEX_OBJECT", "rmTypeName": "CLUSTER", "nodeId": "at0000.1" }
              } ]
            }
        """.trimIndent())
        assertEquals("Amniotomy", template.name)
        assertEquals("sv", template.originalLanguage)
        assertEquals("1.0.0-alpha.2", template.semVer)
        assertEquals("openEHR-EHR-ACTION.procedure.v1", template.root.parentArchetypeId)
        assertEquals(Pair("Fostervatten", ""), template.root.terms("sv")["at0.1"])
        assertEquals(listOf("at0027", "at0028"), template.root.valueSets["ac0.1"])
        assertEquals("openEHR-EHR-CLUSTER.inspection_body_fluid.v0", template.overlays.getValue("openEHR-EHR-CLUSTER.ovl-inspection_body_fluid-002.v0").parentArchetypeId)
    }

    @Test
    fun onlyTemplatesAreRead() {
        assertFailsWith<IllegalArgumentException> { AdJsonReader.read("""{ "@type": "ARCHETYPE" }""") }
    }
}
