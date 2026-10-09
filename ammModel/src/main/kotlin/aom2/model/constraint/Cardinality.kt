package org.splashform.ammModel.aom2.model.constraint

import org.splashform.ammModel.aom2.model.archetype.MultiplicityInterval

/**
 * Cardinality representation in an ADL parse tree: an interval plus ordering/uniqueness flags.
 */
class Cardinality(
    interval: MultiplicityInterval,
    isOrdered: Boolean = true,
    isUnique: Boolean = false
) {
    companion object {
        private const val SUBSECTION_DELIMITER = ';'
        private const val UNIQUE_MARKER = "unique"
        private const val ORDERED_MARKER = "ordered"
        private const val UNORDERED_MARKER = "unordered"

        /** Make from a string of the form "n..m; ordered; unique", where the ';' section(s) are optional. */
        fun makeFromString(s: String): Cardinality {
            val delimPos = s.indexOf(SUBSECTION_DELIMITER)
            val interval = if (delimPos >= 0) {
                MultiplicityInterval.makeFromString(s.substring(0, delimPos))
            } else {
                MultiplicityInterval.makeFromString(s)
            }
            var isOrdered = true
            var isUnique = false
            if (delimPos >= 0) {
                when {
                    s.contains(UNORDERED_MARKER) -> isOrdered = false
                    s.contains(ORDERED_MARKER) -> isOrdered = true
                }
                if (s.contains(UNIQUE_MARKER)) isUnique = true
            }
            return Cardinality(interval, isOrdered, isUnique)
        }
    }

    var interval: MultiplicityInterval = interval
        private set

    /** Default status is: ordered, not unique, i.e. a list. */
    var isOrdered: Boolean = isOrdered
        private set

    var isUnique: Boolean = isUnique
        private set

    val upper: Int get() = interval.upper
    val lower: Int get() = interval.lower
    val upperUnbounded: Boolean get() = interval.upperUnbounded

    val isList: Boolean get() = isOrdered && !isUnique
    val isSet: Boolean get() = !isOrdered && isUnique
    val isBag: Boolean get() = !isOrdered && !isUnique

    /** True if this interval imposes no constraints, i.e. is set to 0..*. */
    val isOpen: Boolean get() = interval.isOpen

    /** True if upper limit is greater than one, including unbounded. */
    val isMultiple: Boolean get() = interval.isMultiple

    fun setUnordered() {
        isOrdered = false
    }

    fun setUnique() {
        isUnique = true
    }

    /** True if this cardinality contains [other]. */
    fun contains(other: Cardinality): Boolean = interval.contains(other.interval)

    /** Output as a string, excluding default items. */
    fun asString(): String = buildString {
        append(interval.lower)
        if (interval.upperUnbounded) {
            append("..*")
        } else if (!interval.isPoint) {
            append("..").append(interval.upper)
        }
        if (isOrdered) append("; ordered") else append("; unordered")
        if (isUnique) append("; unique")
    }

    override fun equals(other: Any?): Boolean =
        other is Cardinality && interval == other.interval && isOrdered == other.isOrdered && isUnique == other.isUnique

    override fun hashCode(): Int = interval.hashCode() * 31 + isOrdered.hashCode() * 31 + isUnique.hashCode()

    override fun toString(): String = asString()
}
