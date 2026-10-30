package org.splashform.aom2.model.primitive

import org.splashform.aom2.model.constraint.CVisitor
import org.splashform.aom2.model.terminology.Adl2TermCodeTools

/**
 * Constrainer type for instances of DURATION.
 */
class CDuration private constructor(nodeId: String) : CTemporal(nodeId) {

    companion object {
        fun makeIdentifiedDefault(nodeId: String): CDuration {
            requireValidIdCode(nodeId)
            return CDuration(nodeId)
        }

        fun makeFromPattern(pattern: String): CDuration =
            CDuration(Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { it.setPattern(pattern) }
    }

    constructor() : this(Adl2TermCodeTools.PRIMITIVE_NODE_ID)

    override fun deepCopy(): CDuration = CDuration().also { it -> copyStateTo(it) }

    override fun enterSubtree(visitor: CVisitor, depth: Int) {
        super.enterSubtree(visitor, depth)
        visitor.startCDuration(this, depth)
    }

    override fun exitSubtree(visitor: CVisitor, depth: Int) {
        super.exitSubtree(visitor, depth)
        visitor.endCDuration(this, depth)
    }
}
