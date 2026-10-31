import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.splashform.adl2Shredder.ArchetypeShredder
import org.splashform.amm2Materializer.ArchetypeMaterializer
import org.splashform. aom2.common.AmmDefinitions
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.primitive.CDuration
import org.splashform.aom2.model.primitive.CInteger
import org.splashform.aom2.model.primitive.CReal
import org.splashform.aom2.model.primitive.CString
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.grammarUtils.logger.CompileStatusReporter
import org.splashform.grammarUtils.logger.CompilerOptions
import java.io.File
import java.math.BigDecimal
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Shreds two real archetype fixtures and fully materializes each one, including
 * `model/definition.cdl` via [org.splashform.amm2Materializer.Cadl2BuilderVisitor] — the part
 * [SectionMaterializerTest] deliberately stops short of. `model/rules.el` is still not handled
 * (see [org.splashform.amm2Materializer.Adl2RulesBuilderVisitor]'s class doc).
 *
 * [Cadl2BuilderVisitor][org.splashform.amm2Materializer.Cadl2BuilderVisitor] resolves attribute
 * single/multiple-valuedness against the real RM, so (as in [ArchetypeLibraryTest]) this loads
 * the real `openehr-bmm` sibling checkout once per test.
 */
class ArchetypeMaterializerTest {

    @BeforeEach
    fun loadReferenceModel() {
        TestReferenceModels.load()
    }

    @Test
    fun materializesAnnotationsRmPathArchetype(@TempDir tempDir: File) {
        val archetype = materialize(ANNOTATIONS_RM_PATH_FIXTURE, ANNOTATIONS_RM_PATH_SUBDIR, tempDir)
        assertEquals("openEHR-EHR-COMPOSITION.annotations_rm_path.v1.0.0", archetype.archetypeId.physicalId)
        assertEquals("Prescription", archetype.terminology.termDefinition("en", "id1").text)
        assertTrue(archetype.hasAnnotations())
        assertEquals(setOf("en"), archetype.annotations?.documentation?.keys?.toSet())
        assertEquals(listOf("/context/start_time", "/context/location", "/context/health_care_facility/name"), archetype.annotations?.paths?.toList())
        assertEquals("consultation start time", archetype.annotationsAtPath("en", "/context/start_time")?.get("local_name"))

        val composition = archetype.definition
        assertEquals("COMPOSITION", composition.rmTypeName)
        assertEquals("id1", composition.nodeId)

        val category = composition.attributeWithName("category").firstChild() as CComplexObject
        val definingCode = category.attributeWithName("defining_code").firstChild() as CTerminologyCode
        assertEquals("at1", definingCode.constraint)

        val eventContext = composition.attributeWithName("context").childWithId("id11") as CComplexObject
        val itemTree = eventContext.attributeWithName("other_context").childWithId("id2") as CComplexObject
        val itemsAttr = itemTree.attributeWithName("items")
        // forced multiple: CLUSTER[id3]'s own occurrences (0..*) could never fit a single-valued attribute
        assertTrue(itemsAttr.isMultiple)
        val cluster = itemsAttr.childWithId("id3") as CComplexObject
        assertEquals("CLUSTER", cluster.rmTypeName)
        assertTrue(cluster.occurrences?.upperUnbounded == true)
        assertEquals(4, cluster.attributeWithName("items").children.size)

        val content = composition.attributeWithName("content")
        assertTrue(content.isMultiple)
        assertEquals("1..*", content.cardinality?.interval?.asString())
        assertEquals(2, content.children.size)

        val instructionSlot = content.childWithId("id8") as ArchetypeSlot
        assertEquals("INSTRUCTION", instructionSlot.rmTypeName)
        assertEquals(1, instructionSlot.includes.size)
        assertTrue(instructionSlot.includes.first().sourceText.contains("medication"))

        val entrySlot = content.childWithId("id9") as ArchetypeSlot
        assertEquals("ENTRY", entrySlot.rmTypeName)
        assertTrue(entrySlot.includes.first().sourceText.contains(".*"))
    }

    @Test
    fun materializesBloodPressureArchetype(@TempDir tempDir: File) {
        val archetype = materialize(BLOOD_PRESSURE_FIXTURE, BLOOD_PRESSURE_SUBDIR, tempDir)
        assertEquals("openEHR-EHR-OBSERVATION.blood_pressure.v2.0.8", archetype.archetypeId.physicalId)
        assertEquals("Blood pressure", archetype.terminology.termDefinition("en", "id1").text)

        val observation = archetype.definition
        assertEquals("OBSERVATION", observation.rmTypeName)
        assertEquals("id1", observation.nodeId)

        val history = observation.attributeWithName("data").childWithId("id2") as CComplexObject
        val events = history.attributeWithName("events")

        val event = events.childWithId("id7") as CComplexObject
        val eventData = event.attributeWithName("data").childWithId("id4") as CComplexObject
        val systolic = eventData.attributeWithName("items").childWithId("id5") as CComplexObject
        val systolicValue = systolic.attributeWithName("value").childWithId("id1061") as CComplexObject
        assertEquals("DV_QUANTITY", systolicValue.rmTypeName)

        val magnitude = systolicValue.attributeWithName("magnitude").firstChild() as CReal
        assertEquals(1, magnitude.intervals.size)
        val interval = magnitude.intervals.first()
        assertEquals(BigDecimal("0.0"), interval.lower)
        assertEquals(BigDecimal("1000.0"), interval.upper)
        assertTrue(interval.lowerIncluded)
        assertFalse(interval.upperIncluded, "magnitude's upper bound is exclusive (`..<1000.0`) in the source archetype")

        val units = systolicValue.attributeWithName("units").firstChild() as CString
        assertEquals("mm[Hg]", units.singleValue)

        val precision = systolicValue.attributeWithName("precision").firstChild() as CInteger
        assertEquals(0, precision.singleValue)

        val property = systolicValue.attributeWithName("property").firstChild() as CTerminologyCode
        assertEquals("at1057", property.constraint)

        val intervalEvent = events.childWithId("id1043") as CComplexObject
        val width = intervalEvent.attributeWithName("width").childWithId("id1072") as CComplexObject
        val durationValue = width.attributeWithName("value").firstChild() as CDuration
        assertEquals("PT24H", durationValue.pattern)

        val protocol = observation.attributeWithName("protocol").childWithId("id12") as CComplexObject
        val deviceSlot = protocol.attributeWithName("items").childWithId("id1026") as ArchetypeSlot
        assertEquals("CLUSTER", deviceSlot.rmTypeName)
        assertEquals(1, deviceSlot.includes.size)
        assertTrue(deviceSlot.includes.first().sourceText.contains("device"))
    }

    private fun materialize(fixtureResourcePath: String, archetypeSubdir: String, tempDir: File): AuthoredArchetype {
        val sourceFile = File(
            requireNotNull(javaClass.classLoader.getResource(fixtureResourcePath)) {
                "test fixture not found on classpath: $fixtureResourcePath"
            }.toURI()
        )
        ArchetypeShredder.shred(sourceFile, tempDir)
        val statusReporter = CompileStatusReporter(archetypeSubdir)
        val archetype = ArchetypeMaterializer(AmmDefinitions.ARTEFACT_TYPE_ARCHETYPE, File(tempDir, archetypeSubdir).path).materialize(statusReporter)
        statusReporter.logAll(CompilerOptions.reportingLevel)
        return assertNotNull(archetype, "materialisation of $archetypeSubdir failed: ${statusReporter.statuses}")
    }

    companion object {
        private const val ANNOTATIONS_RM_PATH_FIXTURE =
            "adl2/pass/description/annotations/openEHR-EHR-COMPOSITION.annotations_rm_path.v1.0.0.adls"
        private const val ANNOTATIONS_RM_PATH_SUBDIR = "openEHR-EHR-COMPOSITION.annotations_rm_path/v1"

        private const val BLOOD_PRESSURE_FIXTURE =
            "adl2/pass/real_world/openEHR-EHR-OBSERVATION.blood_pressure.v2.0.8.adls"
        private const val BLOOD_PRESSURE_SUBDIR = "openEHR-EHR-OBSERVATION.blood_pressure/v2"
    }
}
