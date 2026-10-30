package org.splashform.aom2.model.primitive

import org.splashform.aom2.model.constraint.CVisitor
import org.splashform.aom2.model.terminology.Adl2TermCodeTools

/**
 * Constrainer type for instances of TIME.
 */
class CTime private constructor(nodeId: String) : CTemporal(nodeId) {

    companion object {
        fun makeIdentifiedDefault(nodeId: String): CTime {
            requireValidIdCode(nodeId)
            return CTime(nodeId)
        }

        fun makeFromPattern(pattern: String): CTime =
            CTime(Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { it.setPattern(pattern) }
    }

    constructor() : this(Adl2TermCodeTools.PRIMITIVE_NODE_ID)

    override fun deepCopy(): CTime = CTime().also { it -> copyStateTo(it) }

    override fun enterSubtree(visitor: CVisitor, depth: Int) {
        super.enterSubtree(visitor, depth)
        visitor.startCTime(this, depth)
    }

    override fun exitSubtree(visitor: CVisitor, depth: Int) {
        super.exitSubtree(visitor, depth)
        visitor.endCTime(this, depth)
    }
}
