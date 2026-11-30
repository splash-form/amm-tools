package org.splashform.aom2.model.primitive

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

        /** The status of the cADL keyword [keyword] (e.g. `preferred`); null if none. */
        fun fromKeyword(keyword: String): ConstraintStatus? = entries.firstOrNull { it.keyword == keyword }
    }

    val displayName: String
        get() = when (this) {
            REQUIRED -> "Required"
            EXTENSIBLE -> "Extensible"
            PREFERRED -> "Preferred"
            EXAMPLE -> "Example"
        }

    /** The cADL keyword of this status, at the start of an attribute's constraint, e.g. `matches {preferred [ac1]}`. */
    val keyword: String
        get() = name.lowercase()

    override fun toString(): String = displayName
}
