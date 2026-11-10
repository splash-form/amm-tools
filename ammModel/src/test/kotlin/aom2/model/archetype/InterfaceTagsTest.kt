package aom2.model.archetype

import org.splashform.aom2.model.archetype.InterfaceTags
import kotlin.test.Test
import kotlin.test.assertEquals

/** Conversion of path descriptions into identifier-like interface tags; cases from openEHR CKM term texts. */
class InterfaceTagsTest {

    @Test
    fun `symbols become words, punctuation delimiters`() {
        assertTag("data_Any_event_data_Age_ge_60_years_value", "data_Any_event_data_Age ≥ 60 years_value")
        assertTag("Elevated_temperature_gt_37_3_deg_C_or_99_1_deg_F", "Elevated temperature (>37.3°C or 99.1°F)")
        assertTag("Neutrophils_percent", "Neutrophils, %")
        assertTag("Initial_screening_Is_the_body_mass_index_lt_20_5_kg_m2", "Initial screening/Is the body mass index < 20.5 kg/m²")
        assertTag("Building_complex_sub_unit_type_abbreviation", "Building/complex sub-unit type—abbreviation")
        assertTag("Sit_to_stand_starting_position_le_90_deg_hip_flexion", "Sit to stand (starting position ≤90º hip flexion)")
    }

    @Test
    fun `non-ASCII letters are transliterated`() {
        assertTag("Kostindex_Frukt_och_bar", "Kostindex/Frukt och bär")
        assertTag("Target_O2_saturation", "Target O₂ saturation")
        assertTag("Serum_beta2_microglobulin", "Serum β2-microglobulin")
        assertTag("Carotenoids_Beta_cryptoxanthin", "Carotenoids/Β-cryptoxanthin")
        assertTag("EMSO", "EMŠO")
        assertTag("Strasse", "Straße")
    }

    @Test
    fun `other characters are removed`() {
        assertTag("Event_Series_pt_7_10_days", "*Event Series pt (7–10 days)*")
        assertTag("Womens_personal_attributes", "Women’s personal attributes")
        assertTag("Outcome_known", "Outcome known？")
        assertTag("past_3_months_due_to", "past 3\r\n months due to")
        assertTag("past_3_months", "past 3 months")
    }

    @Test
    fun `delimiters are kept to one, and a leading digit is prefixed`() {
        assertTag("_3_months", "(3 months)")
        assertTag("Age-ge-60", "Age ≥ 60", "-")
        assertTag("Agege60", "Age ≥ 60", "")
    }

    private fun assertTag(expected: String, description: String, delimiter: String = "_") {
        assertEquals(expected, InterfaceTags.fromDescription(description, delimiter), description)
    }
}
