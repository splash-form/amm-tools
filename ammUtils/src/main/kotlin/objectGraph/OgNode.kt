package org.splashform.ammUtils.objectGraph

/**
 * Abstract node in an object graph that may hold children of type [T], keyed by node key
 * (or compressed path) and also tracked in order of insertion (i.e. order of original parsing).
 *
 * The original Eiffel `OG_OBJECT_NODE` inherits both `OG_OBJECT` and `OG_NODE`; since Kotlin has
 * no multiple class inheritance, this conversion makes the children-management behaviour here
 * the single superclass of both [OgAttributeNode] and [OgObjectNode], and folds the (much
 * smaller) `OG_OBJECT` behaviour directly into the two concrete "object" classes.
 */
abstract class OgNode<T : OgItem> protected constructor(nodeId: String) : OgItem(nodeId), Iterable<T> {

    private val childrenById: LinkedHashMap<String, T> = LinkedHashMap()
    private val childrenOrdered: MutableList<T> = mutableListOf()

    override fun iterator(): Iterator<T> = childrenOrdered.iterator()

    /** All children, in order of insertion. */
    val allChildren: List<T>
        get() = childrenOrdered.toList()

    fun childWithId(nodeKey: String): T {
        require(hasChildWithId(nodeKey)) { "has_child_with_id($nodeKey)" }
        return childrenById.getValue(nodeKey)
    }

    val childCount: Int
        get() = childrenOrdered.size

    override val isLeaf: Boolean
        get() = childrenById.isEmpty()

    val hasChildren: Boolean
        get() = childrenOrdered.isNotEmpty()

    fun hasChildWithId(nodeKey: String): Boolean {
        require(nodeKey.isNotEmpty()) { "Valid_node_id" }
        return childrenById.containsKey(nodeKey)
    }

    fun hasChild(node: T): Boolean = childrenOrdered.contains(node)

    open fun validChildForInsertion(node: T): Boolean =
        !hasChild(node) && !hasChildWithId(node.nodeKey)

    /** Put a new child node at the end of the list. */
    open fun putChild(node: T) {
        require(validChildForInsertion(node)) { "Node_exists" }
        childrenById[node.nodeKey] = node
        node.parent = this
        childrenOrdered.add(node)
    }

    /** Insert a new child node before another node in the list. */
    open fun putChildLeft(node: T, beforeNode: T) {
        require(validChildForInsertion(node)) { "Node_valid" }
        require(hasChild(beforeNode)) { "Before_node_valid" }
        childrenById[node.nodeKey] = node
        node.parent = this
        childrenOrdered.add(childrenOrdered.indexOf(beforeNode), node)
    }

    /** Insert a new child node after another node in the list. */
    open fun putChildRight(node: T, afterNode: T) {
        require(validChildForInsertion(node)) { "Node_valid" }
        require(hasChild(afterNode)) { "After_node_valid" }
        childrenById[node.nodeKey] = node
        node.parent = this
        childrenOrdered.add(childrenOrdered.indexOf(afterNode) + 1, node)
    }

    /** Replace the node with id [oldId] by [node]. */
    fun replaceChildById(node: T, oldId: String) {
        require(!hasChild(node)) { "Node_valid" }
        require(hasChildWithId(oldId)) { "Old_id_valid" }
        val oldNode = childrenById.getValue(oldId)
        childrenOrdered[childrenOrdered.indexOf(oldNode)] = node
        childrenById.remove(oldId)
        childrenById[node.nodeId] = node
        node.parent = this
    }

    fun removeChild(node: T) {
        require(hasChild(node)) { "Node_exists" }
        childrenOrdered.removeAll { it === node }
        childrenById.remove(node.nodeKey)
        node.setRoot()
    }

    fun removeChildById(nodeKey: String) {
        require(hasChildWithId(nodeKey)) { "Node_exists" }
        removeChild(childWithId(nodeKey))
    }

    fun removeAllChildren() {
        childrenById.clear()
        childrenOrdered.clear()
    }

    /**
     * Rename the key under which a child is indexed; this makes an object indexed by a new
     * node id that it doesn't itself carry (used when a differential path changes).
     */
    internal fun replaceNodeId(oldKey: String, newKey: String) {
        require(oldKey != newKey) { "Keys_different" }
        val node = childrenById.remove(oldKey) ?: return
        childrenById[newKey] = node
    }

    /**
     * Escape hatches for code (e.g. [OgAttributeNode.setDifferentialPathToHere]) that walks a
     * chain of alternating [OgAttributeNode]/[OgObjectNode] ancestors generically, mirroring
     * the dynamic binding Eiffel's `like child_type` gives `put_child`/`remove_child` there.
     */
    @Suppress("UNCHECKED_CAST")
    internal fun removeChildUnchecked(node: OgItem) = removeChild(node as T)

    @Suppress("UNCHECKED_CAST")
    internal fun putChildUnchecked(node: OgItem) = putChild(node as T)
}
