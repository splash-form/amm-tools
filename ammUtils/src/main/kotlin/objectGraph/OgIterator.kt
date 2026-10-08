package org.splashform.ammUtils.objectGraph

/**
 * Object graph tree iterator. Supplies a standard 'do all' traversal which performs an action
 * on entry to each node, descends, then performs an action on exit from each node; plus
 * variants that stop descending at a 'surface' of nodes, where membership is determined by a
 * supplied predicate.
 */
class OgIterator(private val target: OgObjectNode) {

    private var depth = 0

    /** Perform [nodeEnterAction] / [nodeExitAction] on entry to / exit from every node. */
    fun doAll(nodeEnterAction: (OgItem, Int) -> Unit, nodeExitAction: (OgItem, Int) -> Unit) {
        depth = 0
        doAllNodes(target, nodeEnterAction, nodeExitAction)
    }

    /** Perform [nodeAction] only on nodes at the surface, where membership is defined by [nodeIsAtSurface]. */
    fun doAtSurface(nodeAction: (OgItem, Int) -> Unit, nodeIsAtSurface: (OgItem) -> Boolean) {
        doAtSurfaceNodes(target, nodeAction, nodeIsAtSurface)
    }

    /** Perform [nodeAction] only on nodes from the top until the surface (inclusive). */
    fun doUntilSurface(nodeAction: (OgItem, Int) -> Unit, nodeIsIncluded: (OgItem) -> Boolean) {
        doUntilSurfaceNodes(target, nodeAction, nodeIsIncluded)
    }

    /** Perform actions on nodes from the top until the surface, and then one more node, but no further. */
    fun doUntilSurfacePlusOne(
        nodeEnterAction: (OgItem, Int) -> Unit,
        nodeExitAction: (OgItem, Int) -> Unit,
        nodeIsIncluded: (OgItem) -> Boolean,
        dontTestRoot: Boolean
    ) {
        doUntilSurfaceNodesPlusOne(target, nodeEnterAction, nodeExitAction, nodeIsIncluded, dontTestRoot)
    }

    /** Perform [nodeAction] only on nodes from the top until the surface (inclusive). */
    fun doIf(nodeAction: (OgItem, Int) -> Unit, nodeIsIncluded: (OgItem) -> Boolean) {
        doIfNodes(target, nodeAction, nodeIsIncluded)
    }

    private fun doAllNodes(
        node: OgNode<*>,
        nodeEnterAction: (OgItem, Int) -> Unit,
        nodeExitAction: (OgItem, Int) -> Unit
    ) {
        depth++
        nodeEnterAction(node, depth)
        for (child in node) {
            if (child is OgNode<*>) {
                doAllNodes(child, nodeEnterAction, nodeExitAction)
            } else {
                nodeEnterAction(child, depth + 1)
                nodeExitAction(child, depth + 1)
            }
        }
        nodeExitAction(node, depth)
        depth--
    }

    private fun doAtSurfaceNodes(
        node: OgNode<*>,
        nodeAction: (OgItem, Int) -> Unit,
        nodeIsAtSurface: (OgItem) -> Boolean
    ) {
        if (nodeIsAtSurface(node)) {
            nodeAction(node, 0)
        } else {
            for (child in node) {
                if (child is OgNode<*>) {
                    doAtSurfaceNodes(child, nodeAction, nodeIsAtSurface)
                } else if (nodeIsAtSurface(child)) {
                    nodeAction(child, 0)
                }
            }
        }
    }

    private fun doUntilSurfaceNodes(
        node: OgNode<*>,
        nodeAction: (OgItem, Int) -> Unit,
        nodeIsIncluded: (OgItem) -> Boolean
    ) {
        if (nodeIsIncluded(node)) {
            nodeAction(node, 0)
            for (child in node) {
                if (child is OgNode<*>) {
                    doUntilSurfaceNodes(child, nodeAction, nodeIsIncluded)
                } else if (nodeIsIncluded(child)) {
                    nodeAction(child, 0)
                }
            }
        }
    }

    private fun doUntilSurfaceNodesPlusOne(
        node: OgNode<*>,
        nodeEnterAction: (OgItem, Int) -> Unit,
        nodeExitAction: (OgItem, Int) -> Unit,
        nodeIsIncluded: (OgItem) -> Boolean,
        dontTestRoot: Boolean
    ) {
        nodeEnterAction(node, 0)
        if (dontTestRoot || nodeIsIncluded(node)) {
            for (child in node) {
                if (child is OgNode<*>) {
                    doUntilSurfaceNodesPlusOne(child, nodeEnterAction, nodeExitAction, nodeIsIncluded, false)
                } else {
                    nodeEnterAction(child, 0)
                    nodeExitAction(child, 0)
                }
            }
        }
        nodeExitAction(node, depth)
    }

    private fun doIfNodes(
        node: OgNode<*>,
        nodeAction: (OgItem, Int) -> Unit,
        nodeIsIncluded: (OgItem) -> Boolean
    ) {
        if (nodeIsIncluded(node)) {
            nodeAction(node, 0)
        }
        for (child in node) {
            if (child is OgNode<*>) {
                doIfNodes(child, nodeAction, nodeIsIncluded)
            } else if (nodeIsIncluded(child)) {
                nodeAction(child, 0)
            }
        }
    }
}
