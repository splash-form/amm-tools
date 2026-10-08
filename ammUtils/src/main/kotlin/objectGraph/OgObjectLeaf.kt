package org.splashform.ammUtils.objectGraph

/**
 * A terminal (leaf) object node in an object graph: carries no children.
 */
class OgObjectLeaf(nodeId: String) : OgItem(nodeId) {

    @Deprecated("deprecated form of node creation; all nodes should have ids")
    constructor() : this(OgDefinitions.ANONYMOUS_NODE_ID)

    override val isLeaf: Boolean = true

    /** True if this node has a proper node id, i.e. not something like "unknown" or "unknown_1". */
    override val isAddressable: Boolean
        get() = !nodeId.startsWith(OgDefinitions.ANONYMOUS_NODE_ID)
}
