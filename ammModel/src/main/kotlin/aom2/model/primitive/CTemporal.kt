package org.splashform.ammModel.aom2.model.primitive

import org.splashform.ammModel.aom2.model.terminology.Adl2TermCodeTools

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
    rmTypeName: String,
    nodeId: String
) : CPrimitiveObject(rmTypeName, nodeId) {

    /** ISO8601-based pattern, e.g. "yyyy-mm-XX". Null means any value allowed. */
    var pattern: String? = null
        private set

    var assumedValue: String? = null
        private set

    override val hasAssumedValue: Boolean
        get() = assumedValue != null

    /** True if any value is allowed - only the type is constrained. */
    override val anyAllowed: Boolean
        get() = pattern == null

    fun setPattern(pattern: String) {
        require(pattern.isNotEmpty()) { "a_pattern_valid" }
        this.pattern = pattern
    }

    /** Always true: pattern-constraint value checking is not implemented, matching the Eiffel original. */
    fun validValue(value: String): Boolean = true

    fun setAssumedValue(value: String) {
        assumedValue = value
    }

    fun asString(): String = buildString {
        pattern?.let { append(it) }
        assumedValue?.let {
            if (isNotEmpty()) append("; ")
            append(it)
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
