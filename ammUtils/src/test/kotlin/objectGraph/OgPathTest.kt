package objectGraph

import org.splashform.ammUtils.objectGraph.OgPath
import org.splashform.ammUtils.objectGraph.OgPathItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OgPathTest {

    @Test
    fun `parentPath drops the last segment`() {
        val path = OgPath("/items[at0001]/events[1]")
        assertEquals("/items[at0001]", path.parentPath().asString())
    }

    @Test
    fun `subPath drops the first segment`() {
        val path = OgPath("/items[at0001]/events[1]")
        assertEquals("events[1]", path.subPath().asString())
    }

    @Test
    fun `subPathFrom extracts a trailing slice`() {
        val path = OgPath("/a/b/c/d")
        assertEquals("c/d", path.subPathFrom(2).asString())
    }

    @Test
    fun `appendSegment and prependSegment mutate in place`() {
        val path = OgPath.makeRelative(OgPathItem("b"))
        path.appendSegment(OgPathItem("c"))
        path.prependSegment(OgPathItem("a"))
        assertEquals("a/b/c", path.asString())
    }

    @Test
    fun `appendPath and prependPath combine two paths`() {
        val front = OgPath("a/b")
        val back = OgPath("c/d")
        front.appendPath(back)
        assertEquals("a/b/c/d", front.asString())

        val other = OgPath("x/y")
        val target = OgPath("/z")
        target.prependPath(other)
        assertEquals("x/y/z", target.asString())
        assertFalse(target.isAbsolute)
    }

    @Test
    fun `equals and hashCode are based on string form`() {
        val a = OgPath("/items[at0001]")
        val b = OgPath("/items[at0001]")
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
    }

    @Test
    fun `deepTwin is independent of the original`() {
        val original = OgPath("/items[at0001]")
        val twin = original.deepTwin()
        twin.appendSegment(OgPathItem("events"))
        assertEquals("/items[at0001]", original.asString())
        assertEquals("/items[at0001]/events", twin.asString())
    }

    @Test
    fun `lastObjectNodeId finds the last addressable segment`() {
        val path = OgPath("/items[at0001]/data")
        assertEquals("at0001", path.lastObjectNodeId())
    }

    @Test
    fun `isFinal is true only for single-segment paths`() {
        assertTrue(OgPath("items").isFinal)
        assertFalse(OgPath("items/data").isFinal)
    }

    @Test
    fun `matches compares leading segments`() {
        val path = OgPath("/items[at0001]/data[at0002]")
        assertTrue(path.matches("/items[at0001]"))
        assertFalse(path.matches("/items[at0099]"))
    }
}
