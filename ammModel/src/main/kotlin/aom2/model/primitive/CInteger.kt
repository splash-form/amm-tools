package org.splashform.aom2.model.primitive

import org.splashform.aom2.model.constraint.CVisitor
import org.splashform.aom2.model.terminology.Adl2TermCodeTools

/**
 * Constrainer type for instances of INTEGER.
 */
class CInteger private constructor(
    nodeId: String
) : COrdered<Int>(nodeId) {

    companion object {
        /** Make a default version with a node identifier - normally used to constrain just the type. */
        fun makeIdentifiedDefault(nodeId: String): CInteger {
            require(Adl2TermCodeTools.isValidIdCode(nodeId)) { "Object_id_valid" }
            return CInteger(nodeId)
        }

        fun makeValue(value: Int): CInteger = CInteger(Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { it.addValue(value) }

        fun makeValueList(values: List<Int>): CInteger {
            require(values.isNotEmpty()) { "Values_valid" }
            return CInteger(Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { c -> values.forEach { c.addValue(it) } }
        }

        fun makeInterval(interval: ValueInterval<Int>): CInteger =
            CInteger(Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { it.addInterval(interval) }
    }

    /** Make an unconstrained integer (any value allowed - only the type is constrained). */
    constructor() : this(Adl2TermCodeTools.PRIMITIVE_NODE_ID)

    override fun deepCopy(): CInteger = CInteger().also { it -> copyStateTo(it) }

    override fun enterSubtree(visitor: CVisitor, depth: Int) {
        super.enterSubtree(visitor, depth)
        visitor.startCInteger(this, depth)
    }

    override fun exitSubtree(visitor: CVisitor, depth: Int) {
        super.exitSubtree(visitor, depth)
        visitor.endCInteger(this, depth)
    }
}
