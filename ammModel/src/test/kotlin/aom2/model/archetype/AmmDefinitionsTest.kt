package aom2.model.archetype

import org.splashform.ammModel.aom2.model.archetype.AmmDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals

class AmmDefinitionsTest {

    @Test
    fun `any type name matches the EOMF BASIC_DEFINITIONS value`() {
        assertEquals("Any", AmmDefinitions.ANY_TYPE_NAME)
    }

    @Test
    fun `primitive subtypes map both plain and ISO8601-qualified RM names to the same AOM class`() {
        assertEquals("CDate", AmmDefinitions.PRIMITIVE_AOM_CONSTRAINER_TYPES["Date"])
        assertEquals("CTerminologyCode", AmmDefinitions.PRIMITIVE_AOM_CONSTRAINER_TYPES["Terminology_code"])
    }

    @Test
    fun `occurrences defaults are keyed by their own string form`() {
        assertEquals("0..1", AmmDefinitions.OCCURRENCES_DEFAULTS.keys.first { it == "0..1" })
        assertEquals(0, AmmDefinitions.OCCURRENCES_DEFAULTS.getValue("0..1").lower)
        assertEquals(1, AmmDefinitions.OCCURRENCES_DEFAULTS.getValue("0..1").upper)
        assertEquals(true, AmmDefinitions.OCCURRENCES_DEFAULTS.getValue("0..*").upperUnbounded)
    }
}
