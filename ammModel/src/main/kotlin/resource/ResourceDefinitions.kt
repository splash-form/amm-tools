package org.splashform.resource

/**
 * Small shared definitions for resource classes.
 *
 * Trimmed conversion of the Eiffel `RESOURCE_DEFINITIONS`. The commented-out, not-yet-adopted
 * lifecycle states from the Eiffel original (`draft`, `in_review`, `suspended`, `obsolete`,
 * `superseded`) are left out here too.
 */
object ResourceDefinitions {

    /** Recognised archetype/resource authoring lifecycle states. */
    val RESOURCE_LIFECYCLE_STATES: List<String> = listOf(
        "unmanaged",
        "in_development",
        "release_candidate",
        "published",
        "deprecated",
        "rejected"
    )

    val INITIAL_RESOURCE_LIFECYCLE_STATE: String = RESOURCE_LIFECYCLE_STATES.first()

    fun isValidResourceLifecycleState(state: String): Boolean = RESOURCE_LIFECYCLE_STATES.contains(state.lowercase())
}
