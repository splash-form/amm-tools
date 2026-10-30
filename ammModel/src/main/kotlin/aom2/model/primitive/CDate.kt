package org.splashform.aom2.model.primitive

import org.splashform.aom2.model.constraint.CVisitor
import org.splashform.aom2.model.terminology.Adl2TermCodeTools

/**
 * Constrainer type for instances of DATE. If constrained by a pattern, valid values are based
 * on an ISO8601-based pattern like "yyyy-mm-XX" (day not allowed), "yyyy-mm-??" (day optional).
 */
class CDate private constructor(nodeId: String) : CTemporal(nodeId) {

    companion object {
        fun makeIdentifiedDefault(nodeId: String): CDate {
            requireValidIdCode(nodeId)
            return CDate(nodeId)
        }

        fun makeFromPattern(pattern: String): CDate =
            CDate(Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { it.setPattern(pattern) }
    }

    /** Make with no constraint (any value allowed - only the type is constrained). */
    constructor() : this(Adl2TermCodeTools.PRIMITIVE_NODE_ID)

    override fun deepCopy(): CDate = CDate().also { it -> copyStateTo(it) }

    override fun enterSubtree(visitor: CVisitor, depth: Int) {
        super.enterSubtree(visitor, depth)
        visitor.startCDate(this, depth)
    }

    override fun exitSubtree(visitor: CVisitor, depth: Int) {
        super.exitSubtree(visitor, depth)
        visitor.endCDate(this, depth)
    }
}
