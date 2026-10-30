package org.splashform.amm2Validator

import org.splashform.aom2.model.archetype.Archetype
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CIterator

/**
 * Phase 3 validation: validation of the flat archetype, i.e. checks that can only be made once
 * inherited and redefined constraints are combined. Converted from the Eiffel
 * `AOM_PHASE_3_VALIDATOR`.
 *
 * Stateless: all per-archetype state is in the [AmmValidationContext] passed to [validate].
 */
object AmmPhase3Validator {

    // ---------------- Validation ----------------

    /** Validate [flat], the flat form of the context's differential archetype. */
    fun validate(ctx: AmmValidationContext, flat: Archetype) {
        validateOccurrences(ctx, flat)
    }

    // ---------------- Implementation ----------------

    /**
     * Validate occurrences of objects under container attributes in the flat definition, against
     * the attribute's cardinality: the sum of lower occurrences of children exceeding the upper
     * cardinality is a warning (WACMCL); the minimum number of children that must occur
     * exceeding it is an error (VACMCO).
     */
    private fun validateOccurrences(ctx: AmmValidationContext, flat: Archetype) {
        CIterator(flat.definition).doAllOnEntry { node, _ ->
            val card = (node as? CAttribute)?.cardinality
            if (node is CAttribute && card != null && !card.interval.upperUnbounded) {
                when {
                    node.aggregateOccurrencesLowerSum > card.interval.upper ->
                        ctx.addWarning("WACMCL", node.path, node.aggregateOccurrencesLowerSum, card.interval.upper)
                    node.minimumChildCount > card.interval.upper ->
                        ctx.addError("VACMCO", node.path, node.minimumChildCount, card.interval.upper)
                }
            }
        }
    }
}
