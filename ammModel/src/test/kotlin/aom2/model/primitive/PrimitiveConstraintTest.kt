package aom2.model.primitive

import org.splashform.ammModel.aom2.model.primitive.CBoolean
import org.splashform.ammModel.aom2.model.primitive.CInteger
import org.splashform.ammModel.aom2.model.primitive.CString
import org.splashform.ammModel.aom2.model.primitive.CTerminologyCode
import org.splashform.ammModel.aom2.model.primitive.ValueInterval
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PrimitiveConstraintTest {

    @Test
    fun `c_integer bounded interval accepts values in range`() {
        val c = CInteger.makeInterval(ValueInterval(1, 10))
        assertTrue(c.validValue(5))
        assertFalse(c.validValue(11))
        assertFalse(c.anyAllowed)
    }

    @Test
    fun `c_integer with no constraint allows any value`() {
        val c = CInteger()
        assertTrue(c.anyAllowed)
        assertTrue(c.validValue(42))
    }

    @Test
    fun `c_boolean true_false allows both and reports as not single-valued`() {
        val c = CBoolean.makeTrueFalse()
        assertTrue(c.trueValid)
        assertTrue(c.falseValid)
        assertFalse(c.isSingleValue)
    }

    @Test
    fun `c_string regex value matches conforming strings`() {
        val c = CString.makeValue("/[0-9]+/")
        assertTrue(c.validValue("12345"))
        assertFalse(c.validValue("abc"))
    }

    @Test
    fun `c_string value list is a strict superset check for conformance`() {
        val narrow = CString.makeValueList(listOf("a", "b"))
        val wide = CString.makeValueList(listOf("a", "b", "c"))
        assertTrue(narrow.cValueConformsTo(wide))
        assertFalse(wide.cValueConformsTo(narrow))
    }

    @Test
    fun `c_terminology_code with a value-set code expands via the assigned value set terms`() {
        val c = CTerminologyCode.make("ac1")
        assertTrue(c.isConstraintValueSet)
        assertTrue(c.valueSetExpanded.isEmpty())

        c.setValueSetTerms(listOf("at1", "at2"))
        assertEquals(listOf("at1", "at2"), c.valueSetExpanded)
        assertTrue(c.validValue("at1"))
        assertFalse(c.validValue("at3"))
    }

    @Test
    fun `c_terminology_code any_allowed when unconstrained`() {
        val c = CTerminologyCode()
        assertTrue(c.anyAllowed)
        assertTrue(c.validValue("at999"))
    }
}
