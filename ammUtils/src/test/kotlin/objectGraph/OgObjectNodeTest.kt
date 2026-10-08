package objectGraph

import org.splashform.ammUtils.objectGraph.OgAttributeNode
import org.splashform.ammUtils.objectGraph.OgObjectLeaf
import org.splashform.ammUtils.objectGraph.OgObjectNode
import org.splashform.ammUtils.objectGraph.OgObjectProxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Flat structure: root -> items (attribute, multiple) -> [at0001, at0002] (leaves).
 */
private fun buildFlatTree(): Pair<OgObjectNode, OgAttributeNode> {
    val root = OgObjectNode("root")
    val items = OgAttributeNode.makeMultiple("items")
    root.putChild(items)
    items.putChild(OgObjectLeaf("at0001"))
    items.putChild(OgObjectLeaf("at0002"))
    return root to items
}

class OgObjectNodeTest {

    @Test
    fun `putChild links parent and child`() {
        val root = OgObjectNode("root")
        val attr = OgAttributeNode.makeSingle("data")
        root.putChild(attr)

        assertTrue(root.hasChild(attr))
        assertEquals(root, attr.parent)
        assertFalse(root.isLeaf)
        assertEquals(1, root.childCount)
    }

    @Test
    fun `removeChild detaches the child and resets it to root`() {
        val root = OgObjectNode("root")
        val attr = OgAttributeNode.makeSingle("data")
        root.putChild(attr)

        root.removeChild(attr)
        assertFalse(root.hasChild(attr))
        assertTrue(attr.isRoot)
    }

    @Test
    fun `putChild rejects duplicate node ids under the same node`() {
        val root = OgObjectNode("root")
        root.putChild(OgAttributeNode.makeSingle("data"))
        assertFailsWith<IllegalArgumentException> {
            root.putChild(OgAttributeNode.makeSingle("data"))
        }
    }

    @Test
    fun `attribute node auto-renames duplicate object ids`() {
        val attr = OgAttributeNode.makeMultiple("items")
        val first = OgObjectLeaf("at0001")
        val second = OgObjectLeaf("at0001")

        attr.putChild(first)
        attr.putChild(second)

        assertEquals("at0001", first.nodeId)
        assertTrue(second.nodeId.startsWith("at0001"))
        assertFalse(second.nodeId == "at0001")
        assertEquals(2, attr.childCount)
    }

    @Test
    fun `path of a leaf under a multiple attribute carries its id as a predicate`() {
        val (_, items) = buildFlatTree()
        val leaf = items.childWithId("at0001")
        assertEquals("/items[at0001]", leaf.path.asString())
    }

    @Test
    fun `an addressable intermediate object becomes a predicate on its containing attribute`() {
        // Path segments in this model are named after ATTRIBUTES, not objects: an intermediate
        // object node's own id (when addressable) is folded into the predicate of the
        // attribute that contains it, rather than appearing as its own path segment.
        val root = OgObjectNode("root")
        val data = OgAttributeNode.makeSingle("data")
        root.putChild(data)
        val mid = OgObjectNode("mid")
        data.putChild(mid)
        val items = OgAttributeNode.makeMultiple("items")
        mid.putChild(items)
        val leaf = OgObjectLeaf("at0001")
        items.putChild(leaf)

        assertEquals("/data[mid]/items[at0001]", leaf.path.asString())
    }

    @Test
    fun `objectNodesAtPath and hasPath resolve through the tree`() {
        val (root, _) = buildFlatTree()

        assertTrue(root.hasPath("/items[at0001]"))
        assertFalse(root.hasPath("/items[at0099]"))

        val found = root.objectNodesAtPath("/items[at0002]")
        assertEquals(1, found.size)
        assertEquals("at0002", found.first().nodeId)
    }

    @Test
    fun `hasAttributePath and hasObjectPath distinguish node kinds`() {
        val (root, _) = buildFlatTree()

        assertTrue(root.hasAttributePath("/items"))
        assertTrue(root.hasObjectPath("/items[at0001]"))
        assertFalse(root.hasObjectPath("/items[at0099]"))
    }

    @Test
    fun `pathMap covers every node below the root`() {
        val (root, _) = buildFlatTree()
        val paths = root.pathMap.keys.map { it.asString() }.toSet()

        assertEquals(setOf("/", "/items", "/items[at0001]", "/items[at0002]"), paths)
    }

    @Test
    fun `replaceAttributeName renames and re-keys the attribute`() {
        val (root, _) = buildFlatTree()
        root.replaceAttributeName("items", "values")

        assertTrue(root.hasChildWithId("values"))
        assertFalse(root.hasChildWithId("items"))
        assertEquals("values", root.childWithId("values").nodeId)
    }

    @Suppress("DEPRECATION")
    @Test
    fun `differential path compresses the effective node key and prunes orphaned ancestors`() {
        val root = OgObjectNode("root")
        val data = OgAttributeNode.makeSingle("data")
        root.putChild(data)
        val mid = OgObjectNode()
        data.putChild(mid)
        val items = OgAttributeNode.makeMultiple("items")
        mid.putChild(items)
        items.putChild(OgObjectLeaf("at0001"))

        items.setDifferentialPathToHere()

        // items has been reparented directly under root, carrying its compressed path with it.
        assertTrue(root.hasChild(items))
        assertEquals(root, items.parent)
        assertEquals("/data", items.differentialPath!!.asString())
        assertEquals("/data/items", items.nodeKey)

        // the orphaned, now-childless intermediate nodes were pruned.
        assertFalse(root.hasChildWithId("data"))
    }

    @Test
    fun `object proxy resolves its target and delegates path lookups`() {
        val root = OgObjectNode("root")
        val a = OgAttributeNode.makeSingle("a")
        root.putChild(a)
        val targetNode = OgObjectNode("target")
        a.putChild(targetNode)
        val inner = OgAttributeNode.makeSingle("inner")
        targetNode.putChild(inner)
        inner.putChild(OgObjectLeaf("leaf1"))

        val b = OgAttributeNode.makeSingle("b")
        root.putChild(b)
        val proxy = OgObjectProxy("proxyNode", "/a")
        b.putChild(proxy)

        assertEquals(targetNode, proxy.targetObject)
        assertTrue(proxy.hasObjectPath("inner"))
    }

    @Test
    fun `invalid proxy target path is rejected at construction`() {
        assertFailsWith<IllegalArgumentException> {
            OgObjectProxy("proxyNode", "not a valid path !!")
        }
    }

    @Test
    fun `targetObject is null when the path does not resolve`() {
        val root = OgObjectNode("root")
        val a = OgAttributeNode.makeSingle("a")
        root.putChild(a)
        val proxy = OgObjectProxy("p", "/nonexistent")
        a.putChild(proxy)

        assertNull(proxy.targetObject)
    }
}
