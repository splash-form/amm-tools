package objectGraph

import org.splashform.ammUtils.objectGraph.OgPath
import org.splashform.ammUtils.objectGraph.OgPathParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OgPathParserTest {

    @Test
    fun `parses the root path`() {
        val path = OgPathParser.parse("/")!!
        assertTrue(path.isRoot)
        assertEquals("/", path.asString())
    }

    @Test
    fun `parses a simple absolute path`() {
        val path = OgPathParser.parse("/items/events")!!
        assertTrue(path.isAbsolute)
        assertEquals(2, path.count)
        assertEquals("/items/events", path.asString())
    }

    @Test
    fun `parses segments with predicates`() {
        val path = OgPathParser.parse("/items[at0001]/events[1]")!!
        assertEquals("at0001", path.itemAt(0).objectId)
        assertEquals("1", path.itemAt(1).objectId)
        assertEquals("/items[at0001]/events[1]", path.asString())
    }

    @Test
    fun `parses a relative path`() {
        val path = OgPathParser.parse("items[at0001]")!!
        assertFalse(path.isAbsolute)
        assertFalse(path.isMovable)
        assertEquals("items[at0001]", path.asString())
    }

    @Test
    fun `parses a movable path`() {
        val path = OgPathParser.parse("//data[id2]")!!
        assertTrue(path.isMovable)
        assertFalse(path.isAbsolute)
        assertEquals("//data[id2]", path.asString())
    }

    @Test
    fun `round trips through makeFromString`() {
        val s = "/items[at0001]/data[at0002]/events[at0.1]"
        assertEquals(s, OgPath(s).asString())
    }

    @Test
    fun `rejects an empty string`() {
        assertNull(OgPathParser.parse(""))
    }

    @Test
    fun `rejects an uppercase-led attribute identifier`() {
        assertNull(OgPathParser.parse("/Items"))
    }

    @Test
    fun `rejects an unterminated predicate`() {
        assertNull(OgPathParser.parse("/items[at0001"))
    }

    @Test
    fun `rejects a bare movable leader`() {
        assertNull(OgPathParser.parse("//"))
    }
}
