package org.splashform.ammUtils.objectGraph

/**
 * Abstract model of any visitable object in an object graph.
 */
interface OgVisitable {

    /** Perform an action at the start of the block for this node. */
    fun enterSubtree(visitor: Any, depth: Int)

    /** Perform an action at the end of the block for this node. */
    fun exitSubtree(visitor: Any, depth: Int)
}
