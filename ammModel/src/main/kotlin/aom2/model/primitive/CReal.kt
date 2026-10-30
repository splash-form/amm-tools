package org.splashform.aom2.model.primitive

import org.splashform.aom2.model.constraint.CVisitor
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import java.math.BigDecimal

/**
 * Constrainer type for instances of REAL.
 */
class CReal private constructor(
    nodeId: String
) : COrdered<BigDecimal>(nodeId) {

    companion object {
        fun makeIdentifiedDefault(nodeId: String): CReal {
            require(Adl2TermCodeTools.isValidIdCode(nodeId)) { "Object_id_valid" }
            return CReal(nodeId)
        }

        fun makeValue(value: BigDecimal): CReal = CReal(Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { it.addValue(value) }

        fun makeValueList(values: List<BigDecimal>): CReal {
            require(values.isNotEmpty()) { "Values_valid" }
            return CReal(Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { c -> values.forEach { c.addValue(it) } }
        }

        fun makeInterval(interval: ValueInterval<BigDecimal>): CReal =
            CReal(Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { it.addInterval(interval) }
    }

    /** Make an unconstrained real (any value allowed - only the type is constrained). */
    constructor() : this(Adl2TermCodeTools.PRIMITIVE_NODE_ID)

    override fun deepCopy(): CReal = CReal().also { it -> copyStateTo(it) }

    override fun enterSubtree(visitor: CVisitor, depth: Int) {
        super.enterSubtree(visitor, depth)
        visitor.startCReal(this, depth)
    }

    override fun exitSubtree(visitor: CVisitor, depth: Int) {
        super.exitSubtree(visitor, depth)
        visitor.endCReal(this, depth)
    }
}
