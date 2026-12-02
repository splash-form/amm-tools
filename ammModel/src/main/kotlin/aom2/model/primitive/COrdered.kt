package org.splashform.aom2.model.primitive

import org.splashform.aom2.model.constraint.ArchetypeConstraint

/**
 * Abstract constrainer type for instances of comparable primitive types: a list of
 * [ValueInterval]s (accommodating a single interval, multiple intervals, a list of single
 * values, or a mix), used by [CInteger] and [CReal].
 */
abstract class COrdered<T : Comparable<T>> protected constructor(
    nodeId: String
) : CPrimitiveObject(nodeId) {

    /** Single constraint represented by this object: a list of value-or-range intervals. */
    val intervals: MutableList<ValueInterval<T>> = mutableListOf()

    var assumedValue: T? = null
        private set

    override val hasAssumedValue: Boolean
        get() = assumedValue != null

    /** The default value; to be a [validValue], which [setDefaultValue] does not check (the builder reports it). */
    var defaultValue: T? = null
        private set

    override val defaultValueText: String?
        get() = defaultValue?.toString()

    /** True if any value is allowed - only the type is constrained. */
    override val anyAllowed: Boolean
        get() = intervals.isEmpty()

    fun validValue(value: T): Boolean = anyAllowed || intervals.any { it.contains(value) }

    /** True if the constraint is a single value. */
    val isSingleValue: Boolean
        get() = intervals.size == 1 && intervals.first().isPoint

    /** Single value, if single-valued. */
    val singleValue: T
        get() {
            require(isSingleValue) { "is_single_value" }
            return intervals.first().lower!!
        }

    // -------- Comparison --------

    // CInteger and CReal are the only subtypes, so the same class means the same T
    @Suppress("UNCHECKED_CAST")
    override fun cValueConformsTo(other: CPrimitiveObject): Boolean =
        other is COrdered<*> && this::class == other::class && cValueConformsTo(other as COrdered<T>)

    @Suppress("UNCHECKED_CAST")
    override fun cValueCongruentTo(other: CPrimitiveObject): Boolean =
        other is COrdered<*> && this::class == other::class && cValueCongruentTo(other as COrdered<T>)

    /** True if this node is a strict subset of [other]. */
    fun cValueConformsTo(other: COrdered<T>): Boolean =
        other.anyAllowed || intervals.all { ivl -> other.intervals.any { it.contains(ivl) } }

    /** True if this node's value constraint is the same as [other]'s. */
    fun cValueCongruentTo(other: COrdered<T>): Boolean = intervals == other.intervals

    // -------- Duplication --------

    override fun copyStateTo(target: ArchetypeConstraint) {
        super.copyStateTo(target)
        @Suppress("UNCHECKED_CAST")
        target as COrdered<T>
        // intervals are immutable, so can be shared with the copy
        target.intervals.addAll(intervals)
        target.assumedValue = assumedValue
        target.defaultValue = defaultValue
    }

    // -------- Modification --------

    fun addValue(value: T) {
        intervals.add(ValueInterval.point(value))
    }

    fun addInterval(interval: ValueInterval<T>) {
        intervals.add(interval)
    }

    fun setAssumedValue(value: T) {
        require(validValue(value)) { "valid_assumed_value" }
        assumedValue = value
    }

    fun setDefaultValue(value: T?) {
        defaultValue = value
    }

    // -------- Output --------

    fun constraintAsString(): String = intervals.joinToString(", ") { ivl ->
        if (ivl.isPoint) ivl.asString() else "|${ivl.asString()}|"
    }

    override fun asString(): String = buildString {
        append(constraintAsString())
        assumedValue?.let { append("; ").append(it) }
        defaultValue?.let { append("; = ").append(it) }
    }
}
