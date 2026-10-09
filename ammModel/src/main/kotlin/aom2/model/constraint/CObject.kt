package org.splashform.ammModel.aom2.model.constraint

import org.splashform.ammModel.aom2.model.archetype.AmmDefinitions
import org.splashform.ammModel.aom2.model.archetype.MultiplicityInterval
import org.splashform.ammModel.aom2.model.terminology.Adl2TermCodeTools

/**
 * Any OBJECT node in an ADL parse tree, including real OBJECTs, simple OBJECTs, real OBJECT
 * 'use' references, and OBJECTs which represent constraints on other archetypes.
 */
abstract class CObject protected constructor() : ArchetypeConstraint() {

    /** Type name from the reference model, of the object to instantiate. */
    var rmTypeName: String = AmmDefinitions.ANY_TYPE_NAME
        private set

    val nodeId: String
        get() = representation.nodeId

    /**
     * Occurrences of this object node in the data, under the owning attribute. Upper limit can
     * only be greater than 1 if the owning attribute has a cardinality of more than 1. Only set
     * if it overrides the parent archetype in the case of specialised archetypes, or else the
     * occurrences inferred from the underlying reference model existence and/or cardinality of
     * the containing attribute.
     */
    var occurrences: MultiplicityInterval? = null
        private set

    /**
     * Evaluate effective occurrences, using the reference model when no occurrences constraint
     * exists. In that case, the upper limit of the RM's owning attribute is used to provide a
     * value. [rmPropMult] knows how to compute effective object multiplicity by looking at the
     * owning RM property. If no local [occurrences] is set, the lower bound is always assumed 0.
     */
    fun effectiveOccurrences(rmPropMult: (String, String) -> MultiplicityInterval): MultiplicityInterval {
        val occ = occurrences
        if (occ != null) return occ

        val ca = parent ?: return MultiplicityInterval.makeOpen()
        val card = ca.cardinality
        return if (card != null) {
            if (card.upperUnbounded) MultiplicityInterval.makeOpen() else MultiplicityInterval(0, card.upper)
        } else {
            val co = ca.parent
            if (co != null) {
                rmPropMult(co.rmTypeName, ca.rmAttributePath).also { it.setLower(0) }
            } else {
                MultiplicityInterval.makeOpen()
            }
        }
    }

    override val parent: CAttribute?
        get() = super.parent as CAttribute?

    /** Set if this node should be ordered with respect to an inherited sibling; only settable on specialised nodes. */
    var siblingOrder: SiblingOrder? = null
        private set

    /** True if occurrences is set to {0}, i.e. prohibited. */
    override val isProhibited: Boolean
        get() = occurrences?.isProhibited == true

    /** True if this node is deprecated within its model. */
    var isDeprecated: Boolean = false
        private set

    // -------- Comparison --------

    /**
     * True if this node on its own (ignoring any subparts) expresses the same or narrower
     * constraints than [other] (typically from the flat parent archetype): rm_type_name is the
     * same or a subtype, node_id conforms, and occurrences conforms.
     */
    open fun cConformsTo(other: CObject, rmTypeConformanceChecker: (String, String) -> Boolean): Boolean =
        nodeIdConformsTo(other) &&
            (rmTypeName.equals(other.rmTypeName, ignoreCase = true) || rmTypeConformanceChecker(rmTypeName, other.rmTypeName)) &&
            occurrencesConformsTo(other)

    /**
     * True if this node on its own (ignoring any subparts) expresses no constraints in addition
     * to [other] (typically from flat archetypes being compared to generate a diff), other than
     * possible redefinition of the node id (which doesn't matter, since it isn't lost in a
     * compressed path). Used to determine if path segments can be compressed.
     */
    open fun cCongruentTo(other: CObject): Boolean =
        rmTypeName.equals(other.rmTypeName, ignoreCase = true) &&
            (occurrences == null || occurrences == other.occurrences) &&
            (siblingOrder == null || siblingOrder == other.siblingOrder) &&
            nodeReuseCongruent(other)

