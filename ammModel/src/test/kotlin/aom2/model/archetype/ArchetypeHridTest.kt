package aom2.model.archetype

import org.splashform.ammModel.aom2.model.archetype.ArchetypeHrid
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Exercises [ArchetypeHrid] against real archetype id strings drawn from the test archetypes in
 * `ammParser/src/test/resources/adl2/pass/flattening/`.
 */
class ArchetypeHridTest {

    @Test
    fun `parses a simple versioned archetype id`() {
        val id = ArchetypeHrid.makeFromString("openEHR-EHR-CLUSTER.lab_test_panel.v1.0.0")
        assertEquals("openEHR", id.rmPublisher)
        assertEquals("EHR", id.rmPackage)
        assertEquals("CLUSTER", id.rmClass)
        assertEquals("lab_test_panel", id.conceptId)
        assertEquals("1.0.0", id.releaseVersion)
        assertEquals("openEHR-EHR-CLUSTER.lab_test_panel.v1.0.0", id.asString())
    }

    @Test
    fun `parses a specialised concept id with a hyphenated domain concept`() {
        val id = ArchetypeHrid.makeFromString("openEHR-EHR-CLUSTER.lab_test_panel-lipid_studies.v1.0.0")
        assertEquals("lab_test_panel-lipid_studies", id.conceptId)
        assertEquals("1", id.majorVersion)
    }

    @Test
    fun `parses an archetype id with an underscore-qualified package, as used by EHR_EXTRACT`() {
        val id = ArchetypeHrid.makeFromString("openEHR-EHR_EXTRACT-EXTRACT.t_basic_discharge_summary_sf.v1.0.0")
        assertEquals("EHR_EXTRACT", id.rmPackage)
        assertEquals("EXTRACT", id.rmClass)
    }

    @Test
    fun `major-version-only references are valid but not valid full ids`() {
        assertTrue(ArchetypeHrid.isValidRef("openEHR-EHR-CLUSTER.lab_test_panel.v1"))
        assertFalse(ArchetypeHrid.isValidAdl2Id("openEHR-EHR-CLUSTER.lab_test_panel.v1"))
    }

    @Test
    fun `rejects a malformed id`() {
        assertFalse(ArchetypeHrid.isValidId("not an archetype id"))
    }

    @Test
    fun `default id round-trips`() {
        val id = ArchetypeHrid.makeDefault()
        assertEquals("openEHR-EHR-ENTRY.any.v0.0.1", id.physicalId)
    }
}
