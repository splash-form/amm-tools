package org.splashform.ammModel.aom2.model.primitive

/**
 * A closed interval over a comparable type, with inclusive bounds. Either bound may be absent
 * (open-ended). Used by [COrdered] to represent one entry of the Eiffel `C_ORDERED.constraint`
 * list (which in the original accommodates a mix of `POINT_INTERVAL`/`PROPER_INTERVAL` values).
 * Inclusive-bounds-only is sufficient for every archetype primitive constraint this toolchain
 * needs to represent in memory.
 */
data class ValueInterval<T : Comparable<T>>(val lower: T?, val upper: T?) {

    companion object {
        fun <T : Comparable<T>> point(value: T): ValueInterval<T> = ValueInterval(value, value)
    }

    init {
        require(lower != null || upper != null) { "at least one bound must be present" }
        if (lower != null && upper != null) require(lower <= upper) { "valid_order" }
    }

    val isPoint: Boolean
        get() = lower != null && lower == upper

    fun contains(value: T): Boolean = (lower == null || value >= lower) && (upper == null || value <= upper)

    /** True if [other] is contained within this interval. */
    fun contains(other: ValueInterval<T>): Boolean =
        (lower == null || (other.lower != null && other.lower >= lower)) &&
            (upper == null || (other.upper != null && other.upper <= upper))

    fun asString(): String = when {
        isPoint -> lower.toString()
        lower == null -> "..$upper"
        upper == null -> "$lower.."
        else -> "$lower..$upper"
    }

    override fun toString(): String = asString()
}