    /**
     * True if this node's occurrences conforms to [other]'s (assumed to be in a flat archetype).
     * Only redefinitions of single-occurrence nodes can be dealt with here; redefinitions of
     * multiply-occurring nodes must be evaluated at the owning attribute.
     */
    open fun occurrencesConformsTo(other: CObject): Boolean {
        val occ = occurrences
        val otherOcc = other.occurrences
        return if (occ != null && otherOcc != null && otherOcc.upper == 1) otherOcc.contains(occ) else true
    }

    /** True if this node's id conforms to [other]'s node id (assumed to be in a flat archetype). */
    fun nodeIdConformsTo(other: CObject): Boolean = Adl2TermCodeTools.codesConformant(nodeId, other.nodeId)

    /** True if this node is the sole re-using node of the corresponding node in the flat parent. */
    fun nodeReuseCongruent(other: CObject): Boolean =
        nodeIdConformsTo(other) && (isRoot || parent?.childReuseCount(other.nodeId) == 1)

    /** Check if [occ] is valid to be set as occurrences on this object. */
    fun validOccurrences(occ: MultiplicityInterval): Boolean {
        val p = parent
        return !(p != null && p.isSingle) || occ.upper <= 1
    }

    // -------- Modification --------

    fun setRmTypeName(name: String) {
        rmTypeName = name
    }

    fun setOccurrences(occ: MultiplicityInterval) {
        require(validOccurrences(occ)) { "Occurrences_valid" }
        occurrences = occ
    }

    fun removeOccurrences() {
        occurrences = null
    }

    fun setSiblingOrder(order: SiblingOrder) {
        siblingOrder = order
    }

    /** Set the sibling order of this node to be before the inherited sibling node with id [nodeId]. */
    fun setSiblingOrderBefore(nodeId: String) {
        require(nodeId.isNotEmpty())
        siblingOrder = SiblingOrder.makeBefore(nodeId)
    }

    /** Set the sibling order of this node to be after the inherited sibling node with id [nodeId]. */
    fun setSiblingOrderAfter(nodeId: String) {
        siblingOrder = SiblingOrder.makeAfter(nodeId)
    }

    fun setIsDeprecated(value: Boolean) {
        isDeprecated = value
    }

    fun setNodeId(objectId: String) {
        require(Adl2TermCodeTools.isValidIdCode(objectId)) { "Object_id_valid" }
        representation.setNodeId(objectId)
    }

    fun setRootNodeId(objectId: String) {
        require(isRoot) { "Is_root" }
        require(objectId.isNotEmpty()) { "Object_id_valid" }
        representation.setNodeId(objectId)
    }

    /**
     * Apply any differences from [other] to this object node, including node_id, overridden
     * rm_type_name and occurrences. This node is assumed to be in a flat archetype.
     */
    internal open fun overlayDifferential(other: CObject) {
        if (other.nodeId != nodeId) {
            setNodeId(other.nodeId)
            setSpecialisationStatusRedefined()
        }
        if (!other.rmTypeName.equals(rmTypeName, ignoreCase = true)) {
            rmTypeName = other.rmTypeName
            setSpecialisationStatusRedefined()
        }
        other.occurrences?.let {
            setOccurrences(MultiplicityInterval(it.lower, it.upper, it.upperUnbounded))
            setSpecialisationStatusRedefined()
        }
    }

    /** Root-node variant of [overlayDifferential], used by the (not yet converted) archetype flattener. */
    internal fun overlayDifferentialRoot(other: CObject) {
        require(isRoot && other.isRoot) { "Current.is_root and other.is_root" }
        if (other.nodeId != nodeId) {
            setNodeId(other.nodeId)
            setSpecialisationStatusRedefined()
        }
        if (!other.rmTypeName.equals(rmTypeName, ignoreCase = true)) {
            rmTypeName = other.rmTypeName
            setSpecialisationStatusRedefined()
        }
    }

    // -------- Output --------

    /** Output string representing [occurrences], even when it's not set. */
    fun occurrencesAsString(): String = occurrences?.asString() ?: "(unchanged)"
}
