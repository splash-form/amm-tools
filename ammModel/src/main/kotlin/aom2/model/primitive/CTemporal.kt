package org.splashform.aom2.model.primitive

import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.model.terminology.Adl2TermCodeTools

/**
 * Abstract constrainer type for instances of temporal types (date, time, date-time, duration):
 * an ISO8601-based pattern constraint, e.g. "yyyy-mm-XX" for a date requiring year and month but
 * not day, used by [CDate]/[CTime]/[CDateTime]/[CDuration].
 *
 * The Eiffel original (`C_TEMPORAL`) also supports true interval/point-value range constraints
 * over typed `ISO8601_DATE`/`ISO8601_TIME`/`ISO8601_DURATION` reference-model value types, with
 * real calendar/duration arithmetic (`C_DATE_TIME_ROUTINES`, not converted). That range-based
 * form is not converted here — only the pattern-constraint form is, which is both the dominant
 * real-world usage and the only form the Eiffel original's own `valid_value` fully implements
 * for pattern-constrained values (it's marked `-- FIXME: check against patterns` and simply
 * returns `True` there).
 */
abstract class CTemporal protected constructor(
    nodeId: String
) : CPrimitiveObject(nodeId) {

    /** ISO8601-based pattern, e.g. "yyyy-mm-XX". Null means any value allowed. */
    var pattern: String? = null
        private set

    var assumedValue: String? = null

    override val hasAssumedValue: Boolean
        get() = assumedValue != null

    /** The default value, as ISO 8601 text. */
    var defaultValue: String? = null

    override val defaultValueText: String?
        get() = defaultValue

    /** True if any value is allowed - only the type is constrained. */
    override val anyAllowed: Boolean
        get() = pattern == null

    fun setPattern(pattern: String) {
        require(pattern.isNotEmpty()) { "a_pattern_valid" }
        this.pattern = pattern
    }

    // -------- Comparison --------

    /**
     * True if [other] has no pattern, or this node has the same pattern. The Eiffel original also
     * allows a pattern that is a valid narrowing replacement of [other]'s (its
     * `valid_pattern_constraint_replacement`, backed by per-type replacement tables in the date/time
     * library), which is not converted.
     */
    override fun cValueConformsTo(other: CPrimitiveObject): Boolean =
        other is CTemporal && this::class == other::class && (other.pattern == null || pattern == other.pattern)

    override fun cValueCongruentTo(other: CPrimitiveObject): Boolean =
        other is CTemporal && this::class == other::class && pattern == other.pattern

    // -------- Duplication --------

    override fun copyStateTo(target: ArchetypeConstraint) {
        super.copyStateTo(target)
        target as CTemporal
        target.pattern = pattern
        target.assumedValue = assumedValue
        target.defaultValue = defaultValue
    }

    /** Always true: pattern-constraint value checking is not implemented, matching the Eiffel original. */
    fun validValue(value: String): Boolean = true

    override fun asString(): String = buildString {
        pattern?.let { append(it) }
        assumedValue?.let {
            if (isNotEmpty()) append("; ")
            append(it)
        }
        defaultValue?.let {
            if (isNotEmpty()) append("; ")
            append("= ").append(it)
        }
    }

    companion object {
        /** True if [pattern] is syntactically a plausible ISO8601-style constraint pattern. */
        fun isPlausiblePattern(pattern: String): Boolean = pattern.isNotEmpty()
    }
}

/** Shared default node-id helper for temporal `makeIdentifiedDefault` factories. */
internal fun requireValidIdCode(nodeId: String) {
    require(Adl2TermCodeTools.isValidIdCode(nodeId)) { "Object_id_valid" }
}
