package org.splashform.amm2Validator

import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.primitive.CBoolean
import org.splashform.aom2.model.primitive.CInteger
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.primitive.CReal
import org.splashform.aom2.model.primitive.CString
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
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
    fun validate(ctx: AmmValidationContext, flat: Archetyped) {
        validateOccurrences(ctx, flat)
        validateDefaultValues(ctx, flat)
    }

    // ---------------- Default values ----------------

    /**
     * Validate the default values of the flat definition (once its value sets are expanded, and
     * with the constraints inherited):
     *  - the default value of a primitive object (`; = value`) must be allowed by its constraint
     *    (VDFV);
     *  - each value of a `.default` block must be allowed by the constraint of the object on the
     *    same attribute, if any (VDFV); its values of the attributes of a tuple must be those of a
     *    row of the tuple (VDFV);
     *  - an attribute may not have a default value both in its primitive constraint and in the
     *    `.default` block of its object (VDFCF).
     */
    private fun validateDefaultValues(ctx: AmmValidationContext, flat: Archetyped) {
        CIterator(flat.definition).doAllOnEntry { node, _ ->
            if (node is CPrimitiveObject && node.hasDefaultValue && !defaultValueAllowed(node))
                ctx.addError("VDFV", node.defaultValueText, node.path, node.asString())
        }
        flat.defaultObjects.forEach { (cco, defaultObject) ->
            val values = defaultObject.attributes.associate { it -> it.rmAttributeName to it.children.singleOrNull() }
            values.forEach { (name, value) ->
                val ca = cco.attributes.firstOrNull { it -> it.rmAttributeName == name } ?: return@forEach
                if (ca.children.any { it -> it is CPrimitiveObject && it.hasDefaultValue })
                    ctx.addError("VDFCF", cco.nodeId, name)
                val constraints = ca.children.filterIsInstance<CPrimitiveObject>()
                if (value is CPrimitiveObject && !ca.isSecondOrderConstrained && constraints.isNotEmpty() && constraints.none { it -> allows(it, value) })
                    ctx.addError("VDFV", value.asString(), ca.path, constraints.joinToString(", ") { it -> it.asString() })
            }
            cco.attributeTuples.forEach { tuple ->
                val tupleValues = tuple.members.map { it -> values[it.rmAttributeName] as? CPrimitiveObject }
                if (tupleValues.all { it -> it != null } &&
                    tuple.tuples.none { row -> row.members.indices.all { i -> allows(row.member(i), tupleValues[i]!!) } })
                    ctx.addError("VDFV", tupleValues.joinToString(", ") { it -> it!!.asString() }, cco.path, tuple.signature)
            }
        }
    }

    /** True if the default value of [cpo] is allowed by its constraint (any value of a date or time, whose patterns aren't checked). */
    private fun defaultValueAllowed(cpo: CPrimitiveObject): Boolean = when (cpo) {
        is CString -> cpo.defaultValue?.let { it -> cpo.validValue(it) } ?: true
        is CBoolean -> cpo.defaultValue?.let { it -> cpo.validValue(it) } ?: true
        is CInteger -> cpo.defaultValue?.let { it -> cpo.validValue(it) } ?: true
        is CReal -> cpo.defaultValue?.let { it -> cpo.validValue(it) } ?: true
        is CTerminologyCode -> cpo.defaultValue?.let { it -> cpo.validValue(it) } ?: true
        else -> true
    }

    /**
     * True if [value], a single value of a `.default` block, is allowed by [constraint], a
     * primitive constraint of the same attribute; true if of different kinds (reported against
     * the RM, phase 2), or not checked (dates and times; codes of other terminologies).
     */
    private fun allows(constraint: CPrimitiveObject, value: CPrimitiveObject): Boolean = when {
        constraint is CString && value is CString -> constraint.validValue(value.singleValue)
        constraint is CBoolean && value is CBoolean -> constraint.validValue(value.singleValue)
        constraint is CInteger && value is CInteger -> constraint.validValue(value.singleValue)
        constraint is CReal && value is CReal -> constraint.validValue(value.singleValue)
        constraint is CReal && value is CInteger -> constraint.validValue(value.singleValue.toBigDecimal())
        constraint is CTerminologyCode && value is CTerminologyCode ->
            !Adl2TermCodeTools.isValidValueCode(value.constraint) || constraint.validValue(value.constraint)
        else -> true
    }

    // ---------------- Implementation ----------------

    /**
     * Validate occurrences of objects under container attributes in the flat definition, against
     * the attribute's cardinality: the sum of lower occurrences of children exceeding the upper
     * cardinality is a warning (WACMCL); the minimum number of children that must occur
     * exceeding it is an error (VACMCO).
     */
    private fun validateOccurrences(ctx: AmmValidationContext, flat: Archetyped) {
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
