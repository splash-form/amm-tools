package org.splashform.ammModel.aom2.model.primitive

/**
 * Status of a constraint, with values allowing for 'soft' constraints, which are effectively
 * different kinds of suggestions. Ordinal order matches the Eiffel original's integer values
 * (Required=0 .. Example=3), which matters for specialisation-lineage comparisons (a
 * specialisation child's status must be <= its parent's).
 */
enum class ConstraintStatus {
    REQUIRED,
    EXTENSIBLE,
    PREFERRED,
    EXAMPLE;

    companion object {
        fun fromDisplayName(name: String): ConstraintStatus? = entries.firstOrNull { it.displayName == name }
    }

    val displayName: String
        get() = when (this) {
            REQUIRED -> "Required"
            EXTENSIBLE -> "Extensible"
            PREFERRED -> "Preferred"
            EXAMPLE -> "Example"
        }

    override fun toString(): String = displayName
}
