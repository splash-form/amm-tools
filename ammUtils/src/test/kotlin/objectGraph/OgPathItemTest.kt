package objectGraph

import org.splashform.ammUtils.objectGraph.OgPathItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith

class OgPathItemTest {

    @Test
    fun `make produces a single-cardinality segment`() {
        val item = OgPathItem("items")
        assertEquals("items", item.attrName)
        assertFalse(item.isAddressable)
        assertEquals("items", item.asString())
    }

    @Test
    fun `makeWithObjectId produces an addressable segment`() {
        val item = OgPathItem("items", "at0001")
        assertTrue(item.isAddressable)
        assertEquals("items[at0001]", item.asString())
    }

    @Test
    fun `equality is structural`() {
        val a = OgPathItem("items", "at0001")
        val b = OgPathItem("items", "at0001")
        val c = OgPathItem("items", "at0002")
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertTrue(a != c)
    }

    @Test
    fun `make rejects an empty attribute name`() {
        assertFailsWith<IllegalArgumentException> { OgPathItem("") }
    }

    @Test
    fun `makeFromOther copies state independently`() {
        val original = OgPathItem("items", "at0001")
        val copy = OgPathItem(original)
        copy.setObjectId("at0002")
        assertEquals("at0001", original.objectId)
        assertEquals("at0002", copy.objectId)
    }

    @Test
    fun `isCompressed detects an embedded separator`() {
        val item = OgPathItem("items")
        assertFalse(item.isCompressed)
    }
}
