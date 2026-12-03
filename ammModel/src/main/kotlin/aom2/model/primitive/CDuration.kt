package org.splashform.aom2.model.primitive

import org.splashform.aom2.visitor.CVisitor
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

        private val PATTERN_REGEX: Regex = Regex("""^P([YMWD]*)(?:T([HMS]*))?$""")

        private val DURATION_REGEX: Regex =
            Regex("""^-?P(?:([0-9.]+)Y)?(?:([0-9.]+)M)?(?:([0-9.]+)W)?(?:([0-9.]+)D)?(?:T(?:([0-9.]+)H)?(?:([0-9.]+)M)?(?:([0-9.]+)S)?)?$""")

        /** The approximate length in seconds of the ISO 8601 duration [text] (a year as 365 days, a month as 30); null if not one. */
        fun approximateSeconds(text: String): Double? {
            val m = DURATION_REGEX.find(text.trim()) ?: return null
            val factors = listOf(365.0 * 86400, 30.0 * 86400, 7.0 * 86400, 86400.0, 3600.0, 60.0, 1.0)
            return (1..7).sumOf { i -> (m.groupValues[i].toDoubleOrNull() ?: 0.0) * factors[i - 1] }
        }

        /** The bounds (approximate seconds; null for none) of the interval text [range] (`P1D..P999D`, `>=PT0S`, `<P1Y`, `P1D`); null if not one. */
        private fun rangeOf(range: String): Pair<Double?, Double?>? {
            fun bound(text: String): Double? = approximateSeconds(text.trimStart('>', '<', '='))
            return when {
                range.contains("..") -> Pair(bound(range.substringBefore("..")) ?: return null, bound(range.substringAfter("..")) ?: return null)
                range.startsWith(">") -> Pair(bound(range) ?: return null, null)
                range.startsWith("<") -> Pair(null, bound(range) ?: return null)
                else -> bound(range)?.let { it -> Pair(it, it) }
            }
        }

        /**
         * True if the duration pattern [child] (e.g. `PTS`, with any interval: `PD/|P14D..P99D|`)
         * narrows [parent] (`PTMS`, `PD/|P1D..P999D|`): its date and time parts are among the
         * parent's, and its interval within the parent's, if the parent has one.
         */
        fun patternConformsTo(child: String, parent: String): Boolean {
            val childBase = child.substringBefore("/").trim()
            val parentBase = parent.substringBefore("/").trim()
            val parentRange = parent.substringAfter("/", "").replace(" ", "").trim('|')
            val childRange = child.substringAfter("/", "").replace(" ", "").trim('|')
            if (parentRange.isNotEmpty() && childRange != parentRange) {
                val p = rangeOf(parentRange) ?: return false
                val c = rangeOf(childRange) ?: return false
                if (!(p.first == null || (c.first != null && c.first!! >= p.first!!)) || !(p.second == null || (c.second != null && c.second!! <= p.second!!)))
                    return false
            }
            val c = PATTERN_REGEX.find(childBase) ?: return false
            val p = PATTERN_REGEX.find(parentBase) ?: return false
            return p.groupValues[1].toSet().containsAll(c.groupValues[1].toSet()) && p.groupValues[2].toSet().containsAll(c.groupValues[2].toSet())
        }
    }

    constructor() : this(Adl2TermCodeTools.PRIMITIVE_NODE_ID)

    override fun deepCopy(): CDuration = CDuration().also { it -> copyStateTo(it) }

    /** As [CTemporal.cValueConformsTo], plus: a pattern narrowing the other's (see [patternConformsTo]). */
    override fun cValueConformsTo(other: CPrimitiveObject): Boolean =
        super.cValueConformsTo(other) || (other is CDuration && pattern != null && other.pattern != null && patternConformsTo(pattern!!, other.pattern!!))

    override fun enterSubtree(visitor: CVisitor, depth: Int) {
        super.enterSubtree(visitor, depth)
        visitor.startCDuration(this, depth)
    }

    override fun exitSubtree(visitor: CVisitor, depth: Int) {
        super.exitSubtree(visitor, depth)
        visitor.endCDuration(this, depth)
    }
}
