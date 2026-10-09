package aom2.model.constraint

import org.splashform.ammModel.aom2.model.archetype.MultiplicityInterval
import org.splashform.ammModel.aom2.model.constraint.CArchetypeRoot
import org.splashform.ammModel.aom2.model.constraint.CAttribute
import org.splashform.ammModel.aom2.model.constraint.CComplexObject
import org.splashform.ammModel.aom2.model.constraint.Cardinality
import org.splashform.ammModel.aom2.model.primitive.CTerminologyCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Builds a small structure resembling the CLUSTER.lab_test_panel archetype:
 *
 * ```
 * CLUSTER[id1]
 *   items (multiple)
 *     CLUSTER[id3]
 *       items (multiple)
 *         ELEMENT[id2] occurrences 0..1
 *         ELEMENT[id6] occurrences 0..1
 *           value (single)
 *             DV_CODED_TEXT[id17]
 *               defining_code (single)
 *                 CTerminologyCode constraint = "ac1"
 * ```
 */
private fun buildSampleClusterTree(): CComplexObject {
    val root = CComplexObject("CLUSTER", "id1")
    val rootItems = CAttribute.makeMultiple("items")
    root.putAttribute(rootItems)

    val inner = CComplexObject("CLUSTER", "id3")
    rootItems.putChild(inner)
    val innerItems = CAttribute.makeMultiple("items")
    inner.putAttribute(innerItems)

    val resultValue = CComplexObject("ELEMENT", "id2")
    resultValue.setOccurrences(MultiplicityInterval(0, 1))
    innerItems.putChild(resultValue)

    val resultStatus = CComplexObject("ELEMENT", "id6")
    resultStatus.setOccurrences(MultiplicityInterval(0, 1))
    innerItems.putChild(resultStatus)
    val statusValue = CAttribute.makeSingle("value")
    resultStatus.putAttribute(statusValue)
    val codedText = CComplexObject("DV_CODED_TEXT", "id17")
    statusValue.putChild(codedText)
    val definingCode = CAttribute.makeSingle("defining_code")
    codedText.putAttribute(definingCode)
    definingCode.putChild(CTerminologyCode.make("ac1"))

    return root
}

class CComplexObjectTest {

    @Test
    fun `putAttribute and putChild wire up parent links`() {
        val root = CComplexObject("CLUSTER", "id1")
        val items = CAttribute.makeMultiple("items")
        root.putAttribute(items)

        assertTrue(root.hasAttribute("items"))
        assertEquals(root, items.parent)

        val child = CComplexObject("ELEMENT", "id2")
        items.putChild(child)
        assertTrue(items.hasChild(child))
        assertEquals(items, child.parent)
    }

    @Test
    fun `anyAllowed reflects whether an attribute has children`() {
        val attr = CAttribute.makeSingle("value")
        assertTrue(attr.anyAllowed)
        attr.putChild(CComplexObject("DV_TEXT", "id15"))
        assertFalse(attr.anyAllowed)
    }

    @Test
    fun `occurrences and existence constraints are enforced by validation`() {
        val root = CComplexObject("CLUSTER", "id1")
        val items = CAttribute.makeSingle("items")
        root.putAttribute(items)
        val child = CComplexObject("ELEMENT", "id2")
        items.putChild(child)

        // valid: single attribute, occurrences upper <= 1
        child.setOccurrences(MultiplicityInterval(0, 1))
        assertFailsWith<IllegalArgumentException> {
            child.setOccurrences(MultiplicityInterval(0, 2))
        }
    }

    @Test
    fun `tree-wide path resolution finds nested nodes`() {
        val root = buildSampleClusterTree()

        assertTrue(root.hasObjectPath("/items[id3]/items[id6]"))
        val status = root.objectAtPath("/items[id3]/items[id6]")
        assertEquals("id6", status.nodeId)

        assertTrue(root.hasPath("/items[id3]/items[id6]/value/defining_code"))
    }

    @Test
    fun `pathMap covers attributes and objects below the root`() {
        val root = buildSampleClusterTree()
        val paths = root.pathMap.keys

        assertTrue(paths.contains("/items"))
        assertTrue(paths.contains("/items[id3]"))
        assertTrue(paths.contains("/items[id3]/items[id2]"))
        // Note: pathMap folds an addressable intermediate object's id into a predicate on its
        // containing attribute (see the ammUtils objectGraph phase-1 notes), so the DV_CODED_TEXT
        // object's id ("id17") appears as a predicate on "value", not as its own segment.
        assertTrue(paths.contains("/items[id3]/items[id6]/value[id17]/defining_code"))
    }

    @Test
    fun `cardinality constrains a multiple attribute`() {
        val attr = CAttribute.makeMultiple("items", cardinality = Cardinality(MultiplicityInterval.makeUpperUnbounded(1)))
        assertTrue(attr.isMultiple)
        assertEquals(1, attr.cardinality!!.lower)
        assertTrue(attr.cardinality!!.upperUnbounded)
    }

    @Test
    fun `c_archetype_root carries an archetype reference and contributes it to congruence`() {
        val slotFiller = CArchetypeRoot("CLUSTER", "id1", "openEHR-EHR-CLUSTER.lab_test_panel.v1")
        val sameRef = CArchetypeRoot("CLUSTER", "id1", "openEHR-EHR-CLUSTER.lab_test_panel.v1")
        val differentRef = CArchetypeRoot("CLUSTER", "id1", "openEHR-EHR-CLUSTER.other.v1")

        assertTrue(slotFiller.cCongruentTo(sameRef))
        assertFalse(slotFiller.cCongruentTo(differentRef))
    }

    @Test
    fun `invalid archetype ref is rejected at construction`() {
        assertFailsWith<IllegalArgumentException> {
            CArchetypeRoot("CLUSTER", "id1", "not a valid archetype ref !!")
        }
    }
}
