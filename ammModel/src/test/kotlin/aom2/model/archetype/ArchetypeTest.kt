package aom2.model.archetype

import org.splashform.ammModel.aom2.model.constraint.ArchetypeSlot
import org.splashform.ammModel.aom2.model.constraint.CAttribute
import org.splashform.ammModel.aom2.model.constraint.CComplexObject
import org.splashform.ammModel.aom2.model.primitive.CTerminologyCode
import org.splashform.ammModel.aom2.model.terminology.ArchetypeTerm
import org.splashform.ammModel.aom2.model.terminology.ValueSet
import org.splashform.ammModel.aom2.model.archetype.Archetype
import org.splashform.ammModel.aom2.model.archetype.ArchetypeHrid
import org.splashform.ammModel.aom2.model.archetype.Assertion
import org.splashform.ammModel.aom2.model.archetype.MultiplicityInterval
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Builds an in-memory archetype modelled on
 * `ammParser/src/test/resources/adl2/pass/flattening/openEHR-EHR-CLUSTER.lab_test_panel.v1.0.0.adls`:
 *
 * ```
 * CLUSTER[id1]                                    -- Laboratory test panel
 *   items (multiple)
 *     CLUSTER[id3]                                -- Laboratory Result
 *       items (multiple)
 *         ELEMENT[id2] occurrences 0..1            -- Result Value
 *         ELEMENT[id6] occurrences 0..1            -- Result Value Status
 *           value (single)
 *             DV_CODED_TEXT[id17]
 *               defining_code (single) -> CTerminologyCode constraint = "ac1"
 *     ArchetypeSlot CLUSTER[id14]                   -- Other Detail (allow_archetype)
 *       includes: [archetype_id/value matches {/.*\/}]   (raw-text Assertion placeholder)
 * ```
 *
 * No ADL2 parser integration exists yet (that's a later phase), so the tree is built directly
 * from the constraint-model constructors — demonstrating that the converted model can represent
 * a real, non-trivial archetype's structure, occurrences, terminology and value set in memory.
 */
private fun buildLabTestPanelArchetype(): Archetype {
    val archetypeId = ArchetypeHrid.makeFromString("openEHR-EHR-CLUSTER.lab_test_panel.v1.0.0")
    val archetype = Archetype.makeEmptyDifferential(archetypeId, "en")

    val root = archetype.definition
    root.setRmTypeName("CLUSTER")
    // makeEmptyDifferential already gave root the terminology's concept code (id1) as its node id.

    val rootItems = CAttribute.makeMultiple("items")
    root.putAttribute(rootItems)

    val labResult = CComplexObject("CLUSTER", "id3")
    rootItems.putChild(labResult)
    val labResultItems = CAttribute.makeMultiple("items")
    labResult.putAttribute(labResultItems)

    val resultValue = CComplexObject("ELEMENT", "id2")
    resultValue.setOccurrences(MultiplicityInterval(0, 1))
    labResultItems.putChild(resultValue)

    val resultValueStatus = CComplexObject("ELEMENT", "id6")
    resultValueStatus.setOccurrences(MultiplicityInterval(0, 1))
    labResultItems.putChild(resultValueStatus)
    val statusValueAttr = CAttribute.makeSingle("value")
    resultValueStatus.putAttribute(statusValueAttr)
    val codedText = CComplexObject("DV_CODED_TEXT", "id17")
    statusValueAttr.putChild(codedText)
    val definingCodeAttr = CAttribute.makeSingle("defining_code")
    codedText.putAttribute(definingCodeAttr)
    definingCodeAttr.putChild(CTerminologyCode.make("ac1"))

    val otherDetail = ArchetypeSlot("CLUSTER", "id14")
    otherDetail.addInclude(Assertion("archetype_id/value matches {/.*/}"))
    rootItems.putChild(otherDetail)

    val terminology = archetype.terminology
    terminology.replaceTermDefinitionItem("en", "id1", "text", "Laboratory test panel")
    terminology.replaceTermDefinitionItem("en", "id1", "description", "Laboratory test results as a single value or in a panel/battery format.")
    terminology.putNewDefinition(ArchetypeTerm.makeAll("id2", "Result Value", "Actual value of the result."))
    terminology.putNewDefinition(ArchetypeTerm.makeAll("id3", "Laboratory Result", "Specific detailed result."))
    terminology.putNewDefinition(ArchetypeTerm.makeAll("id6", "Result Value Status", "The status of the result value."))
    terminology.putNewDefinition(ArchetypeTerm.makeAll("id14", "Other Detail", "Further details including the specimen for the panel."))
    for ((code, text) in listOf("at8" to "Registered", "at9" to "Interim", "at10" to "Final")) {
        terminology.putNewDefinition(ArchetypeTerm.makeAll(code, text, "$text."))
    }
    terminology.putNewDefinition(ArchetypeTerm.makeAll("ac1", "Result Value Status (synthesised)", "The status of the result value (synthesised)."))
    terminology.putValueSet(ValueSet("ac1", listOf("at8", "at9", "at10")))

    return archetype
}

class ArchetypeTest {

    @Test
    fun `archetype id round-trips through construction`() {
        val archetype = buildLabTestPanelArchetype()
        assertEquals("openEHR-EHR-CLUSTER.lab_test_panel.v1.0.0", archetype.archetypeId.asString())
        assertEquals("CLUSTER", archetype.definition.rmTypeName)
        assertEquals("id1", archetype.conceptId)
        assertTrue(archetype.isDifferential)
    }

    @Test
    fun `nested structure is reachable by path from the archetype`() {
        val archetype = buildLabTestPanelArchetype()

        assertTrue(archetype.hasObjectPath("/items[id3]/items[id6]"))
        val status = archetype.objectAtPath("/items[id3]/items[id6]")
        assertEquals("id6", status.nodeId)

        assertTrue(archetype.hasAttributePath("/items[id3]/items[id6]/value"))
    }

    @Test
    fun `occurrences constraints are preserved on nested elements`() {
        val archetype = buildLabTestPanelArchetype()
        val resultValue = archetype.objectAtPath("/items[id3]/items[id2]")
        assertEquals(0, resultValue.occurrences!!.lower)
        assertEquals(1, resultValue.occurrences!!.upper)
    }

    @Test
    fun `coded text constraint is reachable and expands against the terminology value set`() {
        val archetype = buildLabTestPanelArchetype()
        val definingCode = archetype.attributeAtPath("/items[id3]/items[id6]/value[id17]/defining_code")
        val codeConstraint = definingCode.firstChild() as org.splashform.ammModel.aom2.model.primitive.CTerminologyCode

        assertEquals("ac1", codeConstraint.constraint)
        assertTrue(archetype.terminology.hasValueSet("ac1"))
        assertEquals(listOf("at8", "at9", "at10"), archetype.terminology.valueSets.getValue("ac1").members)
    }

    @Test
    fun `archetype slot carries its include assertion as raw source text`() {
        val archetype = buildLabTestPanelArchetype()
        val rootItems = archetype.definition.attributeWithName("items")
        val slot = rootItems.childWithId("id14") as ArchetypeSlot

        assertTrue(slot.hasAnyIncludes)
        assertEquals("archetype_id/value matches {/.*/}", slot.includes.first().sourceText)
    }

    @Test
    fun `idCodesIndex finds every identified node by its code`() {
        val archetype = buildLabTestPanelArchetype()
        val index = archetype.idCodesIndex

        assertTrue(index.containsKey("id6"))
        assertEquals(1, index.getValue("id6").size)
    }

    @Test
    fun `terminology and definition stay consistent for the concept code`() {
        val archetype = buildLabTestPanelArchetype()
        assertEquals(archetype.terminology.conceptCode, archetype.conceptId)
        assertTrue(archetype.terminology.hasCode("id6"))
        assertFalse(archetype.terminology.hasCode("id999"))
    }
}
