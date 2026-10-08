package org.splashform.ammUtils.objectGraph

/**
 * An item in an object graph parse tree: either a node (an [OgAttributeNode] or [OgObjectNode],
 * which may have children) or a terminal leaf such as [OgObjectLeaf].
 */
abstract class OgItem protected constructor(nodeId: String) : OgVisitable, Comparable<OgItem> {

    init {
        require(nodeId.isNotEmpty()) { "Node_id_valid" }
    }

    /** Id of this node. */
    var nodeId: String = nodeId
        private set

    /** Key under which a parent indexes this item; uses the compressed path if one exists. */
    open val nodeKey: String
        get() = nodeId

    /** Content of this node. */
    var contentItem: OgVisitable? = null
        private set

    /** Parent node, or null if this is a root node. */
    var parent: OgNode<*>? = null
        internal set

    /** The root node of the tree containing this item. */
    val ultimateParent: OgNode<*>
        get() {
            require(!isRoot) { "not is_root" }
            var result = parent!!
            while (result.parent != null) {
                result = result.parent!!
            }
            return result
        }

    /** True if [node] is found walking up the chain of parents, including as the immediate parent. */
    fun hasParent(node: OgNode<*>): Boolean {
        var csr = parent
        while (csr != null && csr !== node) {
            csr = csr.parent
        }
        return csr === node
    }

    /** True if this node has a non-anonymous node id. */
    abstract val isAddressable: Boolean

    /** True if this is the root of the parse-tree structure. */
    val isRoot: Boolean
        get() = parent == null

    /** True if this item is a leaf object, i.e. has no children. */
    abstract val isLeaf: Boolean

    /** Set this node to root, i.e. remove its parent. */
    fun setRoot() {
        parent = null
    }

    /** Set [newNodeId] and fix up the key under which the parent (if any) indexes this item. */
    fun setNodeId(newNodeId: String) {
        require(newNodeId.isNotEmpty()) { "Node_id_valid" }
        val oldId = nodeId
        nodeId = newNodeId
        parent?.replaceNodeId(oldId, newNodeId)
    }

    fun setContent(item: OgVisitable) {
        contentItem = item
    }

    override fun enterSubtree(visitor: Any, depth: Int) {
        require(depth >= 0) { "Depth_valid" }
        contentItem?.enterSubtree(visitor, depth)
    }

    override fun exitSubtree(visitor: Any, depth: Int) {
        require(depth >= 0) { "Depth_valid" }
        contentItem?.exitSubtree(visitor, depth)
    }

    /** Compares based on node id. */
    override fun compareTo(other: OgItem): Int = nodeId.compareTo(other.nodeId)

    /** Absolute path of this node relative to the root; may produce non-unique paths. */
    val path: OgPath
        get() = getPath(null)

    /** Absolute path of this node relative to [node]. */
    fun pathToNode(node: OgItem): OgPath = getPath(node)

    /** Absolute path of this node relative to [stopNode], or to the root if null. */
    private fun getPath(stopNode: OgItem?): OgPath {
        val chain = ArrayDeque<OgItem>()
        var csr: OgItem = this
        while (csr.parent != null && csr !== stopNode) {
            chain.addFirst(csr)
            csr = csr.parent!!
        }

        var path: OgPath? = if (csr.isRoot) OgPath.makeRoot() else null

        var i = 0
        while (i < chain.size) {
            val node = chain[i]
            if (node is OgAttributeNode) {
                val pathItem = OgPathItem(node.nodeId)
                val diffPath = node.differentialPath
                path = if (diffPath != null) {
                    (path?.also { it.appendPath(diffPath.deepTwin()) } ?: diffPath.deepTwin())
                        .also { it.appendSegment(pathItem) }
                } else if (path != null) {
                    path.also { it.appendSegment(pathItem) }
                } else {
                    OgPath.makeAbsolute(pathItem)
                }
                i++
                if (i < chain.size) {
                    val objNode = chain[i]
                    if (objNode.isAddressable) {
                        pathItem.setObjectId(objNode.nodeId)
                    }
                    i++
                }
            } else {
                i++
            }
        }
        return path ?: error("Failed to compute path for node '$nodeId'")
    }
}
