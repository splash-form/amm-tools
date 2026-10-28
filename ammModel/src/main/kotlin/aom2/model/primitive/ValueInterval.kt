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

    fun asString(): String = when {
        isPoint -> lower.toString()
        else -> buildString {
            lower?.let {
                if (!lowerIncluded) append('>')
                append(it)
            }
            append("..")
            upper?.let {
                if (!upperIncluded) append('<')
                append(it)
            }
        }
    }

    override fun toString(): String = asString()
}
