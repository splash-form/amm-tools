package org.splashform.aom2.model.constraint

import org.splashform.aom2.visitor.CVisitor
import org.splashform.aom2.model.archetype.ArchetypeHrid

/**
 * Object node representing a root point of an archetype included within another archetype,
 * either as a direct reference or as a slot filler.
 */
class CArchetypeRoot(
    rmTypeName: String,
    objectId: String,
    archetypeRef: String
) : CComplexObject(rmTypeName, objectId) {

    init {
        require(validArchetypeRef(archetypeRef)) { "Archetype_id_valid" }
    }

    /**
     * An archetype reference, which could occasionally be a full archetype id, but is normally
     * only a reference down to the major version.
     */
    var archetypeRef: String = archetypeRef
        private set

    /** The flattened path to the filling node, using [archetypeRef]. */
    val flatPath: String
        get() {
            val p = ogPath
            p.last().objectId = archetypeRef
            return p.asString()
        }

    /** True if [id] is a reference to an archetype, or (in a flat form, see [convertToFlat]) an archetype id, e.g. `...v0.0.1-alpha`. */
    fun validArchetypeRef(id: String): Boolean = ArchetypeHrid.isValidOpenRef(id) || ArchetypeHrid.isValidAdl2Id(id)

    /** As [CObject.cCongruentTo], plus: [archetypeRef] must also match. */
    override fun cCongruentTo(other: CObject): Boolean =
        super.cCongruentTo(other) && other is CArchetypeRoot && archetypeRef == other.archetypeRef

    /**
     * Write [matchedArchetypeId] (known to match [archetypeRef]) into the node id, and the RM
     * class name from it into `rmTypeName`, since it might differ.
     */
    fun convertToFlat(matchedArchetypeId: ArchetypeHrid) {
        archetypeRef = matchedArchetypeId.physicalId
        rmTypeName = matchedArchetypeId.rmClass
    }

    /**
     * Apply any differences from [other] to this object node, including node_id, overridden
     * rm_type_name, occurrences and [archetypeRef]. Should always be called from
     * [CAttribute.overlayDifferential], since if the node_id changes, the keyed list in the
     * parent needs to be updated.
     */
    override fun overlayDifferential(other: CObject) {
        super.overlayDifferential(other)
        if (other is CArchetypeRoot) {
            archetypeRef = other.archetypeRef
        }
    }

    override fun deepCopy(): CArchetypeRoot = super.deepCopy() as CArchetypeRoot

    override fun newInstance(): CComplexObject = CArchetypeRoot(rmTypeName, nodeId, archetypeRef)

    override fun out(): String = buildString {
        append(rmTypeName).append('[').append(nodeId).append(", ").append(archetypeRef).append("] ")
        occurrences?.let { append(it.asString()) }
    }

    override fun enterSubtree(visitor: CVisitor, depth: Int) {
        visitor.startCArchetypeRoot(this, depth)
    }

    override fun exitSubtree(visitor: CVisitor, depth: Int) {
        visitor.endCArchetypeRoot(this, depth)
    }
}
