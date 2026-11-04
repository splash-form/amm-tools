package org.splashform.aom2.model.primitive

/**
 * An interval over a comparable type, with either bound independently inclusive or exclusive
 * (cADL's `|>=lower..<upper|` style range syntax). Either bound may be absent (open-ended). Used
 * by [COrdered] to represent one entry of the Eiffel `C_ORDERED.constraint` list (which in the
 * original accommodates a mix of `POINT_INTERVAL`/`PROPER_INTERVAL` values).
 */
data class ValueInterval<T : Comparable<T>>(
    val lower: T?,
    val upper: T?,
    val lowerIncluded: Boolean = true,
    val upperIncluded: Boolean = true
) {

    companion object {
        fun <T : Comparable<T>> point(value: T): ValueInterval<T> = ValueInterval(value, value)
    }

    init {
        require(lower != null || upper != null) { "at least one bound must be present" }
        if (lower != null && upper != null) require(lower <= upper) { "valid_order" }
    }

    val isPoint: Boolean
        get() = lower != null && lower == upper && lowerIncluded && upperIncluded

    fun contains(value: T): Boolean =
        (lower == null || if (lowerIncluded) value >= lower else value > lower) &&
            (upper == null || if (upperIncluded) value <= upper else value < upper)

    /** True if [other] is contained within this interval, accounting for each bound's inclusivity. */
    fun contains(other: ValueInterval<T>): Boolean {
        val lowerOk = lower == null || (other.lower != null &&
            (other.lower > lower || (other.lower == lower && (lowerIncluded || !other.lowerIncluded))))
        val upperOk = upper == null || (other.upper != null &&
            (other.upper < upper || (other.upper == upper && (upperIncluded || !other.upperIncluded))))
        return lowerOk && upperOk
    }

    /**
     * The interval in cADL syntax (without the delimiting `|`), as in the Eiffel `INTERVAL.as_string`:
     * a single value for a point interval; `>=lower` / `>lower` if there is no upper bound;
     * `<=upper` / `<upper` if there is no lower bound; otherwise `lower..upper`, with each excluded
     * bound marked by `>` or `<`.
     */
    fun asString(): String = when {
        isPoint -> lower.toString()
        upper == null -> (if (lowerIncluded) ">=" else ">") + lower
        lower == null -> (if (upperIncluded) "<=" else "<") + upper
        else -> (if (lowerIncluded) "" else ">") + lower + ".." + (if (upperIncluded) "" else "<") + upper
    }

    override fun toString(): String = asString()
}
