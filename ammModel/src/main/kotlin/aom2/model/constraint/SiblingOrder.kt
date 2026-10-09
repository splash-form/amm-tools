package org.splashform.ammModel.aom2.model.constraint

/**
 * Represents the order of a node with respect to sibling nodes of the same (ordered) parent.
 */
class SiblingOrder(siblingNodeId: String, isBefore: Boolean = true) {

    companion object {
        /** Indicate the node is before another node. */
        fun makeBefore(siblingNodeId: String): SiblingOrder = SiblingOrder(siblingNodeId, true)

        /** Indicate the node is after another node. */
        fun makeAfter(siblingNodeId: String): SiblingOrder = SiblingOrder(siblingNodeId, false)
    }

    init {
        require(siblingNodeId.isNotEmpty()) { "Sibling_node_id_valid" }
    }

    val siblingNodeId: String = siblingNodeId

    val isBefore: Boolean = isBefore

    val isAfter: Boolean
        get() = !isBefore

    fun asString(): String = "${if (isBefore) "before" else "after"} [$siblingNodeId]"

    override fun equals(other: Any?): Boolean =
        other is SiblingOrder && siblingNodeId == other.siblingNodeId && isBefore == other.isBefore

    override fun hashCode(): Int = siblingNodeId.hashCode() * 31 + isBefore.hashCode()

    override fun toString(): String = asString()
}
