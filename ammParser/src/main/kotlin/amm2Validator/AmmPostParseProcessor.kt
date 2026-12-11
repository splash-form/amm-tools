package org.splashform.amm2Validator

import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.constraint.CIterator
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.resource.ResourceDefinitions

/**
 * Post-parse adjustment of a newly materialised archetype into its final AMM form, using the AMM
 * profile of its reference model: RM type names of AMM built-in types that the profile maps to
 * RM types (in practice, `TERMINOLOGY_CODE` → e.g. `CODE_PHRASE` for openEHR), and lifecycle
 * state names mapped to AMM lifecycle states. Converted from the Eiffel `AOM_POST_PARSE_PROCESSOR`.
 *
 * Stateless. Not converted: `remove_duplicate_multiplicities`, which only ever ran for archetypes
 * converted from ADL 1.4 (out of scope).
 */
object AmmPostParseProcessor {

    // ---------------- Commands ----------------

    fun execute(target: Archetyped, refModel: BmmModel) {
        updateAmmMappedTypes(target, refModel)
        updateLifecycleState(target, refModel)
    }

    // ---------------- Implementation ----------------

    /** Name of the AMM terminology code type, as a key into the profile's `aom_rm_type_mappings`. */
    private const val TERMINOLOGY_CODE_TYPE_NAME: String = "TERMINOLOGY_CODE"

    /** Find any types that have an AMM profile type mapping and write the mapping in. */
    private fun updateAmmMappedTypes(target: Archetyped, refModel: BmmModel) {
        val mapping = refModel.ammProfile?.aomRmTypeMappings?.entries
            ?.firstOrNull { it -> it.key.equals(TERMINOLOGY_CODE_TYPE_NAME, ignoreCase = true) }?.value
            ?: return
        // the definition, and the default values of its objects
        (listOf(target.definition) + target.defaultObjects.map { it -> it.second }).forEach { root ->
            CIterator(root).doAllOnEntry { node, _ ->
                if (node is CTerminologyCode)
                    node.rmTypeName = mapping.targetClassName
            }
        }
    }

    /**
     * Map an invalid lifecycle state to its AMM equivalent via the profile, or else to the
     * initial state. Note: the Eiffel original's single `if not valid and then has mapping ...
     * else set initial` also resets an already *valid* state to the initial one, which is
     * evidently a bug; here a valid state is left alone.
     */
    private fun updateLifecycleState(target: Archetyped, refModel: BmmModel) {
        if (target is AuthoredArchetype) {
            val description = target.description
            val profile = refModel.ammProfile
            if (!ResourceDefinitions.isValidResourceLifecycleState(description.lifecycleState)) {
                description.setLifecycleState(
                    if (profile != null && profile.hasLifecycleStateMapping(description.lifecycleState))
                        profile.aomLifecycleMapping(description.lifecycleState)
                    else
                        ResourceDefinitions.INITIAL_RESOURCE_LIFECYCLE_STATE
                )
            }
        }
    }
}
