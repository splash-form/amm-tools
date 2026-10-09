package org.splashform.ammModel.aom2.model.constraint

import org.splashform.ammUtils.objectGraph.OgItem
import org.splashform.ammUtils.objectGraph.OgObjectProxy

/**
 * Item representing a 'use' reference in an ADL parse tree. The referenced node must be an
 * object node.
 */
class CComplexObjectProxy(
    rmTypeName: String,
    objectId: String,
    path: String
) : CComplexObject(rmTypeName, objectId) {

    init {
        require(path.isNotEmpty()) { "path_valid" }
    }

    private val objectId: String = objectId
    private val initialPath: String = path

    val hasSiblingTarget: Boolean
        get() = (representation as OgObjectProxy).hasSiblingTarget

    /** Path to the referenced node. */
    var targetPath: String = path
        private set

    /**
     * True if target occurrences are to be used as the value of occurrences in this object; by
     * the time of runtime use, the target occurrences value has to be set into this object.
     */
    val useTargetOccurrences: Boolean
        get() = occurrences == null

    /**
     * If [other] is a plain [CComplexObject] (not itself a proxy), always true: if occurrences
     * is defined on a proxy node, it is an override of the occurrences on the target, and
     * doesn't have to conform to anything except the containing attribute's cardinality.
     * However, if [other] is also a proxy, the override is of another use-node, so normal
     * occurrences conformance applies.
     */
    override fun occurrencesConformsTo(other: CObject): Boolean =
        if (other is CComplexObjectProxy) super.occurrencesConformsTo(other) else true

    /** Set the reference path, which should be a valid ADL path string. */
    fun setTargetPath(path: String) {
        targetPath = path
    }

    override fun enterSubtree(visitor: CVisitor, depth: Int) {
        visitor.startCComplexObjectProxy(this, depth)
    }

    override fun exitSubtree(visitor: CVisitor, depth: Int) {
        visitor.endCComplexObjectProxy(this, depth)
    }

    override fun createDefaultRepresentation(): OgItem = OgObjectProxy(objectId, initialPath)
}
