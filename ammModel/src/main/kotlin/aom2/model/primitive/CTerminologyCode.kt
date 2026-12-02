package org.splashform.aom2.model.primitive

import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.visitor.CVisitor
import org.splashform.aom2.model.terminology.Adl2TermCodeTools

/**
 * Constrainer type for instances of TERMINOLOGY_CODE. [constraint] can contain:
 *  - a single at-code, or
 *  - a single ac-code, representing a value-set defined in the archetype terminology.
 *
 * If there is an assumed value for the ac-code case, [assumedValue] contains a single at-code,
 * which must come from the value set defined for the ac-code.
 */
class CTerminologyCode private constructor(nodeId: String) : CPrimitiveObject(nodeId) {

    companion object {
        fun makeIdentifiedDefault(nodeId: String): CTerminologyCode {
            require(Adl2TermCodeTools.isValidIdCode(nodeId)) { "Object_id_valid" }
            return CTerminologyCode(nodeId)
        }

        fun make(code: String): CTerminologyCode =
            CTerminologyCode(Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { it.constraint = code }
    }

    /** Make with no constraint (any value allowed - only the type is constrained). */
    constructor() : this(Adl2TermCodeTools.PRIMITIVE_NODE_ID)

    /** Single at- or ac-code. */
    var constraint: String = ""

    /**
     * Constraint status of this terminology constraint. If null: in a top-level archetype,
     * equivalent to required; in a specialised (source) archetype, the meaning is to inherit
     * the value from the corresponding node in the parent.
     */
    var constraintStatus: ConstraintStatus? = null

    /** Expansion of [constraint] if it carries an ac-code; populated by terminology processing. */
    val valueSetTerms: MutableList<String> = mutableListOf()

    var assumedValue: String? = null

    override val hasAssumedValue: Boolean
        get() = assumedValue != null

    /**
     * The default value, an at-code of the value set of [constraint] (an ac-code); checked once
     * the value sets are expanded (validation of the flat form), not when set.
     */
    var defaultValue: String? = null

    override val defaultValueText: String?
        get() = defaultValue

    /** Effective value or value set of [constraint]: either the expansion of an ac-code, or a direct at-code. */
    val valueSetExpanded: List<String>
        get() = if (isConstraintValueSet) valueSetTerms else if (anyAllowed) emptyList() else listOf(constraint)

    override val anyAllowed: Boolean
        get() = constraint.isEmpty()

    val isSingleValue: Boolean
        get() = isConstraintValueCode

    /** True if [constraint] is a single value code, i.e. not a value set. */
    val isConstraintValueCode: Boolean
        get() = Adl2TermCodeTools.isValueCode(constraint)

    /** True if [constraint] is a value set. */
    val isConstraintValueSet: Boolean
        get() = Adl2TermCodeTools.isValueSetCode(constraint)

    /** [constraintStatus], else that of the attribute this constraint is on, else required. */
    val effectiveConstraintStatus: ConstraintStatus
        get() = constraintStatus ?: parent?.constraintStatus ?: ConstraintStatus.REQUIRED

    /** True if [value], an at-code, is one of the allowed codes in the value set(s) of this constraint. */
    fun validValue(value: String): Boolean =
        anyAllowed || (Adl2TermCodeTools.isValidValueCode(value) && valueSetExpanded.contains(value))

    /**
     * True if [value] is valid to be set as an assumed value for this object: true if
     * [constraint] is an ac-code and [value] is an at-code (not checked against
     * [valueSetExpanded], since it may not be constructed yet).
     */
    fun validAssumedValue(value: String): Boolean =
        Adl2TermCodeTools.isValidValueSetCode(constraint) || Adl2TermCodeTools.isValidValueCode(value)

    override fun cValueConformsTo(other: CPrimitiveObject): Boolean = other is CTerminologyCode && cValueConformsTo(other)

    override fun cValueCongruentTo(other: CPrimitiveObject): Boolean = other is CTerminologyCode && cValueCongruentTo(other)

    fun cValueConformsTo(other: CTerminologyCode): Boolean {
        if (other.anyAllowed) return true
        if (effectiveConstraintStatus.ordinal > other.effectiveConstraintStatus.ordinal) return false
        return when {
            Adl2TermCodeTools.isValidValueSetCode(constraint) && Adl2TermCodeTools.isValidValueSetCode(other.constraint) &&
                Adl2TermCodeTools.codesConformant(constraint, other.constraint) -> {
                val otherVset = other.valueSetExpanded
                otherVset.isEmpty() || valueSetExpanded.all { otherVset.contains(it) }
            }
            Adl2TermCodeTools.isValidValueCode(constraint) && Adl2TermCodeTools.isValidValueSetCode(other.constraint) -> {
                val otherVset = other.valueSetExpanded
                otherVset.isEmpty() || otherVset.contains(constraint)
            }
            else -> Adl2TermCodeTools.codesConformant(constraint, other.constraint)
        }
    }

    fun cValueCongruentTo(other: CTerminologyCode): Boolean =
        if (Adl2TermCodeTools.isValidValueSetCode(constraint) && Adl2TermCodeTools.isValidValueSetCode(other.constraint)) {
            val thisVset = valueSetExpanded
            val otherVset = other.valueSetExpanded
            constraint == other.constraint && thisVset.size == otherVset.size && thisVset.all { otherVset.contains(it) }
        } else {
            constraint == other.constraint
        }

    override fun deepCopy(): CTerminologyCode = CTerminologyCode().also { it -> copyStateTo(it) }

    override fun copyStateTo(target: ArchetypeConstraint) {
        super.copyStateTo(target)
        target as CTerminologyCode
        target.constraint = constraint
        target.constraintStatus = constraintStatus
        target.valueSetTerms.addAll(valueSetTerms)
        target.assumedValue = assumedValue
        target.defaultValue = defaultValue
    }

    fun setValueSetTerms(terms: List<String>) {
        valueSetTerms.clear()
        valueSetTerms.addAll(terms)
    }

    /** True if this constraint object knows about [valueCode]. */
    fun hasValueCode(valueCode: String): Boolean = constraint == valueCode || assumedValue == valueCode || defaultValue == valueCode

    internal fun replaceCode(oldCode: String, newCode: String) {
        require(hasValueCode(oldCode))
        if (constraint == oldCode) constraint = newCode
        if (assumedValue == oldCode) assumedValue = newCode
        if (defaultValue == oldCode) defaultValue = newCode
    }

    override fun asString(): String = buildString {
        append('[').append(constraint)
        assumedValue?.let { it -> append("; ").append(it) }
        defaultValue?.let { it -> append("; = ").append(it) }
        append(']')
    }

    /** Output with "local::" prepended to [valueSetExpanded]. */
    fun asExpandedString(localTerminologyId: String = "local"): String = buildString {
        append('[').append(localTerminologyId).append("::")
        if (!isConstraintValueSet) {
            append(constraint)
        } else {
            append(valueSetExpanded.joinToString(", "))
        }
        assumedValue?.let { append("; ").append(it) }
        defaultValue?.let { append("; = ").append(it) }
        append(']')
    }

    override fun enterSubtree(visitor: CVisitor, depth: Int) {
        super.enterSubtree(visitor, depth)
        visitor.startCTerminologyCode(this, depth)
    }

    override fun exitSubtree(visitor: CVisitor, depth: Int) {
        super.exitSubtree(visitor, depth)
        visitor.endCTerminologyCode(this, depth)
    }
}
