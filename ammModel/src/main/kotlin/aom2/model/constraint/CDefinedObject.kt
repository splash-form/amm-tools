package org.splashform.aom2.model.constraint

/**
 * ADL object nodes that are defined in line, rather than being defined as references to
 * exterior resources.
 */
abstract class CDefinedObject protected constructor() : CObject() {

    /** True if any value is allowed - only the type is constrained. */
    abstract val anyAllowed: Boolean

    // -------- Default values --------

    /**
     * The default values of this object (see [CDefaultValue]), by their paths below it: that of
     * the object itself at the empty path, and others pinned at RM paths below it.
     */
    val defaultValues: MutableMap<String, CDefaultValue> = linkedMapOf()

    /** The default value of this object itself (at the empty path), if any. */
    val defaultValue: CDefaultValue?
        get() = defaultValues[""]

    val hasDefaultValues: Boolean
        get() = defaultValues.isNotEmpty()

    /** Set [value] as the default value at its path, replacing any there. */
    fun putDefaultValue(value: CDefaultValue) {
        defaultValues[value.path] = value
    }

    /**
     * The default values of [other] (a node of a specialised archetype) replace those of this node
     * (of its flat parent) at the same paths, and those at other paths are added; this node is
     * then redefined, if any differ.
     */
    override fun overlayDefaultValues(other: CObject) {
        if (other !is CDefinedObject)
            return
        other.defaultValues.values.filter { it -> defaultValues[it.path] != it }.forEach { it ->
            putDefaultValue(it.deepCopy())
            specialisationStatus = SpecialisationStatus.REDEFINED
        }
    }

    // -------- Duplication --------

    override fun copyStateTo(target: ArchetypeConstraint) {
        super.copyStateTo(target)
        target as CDefinedObject
        defaultValues.values.forEach { it -> target.putDefaultValue(it.deepCopy()) }
    }
}
