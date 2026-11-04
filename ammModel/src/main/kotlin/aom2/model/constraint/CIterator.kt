package org.splashform.aom2.model.constraint

import org.splashform.ammUtils.objectGraph.OgItem
import org.splashform.ammUtils.objectGraph.OgIterator
import org.splashform.ammUtils.objectGraph.OgObjectNode

/**
 * Generic iterator for C_xxx class structures, walking the underlying object-graph
 * representation and dispatching only to nodes whose content item is an [ArchetypeConstraint].
 * This just applies closures to constraint model nodes; to send a full [aom2.visitor.CVisitor] around, use
 * [aom2.visitor.CObjectVisitorIterator].
 */
class CIterator(target: CComplexObject) {

    private val treeIterator = OgIterator(target.representation as OgObjectNode)

    private fun asConstraint(item: OgItem): ArchetypeConstraint? = item.contentItem as? ArchetypeConstraint

    /** Do [nodeEnterAction] and [nodeExitAction] to all nodes in the structure. */
    fun doAll(nodeEnterAction: (ArchetypeConstraint, Int) -> Unit, nodeExitAction: (ArchetypeConstraint, Int) -> Unit) {
        treeIterator.doAll(
            { item, depth -> asConstraint(item)?.let { nodeEnterAction(it, depth) } },
            { item, depth -> asConstraint(item)?.let { nodeExitAction(it, depth) } }
        )
    }

    fun doAllOnEntry(nodeEnterAction: (ArchetypeConstraint, Int) -> Unit) {
        doAll(nodeEnterAction, { _, _ -> })
    }

    /** Do the enter action at the surface detected by [nodeTest]. */
    fun doAtSurface(nodeEnterAction: (ArchetypeConstraint, Int) -> Unit, nodeTest: (ArchetypeConstraint) -> Boolean) {
        treeIterator.doAtSurface(
            { item, depth -> asConstraint(item)?.let { nodeEnterAction(it, depth) } },
            { item -> asConstraint(item)?.let(nodeTest) ?: false }
        )
    }

    /** Do the enter action while [nodeTest] returns true; where false, stop processing child nodes. */
    fun doUntilSurface(nodeEnterAction: (ArchetypeConstraint, Int) -> Unit, nodeTest: (ArchetypeConstraint) -> Boolean) {
        treeIterator.doUntilSurface(
            { item, depth -> asConstraint(item)?.let { nodeEnterAction(it, depth) } },
            { item -> asConstraint(item)?.let(nodeTest) ?: false }
        )
    }

    /** Do the enter action on nodes for which [nodeTest] returns true. */
    fun doIf(nodeEnterAction: (ArchetypeConstraint, Int) -> Unit, nodeTest: (ArchetypeConstraint) -> Boolean) {
        treeIterator.doIf(
            { item, depth -> asConstraint(item)?.let { nodeEnterAction(it, depth) } },
            { item -> asConstraint(item)?.let(nodeTest) ?: false }
        )
    }
}
