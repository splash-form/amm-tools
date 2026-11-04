package org.splashform.aom2.visitor

import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject

/**
 * Tree iterator for C_OBJECT structures that sends a [aom2.visitor.CVisitor] around the tree, dispatching
 * via each node's own [org.splashform.aom2.model.constraint.ArchetypeConstraint.enterSubtree]/
 * [org.splashform.aom2.model.constraint.ArchetypeConstraint.exitSubtree].
 *
 * Note: the Eiffel original also optionally dispatches reference-model class/property visitor
 * callbacks (`update_rm_nodes`, needing a `BMM_MODEL`); that integration is out of scope here
 * (this toolchain's `ammModel` doesn't depend on a BMM model) and is not converted.
 */
class CObjectVisitorIterator(private val target: CComplexObject, private val visitor: CVisitor) {

    private var depth = 0

    /** Do enter/exit dispatch to all nodes in the structure. */
    fun doAll() {
        depth = 0
        doAllNodes(target)
    }

    private fun doAllNodes(node: ArchetypeConstraint) {
        depth++
        node.enterSubtree(visitor, depth)
        when (node) {
            is CComplexObject -> for (attr in node.attributes) doAllNodes(attr)
            is CAttribute -> for (child in node.children) doAllNodes(child)
        }
        node.exitSubtree(visitor, depth)
        depth--
    }
}