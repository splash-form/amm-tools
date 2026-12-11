package org.splashform.amm2Validator

import org.splashform.aom2.common.AmmDefinitions
import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.model.archetype.Template

/**
 * Phase 4 validation: validation of a flat template with respect to its fillers (the archetypes
 * and template overlays it uses, recursively), i.e. checks that the fillers can be overlaid onto
 * it to generate an operational template. Converted from the Eiffel `AOM_PHASE_4_VALIDATOR`.
 *
 * Stateless: all per-template state is in the [AmmValidationContext] passed to [validate].
 */
object AmmPhase4Validator {

    // ---------------- Validation ----------------

    /** Validate [targetFlat], the flat form of the context's differential template. */
    fun validate(ctx: AmmValidationContext, targetFlat: Template) {
        validateTemplateFillers(ctx, targetFlat)
    }

    // ---------------- Implementation ----------------

    /** Validate template fillers as being consistent for flattening. */
    private fun validateTemplateFillers(ctx: AmmValidationContext, targetFlat: Template) {
        doAllTemplateFillers(ctx, targetFlat, targetFlat, 0) { filler -> doValidateTemplateFiller(ctx, targetFlat, filler) }
    }

    /**
     * Apply [action] to the flat form of each filler of [flatArch], and recursively to the
     * fillers of each of those, down to [AmmDefinitions.MAX_TEMPLATE_OVERLAY_DEPTH].
     */
    private fun doAllTemplateFillers(ctx: AmmValidationContext, targetFlat: Template, flatArch: Archetyped, depth: Int, action: (Archetyped) -> Unit) {
        require(flatArch.isFlat)

        // limit depth in case of recursive inclusion
        if (depth <= AmmDefinitions.MAX_TEMPLATE_OVERLAY_DEPTH) {
            flatArch.suppliersIndex.keys.forEach { archetypeRef ->
                // get the flat archetype corresponding to the archetype id in the suppliers list
                val matchedAla = checkNotNull(ctx.library.archetypeMatchingRef(archetypeRef)) { "no archetype matching $archetypeRef" }
                val matchedArch = matchedAla.safeFlatArchetype

                action(matchedArch)

                // prevent cycling due to inclusion of current archetype (FIXME from the Eiffel original: won't catch indirect recursion)
                if (matchedArch.archetypeId.physicalId != targetFlat.archetypeId.physicalId)
                    doAllTemplateFillers(ctx, targetFlat, matchedArch, depth + 1, action)
            }
        }
    }

    /**
     * Validate a template filler as being consistent for flattening: the original language of
     * the root template must be among the languages of [filler] (VTPL).
     */
    private fun doValidateTemplateFiller(ctx: AmmValidationContext, targetFlat: Template, filler: Archetyped) {
        if (!filler.languagesAvailable.contains(targetFlat.originalLanguage))
            ctx.addError("VTPL", targetFlat.archetypeId.physicalId, filler.archetypeId.physicalId, targetFlat.originalLanguage)
    }
}
