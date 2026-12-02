package org.splashform.amm2Validator

import org.splashform.aom2.model.archetype.Archetype
import org.splashform.amm2Flattener.DefaultValuePlacer
import org.splashform.amm2Materializer.DefaultValueValidator
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CDefaultValue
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
        validateDefaultValues(ctx, flat)
    }

    /**
     * Validate the default values written pinned at paths below objects ([CDefaultValue.wasPinned]),
     * once placed in the flat form ([DefaultValuePlacer]), against the reference model:
     *  - one on the object at its path, as an instance of the RM type of that object;
     *  - one at an attribute with several objects, as an instance of the RM type of the attribute,
     *    whose type must be that of one of its objects (VDFTO);
     *  - any other, at a path that leads to nothing the archetype constrains, is an error (VDFPA).
     * Those written on their objects are validated when built.
     */
    private fun validateDefaultValues(ctx: AmmValidationContext, flat: Archetype) {
        val validator = DefaultValueValidator(ctx.refModel) { id, args -> ctx.addError(id, *args.toTypedArray()) }
        DefaultValuePlacer.complexObjects(flat.definition).forEach { cco ->
            cco.defaultValues.values.filter { it -> it.wasPinned }.forEach { dv ->
                val attribute = if (dv.path.isEmpty()) null else DefaultValuePlacer.attributeAt(flat, DefaultValuePlacer.pinnedPath(cco, dv))
                val propertyType = attribute?.parent?.let { it -> validator.propertyType(it.rmTypeName, attribute.rmAttributeName) }
                when {
                    dv.path.isEmpty() -> validator.validate(dv.value, cco.rmTypeName, cco.nodeId, dv.sourcePath)
                    attribute == null || propertyType == null -> ctx.addError("VDFPA", cco.nodeId, dv.path)
                    else -> {
                        validator.validate(dv.value, propertyType, cco.nodeId, dv.path)
                        val valueType = dv.typeName ?: propertyType
                        val objectTypes = attribute.children.map { it -> it.rmTypeName }
                        if (objectTypes.isNotEmpty() && objectTypes.none { it -> validator.conforms(valueType, it) })
                            ctx.addError("VDFTO", cco.nodeId, dv.path, valueType, objectTypes.joinToString(", "))
                    }
                }
            }
        }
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
