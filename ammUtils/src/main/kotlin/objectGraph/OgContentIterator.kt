package org.splashform.ammUtils.objectGraph

/**
 * Tree iterator for object graph structures that deploys a visitor on each node's content item.
 */
class OgContentIterator(target: OgObjectNode, private val visitor: Any) {

    private val treeIterator = OgIterator(target)

    /** Visit every node in the tree. */
    fun doAll() {
        treeIterator.doAll(::nodeEnterAction, ::nodeExitAction)
    }

    /** Visit nodes for which [isIncluded] is true, and then one more level. */
    fun doUntilSurfacePlusOne(isIncluded: (OgNode<*>) -> Boolean, dontTestRoot: Boolean) {
        treeIterator.doUntilSurfacePlusOne(
            ::nodeEnterAction,
            ::nodeExitAction,
            { item -> item is OgNode<*> && isIncluded(item) },
            dontTestRoot
        )
    }

    private fun nodeEnterAction(node: OgItem, indentLevel: Int) {
        node.enterSubtree(visitor, indentLevel)
    }

    private fun nodeExitAction(node: OgItem, indentLevel: Int) {
        node.exitSubtree(visitor, indentLevel)
    }
}
