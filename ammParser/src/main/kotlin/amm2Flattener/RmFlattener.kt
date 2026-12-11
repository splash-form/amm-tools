package org.splashform.amm2Flattener

import org.splashform.amm2Validator.AmmValidationContext
import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CIterator
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.constraint.Cardinality
import org.splashform.bmmModel.metaModel.feature.BmmContainerProperty
import org.splashform.bmmModel.metaModel.model.BmmModel

/**
 * Overlays reference model multiplicities onto a flat archetype, in place: every attribute
 * without an existence (or cardinality, for a container attribute) gets the one from the
 * reference model, and every object node without occurrences gets its effective occurrences.
 * Converted from the Eiffel `RM_FLATTENER`.
 *
 * Difference from the Eiffel original: the BMM here has no stored cardinality for container
 * properties, so the cardinality of a container attribute is set from the property's object
 * multiplicity (`0..*`, which is what the Eiffel BMM cardinality also is, unless a schema
 * states otherwise).
 *
 * Another difference: attributes constraining computed properties (allowed by the validator with
 * warning WCARMC) are left as they are, as are their child objects. In the Eiffel BMM these are
 * properties marked `is_computed`, with their own existence; here they are BMM functions, which
 * have no existence or multiplicity to copy.
 */
class RmFlattener private constructor(archetyped: Archetyped, refModel: BmmModel) {

    companion object {
        /** Overlay RM multiplicities on [archetyped], a valid flat archetype whose reference model is [refModel]. */
        fun flatten(archetyped: Archetyped, refModel: BmmModel) {
            require(archetyped.isValid && archetyped.isFlat) { "Archetype_valid" }
            RmFlattener(archetyped, refModel).execute()
        }
    }

    // ---------------- Access ----------------

    val archetyped: Archetyped = archetyped

    /** Reference model used for flattening. */
    private val refModel: BmmModel = refModel

    // ---------------- Implementation ----------------

    private fun execute() {
        CIterator(archetyped.definition).doAllOnEntry { node, _ -> rmNodeFlattenEnter(node) }
    }

    /** Copy existence and cardinality from the reference model to [node] if it doesn't have them set; infer occurrences. */
    private fun rmNodeFlattenEnter(node: ArchetypeConstraint) {
        when {
            node is CAttribute && isRmProperty(node) -> {
                val rmAttrDesc = refModel.propertyDefinition(requireNotNull(node.parent).rmTypeName, node.rmAttributeName)
                if (node.existence == null)
                    node.existence = AmmValidationContext.toAmmInterval(rmAttrDesc.existence)
                if (node.isMultiple && node.cardinality == null) {
                    // should always be a container property
                    val contProp = checkNotNull(rmAttrDesc as? BmmContainerProperty) { "rmNodeFlattenEnter location #1" }
                    node.cardinality = Cardinality(AmmValidationContext.toAmmInterval(contProp.objectMultiplicity))
                }
            }

            // here the logic is a bit trickier: there is no such thing as 'occurrences' in the
            // reference model, so it is set from the enclosing attribute cardinality if a
            // container, or set to RM existence if not a container
            node is CObject && !(node is ArchetypeSlot && node.isClosed) && node.parent?.let { it -> isRmProperty(it) } != false ->
                if (node.occurrences == null)
                    node.setOccurrences(node.effectiveOccurrences(::rmPropertyObjectMultiplicity))
        }
    }

    /** True if [ca] has a parent object, and is a (non-computed) property of its RM type. */
    private fun isRmProperty(ca: CAttribute): Boolean {
        val co = ca.parent ?: return false
        return refModel.hasTypeClassDefinition(co.rmTypeName) && refModel.hasProperty(co.rmTypeName, ca.rmAttributeName)
    }

    private fun rmPropertyObjectMultiplicity(aTypeName: String, aPropPath: String) =
        AmmValidationContext.toAmmInterval(refModel.propertyObjectMultiplicity(aTypeName, aPropPath))
}
