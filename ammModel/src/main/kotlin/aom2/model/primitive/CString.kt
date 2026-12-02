package org.splashform.aom2.model.primitive

import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.visitor.CVisitor
import org.splashform.aom2.model.terminology.Adl2TermCodeTools

/**
 * Constrainer type for instances of STRING, in the form of a list of strings, where each
 * string can be:
 *  - a normal string, e.g. 'abcdef'
 *  - a regex string using `/` delimiters, e.g. '/[0-9]+/'
 */
class CString private constructor(nodeId: String) : CPrimitiveObject(nodeId) {

    companion object {
        const val REGEX_ANY_STRING: String = "/.*/"
        private const val REGEX_DELIMITER: Char = '/'

        fun makeIdentifiedDefault(nodeId: String): CString {
            require(Adl2TermCodeTools.isValidIdCode(nodeId)) { "Object_id_valid" }
            return CString(nodeId)
        }

        fun makeValue(value: String): CString = CString(Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { it.addString(value) }

        fun makeValueList(values: List<String>): CString {
            require(values.isNotEmpty()) { "not list.is_empty" }
            return CString(Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { c -> values.forEach { c.addString(it) } }
        }

        /** Make using an open regex, i.e. ".*" enclosed in "/". */
        fun makeRegexAny(): CString = makeValue(REGEX_ANY_STRING)

        /** True if [str] is a regular expression, i.e. starts and ends with '/'. */
        fun isRegexString(str: String): Boolean =
            str.length >= 2 && str.first() == REGEX_DELIMITER && str.last() == REGEX_DELIMITER
    }

    /** Make an unconstrained string (any value allowed - only the type is constrained). */
    constructor() : this(Adl2TermCodeTools.PRIMITIVE_NODE_ID)

    /** Each entry is either a literal string or a `/regex/`. */
    val values: MutableList<String> = mutableListOf()

    var assumedValue: String? = null
        private set

    override val hasAssumedValue: Boolean
        get() = assumedValue != null

    /** The default value; to be a [validValue], which [setDefaultValue] does not check (the builder reports it). */
    var defaultValue: String? = null
        private set

    override val defaultValueText: String?
        get() = defaultValue?.let { it -> "\"$it\"" }

    /** True if any value is allowed, i.e. no constraint, or a single "matches anything" regex. */
    override val anyAllowed: Boolean
        get() = values.isEmpty() || (values.size == 1 && values.first() == REGEX_ANY_STRING)

    val isSingleValue: Boolean
        get() = values.size == 1

    val singleValue: String
        get() = values.first()

    /** The regex value (minus enclosing `/`) if this is a single regex constraint, else null. */
    val constraintRegex: String?
        get() = singleValue.takeIf { isSingleValue && isRegexString(it) }?.let { it.substring(1, it.length - 1) }

    /** True if this constraint is a single regex matching anything, i.e. "match any" (REGEX_ANY_STRING). */
    val isMatchesAnyRegex: Boolean
        get() = constraintRegex == ".*"

    fun validValue(value: String): Boolean {
        if (anyAllowed) return true
        return values.any { v ->
            if (isRegexString(v)) {
                runCatching { Regex(v.substring(1, v.length - 1), RegexOption.IGNORE_CASE).matches(value) }.getOrDefault(false)
            } else {
                v == value
            }
        }
    }

    override fun cValueConformsTo(other: CPrimitiveObject): Boolean = other is CString && cValueConformsTo(other)

    override fun cValueCongruentTo(other: CPrimitiveObject): Boolean = other is CString && cValueCongruentTo(other)

    fun cValueConformsTo(other: CString): Boolean =
        other.anyAllowed || (values.size < other.values.size && values.all { other.values.contains(it) })

    fun cValueCongruentTo(other: CString): Boolean =
        values.size == other.values.size && values.withIndex().all { (i, v) -> other.values[i] == v }

    override fun deepCopy(): CString = CString().also { it -> copyStateTo(it) }

    override fun copyStateTo(target: ArchetypeConstraint) {
        super.copyStateTo(target)
        target as CString
        target.values.addAll(values)
        target.assumedValue = assumedValue
        target.defaultValue = defaultValue
    }

    fun addString(str: String) {
        values.add(str)
    }

    fun setAssumedValue(value: String) {
        require(validValue(value)) { "valid_assumed_value" }
        assumedValue = value
    }

    fun setDefaultValue(value: String?) {
        defaultValue = value
    }

    fun constraintAsString(): String = values.joinToString(", ") { if (isRegexString(it)) it else "\"$it\"" }

    override fun asString(): String = buildString {
        append(constraintAsString())
        assumedValue?.let { av ->
            append("; ")
            if (!isRegexString(av)) append('"')
            append(av)
            if (!isRegexString(av)) append('"')
        }
        defaultValueText?.let { append("; = ").append(it) }
    }

    override fun enterSubtree(visitor: CVisitor, depth: Int) {
        super.enterSubtree(visitor, depth)
        visitor.startCString(this, depth)
    }

    override fun exitSubtree(visitor: CVisitor, depth: Int) {
        super.exitSubtree(visitor, depth)
        visitor.endCString(this, depth)
    }
}
