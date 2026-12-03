import org.junit.jupiter.api.Test
import org.splashform.adl14Converter.TemplateConversionContext
import kotlin.test.assertEquals

/** The shortened parts of the concept ids of the overlays made by the OET converter. */
class OverlayNamingTest {

    @Test
    fun idsAreShortenedAtTheirLastSeparatorWithinTheLimits() {
        // cut before the separator after the 20th character
        assertEquals("heart_failure_clinic", TemplateConversionContext.shortened("heart_failure_clinic_first_visit_summary"))
        // whole, at most 20 characters
        assertEquals("reason_for_encounter", TemplateConversionContext.shortened("reason_for_encounter"))
        // at a dash
        assertEquals("imaging_exam", TemplateConversionContext.shortened("imaging_exam-rectouterine_pouch"))
        // the last separator leaving at least 10 characters
        assertEquals("slovenia_res", TemplateConversionContext.shortened("slovenia_res_revision_hip_arthroplasty_report"))
        // no separator within the limits: cut at 20
        assertEquals("pharmacogeneticprofi", TemplateConversionContext.shortened("pharmacogeneticprofile_summary"))
    }
}
