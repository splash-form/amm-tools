package org.splashform.aom2.model.constraint

import org.splashform.aom2.visitor.CVisitor
import org.splashform.ammUtils.objectGraph.OgItem
import org.splashform.ammUtils.objectGraph.OgObjectLeaf

/**
 * ADL leaf object nodes that have an assumed value defined.
 */
abstract class CLeafObject protected constructor() : CDefinedObject() {

    override fun enterSubtree(visitor: CVisitor, depth: Int) {
        visitor.startCLeafObject(this, depth)
    }

    override fun exitSubtree(visitor: CVisitor, depth: Int) {
        visitor.endCLeafObject(this, depth)
    }

    @Suppress("DEPRECATION")
    override fun createDefaultRepresentation(): OgItem = OgObjectLeaf()
}
