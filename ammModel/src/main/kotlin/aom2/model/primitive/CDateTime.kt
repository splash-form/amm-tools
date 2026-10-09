package org.splashform.ammModel.aom2.model.primitive

import org.splashform.ammModel.aom2.model.constraint.CVisitor
import org.splashform.ammModel.aom2.model.terminology.Adl2TermCodeTools

/**
 * Constrainer type for instances of DATE_TIME.
 */
class CDateTime private constructor(nodeId: String) : CTemporal("Date_time", nodeId) {

    companion object {
        fun makeIdentifiedDefault(nodeId: String): CDateTime {
            requireValidIdCode(nodeId)
            return CDateTime(nodeId)
        }

        fun makeFromPattern(pattern: String): CDateTime =
            CDateTime(Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { it.setPattern(pattern) }
    }

    constructor() : this(Adl2TermCodeTools.PRIMITIVE_NODE_ID)

    override fun enterSubtree(visitor: CVisitor, depth: Int) {
        super.enterSubtree(visitor, depth)
        visitor.startCDateTime(this, depth)
    }

    override fun exitSubtree(visitor: CVisitor, depth: Int) {
        super.exitSubtree(visitor, depth)
        visitor.endCDateTime(this, depth)
    }
}
