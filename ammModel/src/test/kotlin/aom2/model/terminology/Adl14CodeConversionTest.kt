package aom2.model.terminology

import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Tests the ADL 1.4 legacy code conversion functions of [Adl2TermCodeTools], with the examples of Task10. */
class Adl14CodeConversionTest {

    @Test
    fun recognisesAdl14Codes() {
        listOf("at0000", "at0004.1", "at0.1", "at9000", "at0000.0.4").forEach { it ->
            assertTrue(Adl2TermCodeTools.isAdl14IdCode(it), it)
        }
        listOf("id1", "ac0001", "at", "at0004.", "atx").forEach { it ->
            assertFalse(Adl2TermCodeTools.isAdl14IdCode(it), it)
        }
        listOf("at0004", "ac0004", "ac9002.4", "at103").forEach { it ->
            assertTrue(Adl2TermCodeTools.isAdl14ValueCode(it), it)
        }
        assertFalse(Adl2TermCodeTools.isAdl14ValueCode("id1"))
    }

    @Test
    fun convertsIdCodes() {
        mapOf(
            // zero-padded: incremented
            "at0000" to "id1",
            "at0000.1" to "id1.1",
            "at0000.0.4" to "id1.0.4",
            "at0039" to "id40",
            "at0039.1" to "id40.1",
            // not zero-padded: leader only
            "at9000" to "id9000",
            "at5043" to "id5043",
            "at9003.1" to "id9003.1",
            "at0.1" to "id0.1",
            "at0.2.1" to "id0.2.1",
            "at0.0.9000" to "id0.0.9000"
        ).forEach { (code, expected) -> assertEquals(expected, Adl2TermCodeTools.adl14IdCodeToAdl2IdCode(code), code) }
    }

    @Test
    fun convertsValueCodes() {
        mapOf(
            "at0004" to "at4",
            "at0034" to "at34",
            "at0034.4" to "at34.4",
            "at0005.0.2" to "at5.0.2",
            "at103" to "at103",
            "at0.1" to "at0.1",
            "ac0004" to "ac4",
            "ac9002" to "ac9002",
            "ac9002.4" to "ac9002.4",
            "ac0005.0.2" to "ac5.0.2",
            "ac103" to "ac103"
        ).forEach { (code, expected) -> assertEquals(expected, Adl2TermCodeTools.adl14ValueCodeToAdl2ValueCode(code), code) }
    }

    @Test
    fun rejectsNonAdl14Codes() {
        assertFailsWith<IllegalArgumentException> { Adl2TermCodeTools.adl14IdCodeToAdl2IdCode("id1") }
        assertFailsWith<IllegalArgumentException> { Adl2TermCodeTools.adl14ValueCodeToAdl2ValueCode("id1") }
    }
}
