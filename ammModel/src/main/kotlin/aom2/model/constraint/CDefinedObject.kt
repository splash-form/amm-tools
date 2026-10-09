package org.splashform.ammModel.aom2.model.constraint

/**
 * ADL object nodes that are defined in line, rather than being defined as references to
 * exterior resources.
 */
abstract class CDefinedObject protected constructor() : CObject() {

    /** True if any value is allowed - only the type is constrained. */
    abstract val anyAllowed: Boolean
}
