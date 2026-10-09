package org.splashform.ammModel.aom2.model.constraint

/**
 * Status of a node's definition in source text, with respect to the specialisation hierarchy:
 * what is defined in this archetype, what is inherited, what is redefined here, what is added
 * here. Determined from initial parse, and subsequent editing on structure.
 */
enum class SpecialisationStatus(val code: Int) {
    /** This node's status is not defined. */
    UNDEFINED(-1),

    /** This node was defined here for the first time. */
    ADDED(0),

    /** This node is inherited and redefined here. */
    REDEFINED(1),

    /** This node is inherited here unchanged. */
    INHERITED(2);

    companion object {
        fun fromCode(code: Int): SpecialisationStatus =
            entries.firstOrNull { it.code == code } ?: error("invalid specialisation status code: $code")

        fun isValidCode(code: Int): Boolean = entries.any { it.code == code }
    }

    /** Name for UI use (id_redefined is treated the same as redefined, to avoid needing special icons). */
    val displayName: String
        get() = when (this) {
            UNDEFINED -> "undefined"
            ADDED -> "added"
            INHERITED -> "inherited"
            REDEFINED -> "redefined"
        }

    /** Symbol, probably only useful for debugging onto the console. */
    val symbol: String
        get() = when (this) {
            UNDEFINED -> "?"
            ADDED -> "+"
            INHERITED -> "^"
            REDEFINED -> "/"
        }

    /**
     * Determine which of this and [other] is dominant at a given node, due to sub-node values;
     * order is: added, redefined, inherited (and undefined dominates everything).
     */
    fun dominantOver(other: SpecialisationStatus): SpecialisationStatus = if (code <= other.code) this else other
}
