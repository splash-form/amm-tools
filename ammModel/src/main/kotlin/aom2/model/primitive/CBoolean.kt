package org.splashform.aom2.model.primitive

import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.visitor.CVisitor
import org.splashform.aom2.model.terminology.Adl2TermCodeTools

/**
 * Constrainer type for instances of BOOLEAN.
 */
class CBoolean private constructor(nodeId: String) : CPrimitiveObject(nodeId) {

    companion object {
        fun makeIdentifiedDefault(nodeId: String): CBoolean {
            require(Adl2TermCodeTools.isValidIdCode(nodeId)) { "Object_id_valid" }
            return CBoolean(nodeId)
        }

        fun makeTrue(): CBoolean = CBoolean(Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { it.allowedValues.add(true) }

        fun makeFalse(): CBoolean = CBoolean(Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { it.allowedValues.add(false) }

        fun makeTrueFalse(): CBoolean =
            CBoolean(Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { it.allowedValues.addAll(listOf(false, true)) }
    }

    /** Make an unconstrained boolean (any value allowed - only the type is constrained). */
    constructor() : this(Adl2TermCodeTools.PRIMITIVE_NODE_ID)

    /** The allowed value(s): empty means any value allowed. */
    val allowedValues: MutableList<Boolean> = mutableListOf()

    var assumedValue: Boolean? = null
        private set

    override val hasAssumedValue: Boolean
        get() = assumedValue != null

    /** The default value; to be a [validValue], which [setDefaultValue] does not check (the builder reports it). */
    var defaultValue: Boolean? = null
        private set

    override val defaultValueText: String?
        get() = defaultValue?.toString()

    override val anyAllowed: Boolean
        get() = allowedValues.isEmpty()

    val isSingleValue: Boolean
        get() = allowedValues.size == 1

    val singleValue: Boolean
        get() = allowedValues.first()

    val trueValid: Boolean
        get() = allowedValues.contains(true)

    val falseValid: Boolean
        get() = allowedValues.contains(false)

    fun validValue(value: Boolean): Boolean = anyAllowed || allowedValues.contains(value)

    override fun cValueConformsTo(other: CPrimitiveObject): Boolean = other is CBoolean && cValueConformsTo(other)

    override fun cValueCongruentTo(other: CPrimitiveObject): Boolean = other is CBoolean && cValueCongruentTo(other)

    fun cValueConformsTo(other: CBoolean): Boolean =
        other.anyAllowed || (allowedValues.size < other.allowedValues.size && allowedValues.all { other.allowedValues.contains(it) })

    fun cValueCongruentTo(other: CBoolean): Boolean =
        allowedValues.size == other.allowedValues.size && allowedValues.all { other.allowedValues.contains(it) }

    override fun deepCopy(): CBoolean = CBoolean().also { it -> copyStateTo(it) }

    override fun copyStateTo(target: ArchetypeConstraint) {
        super.copyStateTo(target)
        target as CBoolean
        target.allowedValues.addAll(allowedValues)
        target.assumedValue = assumedValue
        target.defaultValue = defaultValue
    }

    fun setAssumedValue(value: Boolean) {
        require(validValue(value)) { "valid_assumed_value" }
        assumedValue = value
    }

    fun setDefaultValue(value: Boolean?) {
        defaultValue = value
    }

    fun constraintAsString(): String = allowedValues.joinToString(", ")

    override fun asString(): String = buildString {
        append(constraintAsString())
        assumedValue?.let { append("; ").append(it) }
        defaultValue?.let { append("; = ").append(it) }
    }

    override fun enterSubtree(visitor: CVisitor, depth: Int) {
        super.enterSubtree(visitor, depth)
        visitor.startCBoolean(this, depth)
    }

    override fun exitSubtree(visitor: CVisitor, depth: Int) {
        super.exitSubtree(visitor, depth)
        visitor.endCBoolean(this, depth)
    }
}
