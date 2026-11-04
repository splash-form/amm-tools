package org.splashform.aom2.visitor

import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject

/**
 * Tree iterator for C_OBJECT structures, recursing directly over [org.splashform.aom2.model.constraint.CComplexObject.attributes] /
 * [org.splashform.aom2.model.constraint.CAttribute.children] (rather than through the object-graph representation — see [org.splashform.aom2.model.constraint.CIterator]
 * for that style). Supplies the standard 'do all' function which performs an action on entry to
 * each node, descends, then performs an action on exit; plus variants that stop descending at a
 * 'surface' of nodes determined by a predicate.
 */
class CObjectIterator(private val target: CComplexObject) {

    private var depth = 0

    /** Do [nodeEnterAction] and [nodeExitAction] to all nodes in the structure. */
    fun doAll(nodeEnterAction: (ArchetypeConstraint, Int) -> Unit, nodeExitAction: (ArchetypeConstraint, Int) -> Unit) {
        depth = 0
        doAllNodes(target, nodeEnterAction, nodeExitAction)
    }

    /** Do [nodeAction] only to nodes at the surface, where membership is defined by [nodeIsAtSurface]. */
    fun doAtSurface(nodeAction: (ArchetypeConstraint) -> Unit, nodeIsAtSurface: (ArchetypeConstraint) -> Boolean) {
        doAtSurfaceNodes(target, nodeAction, nodeIsAtSurface)
    }

    /** Do [nodeAction] only to nodes from the top down to the surface (inclusive). */
    fun doUntilSurface(nodeAction: (ArchetypeConstraint) -> Unit, nodeIsAtSurface: (ArchetypeConstraint) -> Boolean) {
        doUntilSurfaceNodes(target, nodeAction, nodeIsAtSurface)
    }

    private fun doAllNodes(
        node: ArchetypeConstraint,
        nodeEnterAction: (ArchetypeConstraint, Int) -> Unit,
        nodeExitAction: (ArchetypeConstraint, Int) -> Unit
    ) {
        depth++
        nodeEnterAction(node, depth)
        when (node) {
            is CComplexObject -> for (attr in node.attributes) doAllNodes(attr, nodeEnterAction, nodeExitAction)
            is CAttribute -> for (child in node.children) doAllNodes(child, nodeEnterAction, nodeExitAction)
        }
        nodeExitAction(node, depth)
        depth--
    }

    private fun doAtSurfaceNodes(
        node: ArchetypeConstraint,
        nodeAction: (ArchetypeConstraint) -> Unit,
        nodeIsAtSurface: (ArchetypeConstraint) -> Boolean
    ) {
        if (nodeIsAtSurface(node)) {
            nodeAction(node)
        } else {
            when (node) {
                is CComplexObject -> for (attr in node.attributes) doAtSurfaceNodes(attr, nodeAction, nodeIsAtSurface)
                is CAttribute -> for (child in node.children) doAtSurfaceNodes(child, nodeAction, nodeIsAtSurface)
            }
        }
    }

    private fun doUntilSurfaceNodes(
        node: ArchetypeConstraint,
        nodeAction: (ArchetypeConstraint) -> Unit,
        nodeIsAtSurface: (ArchetypeConstraint) -> Boolean
    ) {
        if (nodeIsAtSurface(node)) {
            nodeAction(node)
            when (node) {
                is CComplexObject -> for (attr in node.attributes) doUntilSurfaceNodes(attr, nodeAction, nodeIsAtSurface)
                is CAttribute -> for (child in node.children) doUntilSurfaceNodes(child, nodeAction, nodeIsAtSurface)
            }
        }
    }
}