package org.splashform.aom2.model.constraint

import org.splashform.aom2.visitor.CVisitor
import org.splashform.aom2.model.archetype.Assertion
import org.splashform.ammUtils.objectGraph.OgItem
import org.splashform.ammUtils.objectGraph.OgObjectLeaf

/**
 * Subtype of [CObject] representing an archetype 'slot', i.e. a specification of what
 * archetypes can come at a chaining point in the archetype. If the [includes] list is
 * non-empty, only archetypes matching the list items are allowed; if [excludes] is non-empty,
 * matching archetypes are not allowed. If both lists are empty, any archetype of the rm_type is
 * allowed.
 *
 * Note: [has_substantive_includes]/`has_open_includes` and their `excludes` counterparts from
 * the Eiffel original are not converted — they inspect whether an [Assertion] "matches any",
 * which requires the (deferred, see [Assertion]) EL expression model.
 */
class ArchetypeSlot(rmTypeName: String, private val slotObjectId: String) : CObject() {

    init {
        require(rmTypeName.isNotEmpty()) { "Rm_type_name_valid" }
        require(slotObjectId.isNotEmpty()) { "Object_id_valid" }
        this.rmTypeName = rmTypeName
    }

    override fun createDefaultRepresentation(): OgItem = OgObjectLeaf(slotObjectId)

    /** Assertions on archetypes of type `rmTypeName` defining allowed archetypes. */
    val includes: MutableList<Assertion> = mutableListOf()

    /** Assertions on archetypes of type `rmTypeName` defining excluded archetypes. */
    val excludes: MutableList<Assertion> = mutableListOf()

    /** True if any value is allowed, i.e. no includes or excludes defined, and the slot isn't closed. */
    val anyAllowed: Boolean
        get() = includes.isEmpty() && excludes.isEmpty() && !isClosed

    val hasAnyIncludes: Boolean
        get() = includes.isNotEmpty()

    val hasAnyExcludes: Boolean
        get() = excludes.isNotEmpty()

    /** True if there are substantive includes or excludes which are required. */
    val statusRequired: Boolean
        get() = (includes.isNotEmpty() && excludes.isEmpty()) || (excludes.isNotEmpty() && includes.isEmpty())

    /**
     * True if this slot specification in this template exhaustively mentions all fillers, in
     * which case the slot will not be available for further filling in either specialised
     * archetypes or at runtime. Default false, i.e. unless explicitly set, slots remain open.
     */
    var isClosed: Boolean = false

    /** True if this node is a subset, i.e. a redefinition, of [other]. False if they are the same or don't correspond. */
    fun isSubsetOf(other: ArchetypeSlot): Boolean = other.anyAllowed // FIXME: the non-any-allowed case is not yet implemented

    fun addInclude(assertion: Assertion) {
        includes.add(assertion)
    }

    fun addExclude(assertion: Assertion) {
        excludes.add(assertion)
    }

    fun setIncludes(assertions: List<Assertion>) {
        includes.clear()
        includes.addAll(assertions)
    }

    fun setExcludes(assertions: List<Assertion>) {
        excludes.clear()
        excludes.addAll(assertions)
    }

    /**
     * Apply any differences from [other] to this object node, including node_id, overridden
     * rm_type_name, occurrences and [isClosed]. This node is assumed to be in a flat archetype.
     * Should always be called from [CAttribute.overlayDifferential], since if the node_id
     * changes, the keyed list in the parent needs to be updated.
     */
    override fun overlayDifferential(other: CObject) {
        super.overlayDifferential(other)
        if (other is ArchetypeSlot && other.isClosed) {
            isClosed = true
            specialisationStatus = SpecialisationStatus.REDEFINED
        }
    }

    // assertions are immutable, so can be shared with the copy
    override fun deepCopy(): ArchetypeSlot = ArchetypeSlot(rmTypeName, nodeId).also { slot ->
        copyStateTo(slot)
        slot.setIncludes(includes)
        slot.setExcludes(excludes)
        slot.isClosed = isClosed
    }

    fun out(): String = buildString {
        append(rmTypeName).append('[').append(representation.nodeId).append("] ")
        occurrences?.let { append(it.asString()) }
    }

    override fun enterSubtree(visitor: CVisitor, depth: Int) {
        visitor.startArchetypeSlot(this, depth)
    }

    override fun exitSubtree(visitor: CVisitor, depth: Int) {
        visitor.endArchetypeSlot(this, depth)
    }
}
