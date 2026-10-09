package aom2.model.terminology

import org.splashform.ammModel.aom2.model.terminology.ArchetypeTerm
import org.splashform.ammModel.aom2.model.terminology.ArchetypeTerminology
import org.splashform.ammModel.aom2.model.terminology.ValueSet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Builds a terminology resembling (a subset of) CLUSTER.lab_test_panel's: a concept term, two
 * child terms, and a coded-text value set ("ac1") with three member at-codes plus their
 * definitions.
 */
private fun buildSampleTerminology(): ArchetypeTerminology {
    val terminology = ArchetypeTerminology.makeDifferentialEmpty("en", 0)
    terminology.putNewDefinition(ArchetypeTerm.makeAll("id2", "Result Value", "Actual value of the result."))
    terminology.putNewDefinition(ArchetypeTerm.makeAll("id6", "Result Value Status", "The status of the result value."))
    for ((code, text) in listOf("at8" to "Registered", "at9" to "Interim", "at10" to "Final")) {
        terminology.putNewDefinition(ArchetypeTerm.makeAll(code, text, "$text."))
    }
    // A value-set code (ac-code) also needs its own term definition, just like at-/id-codes.
    terminology.putNewDefinition(ArchetypeTerm.makeAll("ac1", "Result Value Status (synthesised)", "The status of the result value (synthesised)."))
    terminology.putValueSet(ValueSet("ac1", listOf("at8", "at9", "at10")))
    return terminology
}

class ArchetypeTerminologyTest {

    @Test
    fun `makeDifferentialEmpty seeds the concept term at the root id code`() {
        val terminology = ArchetypeTerminology.makeDifferentialEmpty("en", 0)
        assertEquals("id1", terminology.conceptCode)
        assertTrue(terminology.hasCode("id1"))
        assertEquals(0, terminology.specialisationDepth)
        assertFalse(terminology.isSpecialised)
    }

    @Test
    fun `putNewDefinition adds translation placeholders in other languages`() {
        val terminology = buildSampleTerminology()
        terminology.addLanguage("de")

        assertTrue(terminology.hasTermDefinition("de", "id2"))
        val germanTerm = terminology.termDefinition("de", "id2")
        assertTrue(germanTerm.text.contains("Result Value"))
        assertTrue(germanTerm.text.startsWith("*"))
    }

    @Test
    fun `value set holds its member codes and is queryable by value code`() {
        val terminology = buildSampleTerminology()

        assertTrue(terminology.hasValueSet("ac1"))
        assertEquals(listOf("at8", "at9", "at10"), terminology.valueSets.getValue("ac1").members)
        assertTrue(terminology.hasValueSetValueCode("at9"))
        assertFalse(terminology.hasValueSetValueCode("at99"))
    }

    @Test
    fun `highest codes are tracked as definitions are added`() {
        val terminology = buildSampleTerminology()
        assertEquals(6, terminology.highestIdCode)
        assertEquals(10, terminology.highestValueCode)
    }

    @Test
    fun `idCodes and valueCodes partition the term codes`() {
        val terminology = buildSampleTerminology()
        assertTrue(terminology.idCodes.containsAll(listOf("id1", "id2", "id6")))
        assertTrue(terminology.valueCodes.containsAll(listOf("at8", "at9", "at10")))
        assertTrue(terminology.valueSetCodes.contains("ac1"))
    }

    @Test
    fun `removeDefinition removes a code from all languages`() {
        val terminology = buildSampleTerminology()
        terminology.addLanguage("de")
        assertTrue(terminology.hasTermDefinition("de", "id2"))

        terminology.removeDefinition("id2")

        assertFalse(terminology.hasCode("id2"))
        assertFalse(terminology.hasTermDefinition("de", "id2"))
    }
}
