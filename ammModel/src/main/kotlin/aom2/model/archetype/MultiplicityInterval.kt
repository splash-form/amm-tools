package org.splashform.aom2.model.archetype

/**
 * Integer interval used for representing cardinality, occurrences, existence etc. The lower
 * bound is always present and included; the upper bound may be unbounded (open-ended).
 */
class MultiplicityInterval(
    lower: Int,
    upper: Int = lower,
    upperUnbounded: Boolean = false
) {
    init {
        require(lower >= 0) { "Lower_valid" }
        require(upperUnbounded || lower <= upper) { "Valid_order" }
    }

    var lower: Int = lower
        private set

    var upper: Int = upper
        private set

    var upperUnbounded: Boolean = upperUnbounded

    companion object {
        private const val RANGE_MARKER = ".."
        private const val UNBOUNDED_MARKER = '*'

        /** Make an interval from [lower] to +infinity. */
        fun makeUpperUnbounded(lower: Int): MultiplicityInterval = MultiplicityInterval(lower, 0, true)

        /** Make a single-value interval, i.e. lower = upper = [value]. */
        fun makePoint(value: Int): MultiplicityInterval = MultiplicityInterval(value, value)

        /** Make an open interval from 0 to +infinity. */
        fun makeOpen(): MultiplicityInterval = MultiplicityInterval(0, 0, true)

        /** Make an interval representing optionality, i.e. 0..1. */
        fun makeOptional(): MultiplicityInterval = MultiplicityInterval(0, 1)

        /** Make an interval representing mandatoriness, i.e. 1..1. */
        fun makeMandatory(): MultiplicityInterval = makePoint(1)

        /** Make an interval representing prohibition, i.e. 0..0. */
        fun makeProhibited(): MultiplicityInterval = makePoint(0)

        /** Make from a string of the form "n..m" or just "n", where n/m are integers, or m may be '*'. */
        fun makeFromString(s: String): MultiplicityInterval {
            val str = s.replace(" ", "")
            val delimPos = str.indexOf(RANGE_MARKER)
            return when {
                delimPos >= 0 -> {
                    val lower = str.substring(0, delimPos).toInt()
                    if (str.last() == UNBOUNDED_MARKER) {
                        makeUpperUnbounded(lower)
                    } else {
                        MultiplicityInterval(lower, str.substring(delimPos + RANGE_MARKER.length).toInt())
                    }
                }
                str.firstOrNull() == UNBOUNDED_MARKER -> makeUpperUnbounded(0)
                else -> makePoint(str.toInt())
            }
        }
    }

    /** True if this interval imposes no constraints, i.e. is set to 0..*. */
    val isOpen: Boolean
        get() = lower == 0 && upperUnbounded

    /** True if this interval has an upper bound greater than 1. */
    val isMultiple: Boolean
        get() = upperUnbounded || upper > 1

    /** True if this interval expresses optionality, i.e. 0..1. */
    val isOptional: Boolean
        get() = lower == 0 && !upperUnbounded && upper == 1

    /** True if this interval expresses mandation, i.e. 1..1. */
    val isMandatory: Boolean
        get() = lower == 1 && !upperUnbounded && upper == 1

    /** True if this interval is set to 0..0. */
    val isProhibited: Boolean
        get() = lower == 0 && !upperUnbounded && upper == 0

    /** True if lower == upper (a single-value interval). */
    val isPoint: Boolean
        get() = !upperUnbounded && lower == upper

    /** An independent copy of this interval. */
    fun deepCopy(): MultiplicityInterval = MultiplicityInterval(lower, upper, upperUnbounded)

    fun setLower(newLower: Int) {
        require(newLower >= 0) { "Lower_valid" }
        lower = newLower
    }

    fun setUpper(newUpper: Int) {
        require(newUpper >= 0) { "Upper_valid" }
        upper = newUpper
        upperUnbounded = false
    }

    /** Mutate this interval into the outer interval of it and [other]. */
    fun union(other: MultiplicityInterval): MultiplicityInterval {
        val result = deepCopy()
        if (upperUnbounded || other.upperUnbounded)
            result.upperUnbounded = true
        else
            result.upper = maxOf(upper, other.upper)
        result.lower = minOf(lower, other.lower)

        return result
    }

    /** True if [a] and [b] overlap. */
    fun intersects(other: MultiplicityInterval): Boolean =
        (upperUnbounded || other.lower <= upper) && (other.upperUnbounded || lower <= other.upper)

    /** Mutate this interval into lower+other.lower .. upper+other.upper. */
    fun add(other: MultiplicityInterval) {
        if (upperUnbounded || other.upperUnbounded) {
            upperUnbounded = true
        } else {
            upper += other.upper
        }
        lower += other.lower
    }

    /** True if [other] is contained within this interval. */
    fun contains(other: MultiplicityInterval): Boolean {
        val lowerOk = other.lower >= lower
        val upperOk = upperUnbounded || (!other.upperUnbounded && other.upper <= upper)
        return lowerOk && upperOk
    }

    /** Output a UML-style string of the form "0..1", "0..*", "1..3" etc. */
    fun asString(): String = when {
        upperUnbounded -> "$lower$RANGE_MARKER$UNBOUNDED_MARKER"
        !isPoint -> "$lower$RANGE_MARKER$upper"
        else -> "$lower"
    }

    /** Output a simplified PERL regex style quantifier: 1..1 -> "", 0..1 -> "?", 0..* -> "*", else "+". */
    fun asRegexQuantifier(): String = when {
        isMandatory -> ""
        isOptional -> "?"
        lower == 0 -> "*"
        else -> "+"
    }

    /** Output a quantifier description: single_mandatory, single_optional, multiple_optional, multiple_mandatory. */
    fun asQuantifierText(): String = when {
        isMandatory -> "single_mandatory"
        isOptional -> "single_optional"
        lower == 0 -> "multiple_optional"
        else -> "multiple_mandatory"
    }

    override fun equals(other: Any?): Boolean =
        other is MultiplicityInterval && lower == other.lower && upper == other.upper && upperUnbounded == other.upperUnbounded

    override fun hashCode(): Int = lower * 31 * 31 + upper * 31 + upperUnbounded.hashCode()

    override fun toString(): String = asString()
}
