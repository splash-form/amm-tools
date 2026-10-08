package org.splashform.ammUtils.objectGraph

/**
 * Attribute node in an object graph, representing either a single-valued or
 * multiple-valued (container) attribute of some model. Children are object-level items:
 * [OgObjectLeaf], [OgObjectNode], or [OgObjectProxy].
 */
class OgAttributeNode(nodeId: String, isMultiple: Boolean = false) : OgNode<OgItem>(nodeId) {

    companion object {
        /**
         * Attribute representing a single-valued attribute in some model. Thin wrapper around
         * the constructor: Eiffel's `make_single`/`make_multiple` take identical signatures
         * (just a node id), so they can't both become same-signature Kotlin constructors.
         */
        fun makeSingle(nodeId: String): OgAttributeNode = OgAttributeNode(nodeId)

        /** Attribute representing a multiple-valued (container) attribute in some model. */
        fun makeMultiple(nodeId: String): OgAttributeNode = OgAttributeNode(nodeId, isMultiple = true)
    }

    /**
     * If set, the path to this attribute (excluding its own name), allowing this attribute
     * node to stand as a 'path-compressed' replacement for a chain of object/attribute nodes.
     * Only valid in differential archetypes and templates.
     */
    var differentialPath: OgPath? = null
        private set

    val hasDifferentialPath: Boolean
        get() = differentialPath != null

    /**
     * True if this node logically represents a container attribute. Note that even if
     * [isMultiple] is false, there can be multiple children, because for constraint
     * representation these correspond to alternatives, not multiple concurrent members.
     */
    var isMultiple: Boolean = isMultiple
        private set

    val isSingle: Boolean
        get() = !isMultiple

    override val isAddressable: Boolean = true

    /** Uses the differential path if it exists. */
    override val nodeKey: String
        get() {
            val diffPath = differentialPath
            return if (diffPath != null) {
                buildString {
                    append(diffPath.asString())
                    if (!diffPath.isRoot) append(OgDefinitions.SEGMENT_SEPARATOR)
                    append(nodeId)
                }
            } else {
                nodeId
            }
        }

    /** Set [isMultiple] true (sometimes discovered after creation). */
    fun setMultiple() {
        isMultiple = true
    }

    fun proxyChildWithTargetId(nodeKey: String): OgObjectProxy {
        require(hasProxyChildWithTargetId(nodeKey)) { "Valid_node_id" }
        return allChildren.first { it is OgObjectProxy && it.targetObject?.nodeId == nodeKey } as OgObjectProxy
    }

    fun hasProxyChildWithTargetId(nodeKey: String): Boolean {
        require(nodeKey.isNotEmpty()) { "Valid_node_id" }
        return allChildren.any { it is OgObjectProxy && it.targetObject?.nodeId == nodeKey }
    }

    /** Valid OBJECT children of an attribute might not all be unique by id. */
    override fun validChildForInsertion(node: OgItem): Boolean = !hasChild(node)

    /** If the new child's id is already known among the children, generate a unique id for it. */
    override fun putChild(node: OgItem) {
        renameIfDuplicate(node)
        super.putChild(node)
    }

    override fun putChildLeft(node: OgItem, beforeNode: OgItem) {
        renameIfDuplicate(node)
        super.putChildLeft(node, beforeNode)
    }

    override fun putChildRight(node: OgItem, afterNode: OgItem) {
        renameIfDuplicate(node)
        super.putChildRight(node, afterNode)
    }

    private fun renameIfDuplicate(node: OgItem) {
        if (hasChildWithId(node.nodeId)) {
            node.setNodeId(node.nodeId + (childCount + 1))
        }
    }

    /** Set [differentialPath], re-keying this attribute's entry in its parent's children. */
    fun setDifferentialPath(path: OgPath) {
        val oldKey = nodeKey
        differentialPath = path
        parent?.replaceNodeId(oldKey, nodeKey)
    }

    /** Remove [differentialPath]. */
    fun clearDifferentialPath() {
        differentialPath = null
    }

    /** Compress the path up to the parent into [differentialPath], and reparent this node to the root. */
    fun setDifferentialPathToHere() {
        val p = parent ?: return
        differentialPath = p.path
        if (!p.isRoot) {
            reparentToRoot()
        }
    }

    /** Reparent this node to the root node, removing intervening orphaned nodes on the way. */
    private fun reparentToRoot() {
        var csr: OgNode<*> = parent ?: error("reparent_to_root requires a parent")
        csr.removeChildUnchecked(this)
        while (true) {
            val p = csr.parent ?: break
            if (!csr.hasChildren) {
                p.removeChildUnchecked(csr)
            }
            csr = p
        }
        csr.putChildUnchecked(this)
    }
}
