package org.splashform.archetypeLibrary

import org.splashform.aom2.model.archetype.ArchetypeHrid

/**
 * Descriptor of an archetype in a library of archetypes. Converted from the Eiffel
 * `ARCH_LIB_ARCHETYPE`, trimmed to identification/relationship data only.
 *
 * The Eiffel original's "Artefacts"/"Compilation" feature clauses — `differential_archetype`/
 * `flat_archetype` and everything derived from them (`all_paths`, `data_value_paths`,
 * `locatable_paths`, the `compile`/`parse`/`validate`/`flatten` state machine, `suppliers_index`/
 * `slot_fillers_index`/`is_supplier`) all require a working ADL parser, flattener and comparator
 * — none of which exist yet in this toolchain (Task04/05). They are not stubbed here at all
 * (rather than littering the class with `TODO()` bodies nothing yet calls): once a real parser
 * exists, this class gains a `differentialArchetype: Archetype?` field and those derived members.
 *
 * `group_name`'s Eiffel implementation suffixes `artefactType` with the compilation state
 * (`_valid`/`_warning`/`_parsed`/`_parse_failed`) and `_adhoc`; since compilation state doesn't
 * exist yet either, [groupName] here is just [artefactType].
 */
abstract class ArchLibArchetype : ArchLibItem() {

    abstract val artefactType: String

    /** Archetype identifier; initially set from thumbnail parsing. */
    var id: ArchetypeHrid = ArchetypeHrid.makeDefault()

    /**
     * Archetype id ref of the specialisation parent, from the original archetype header; this
     * won't usually include full version information on its own.
     */
    var parentRef: String? = null

    override val name: String
        get() = id.conceptIdVersion

    override val qualifiedName: String
        get() = id.physicalId

    override val groupName: String
        get() = artefactType

    override val hasArtefacts: Boolean = true

    /** True if this archetype is a specialisation of another archetype. */
    val isSpecialised: Boolean
        get() = parentRef != null

    /**
     * Specialisation parent, if this archetype is attached (in the item tree) as a child of its
     * parent archetype rather than a model/package/class node.
     */
    val specialisationParent: ArchLibArchetype?
        get() = parent as? ArchLibArchetype

    /** Archetype id of the specialisation parent matched in this repository. */
    val parentId: ArchetypeHrid
        get() {
            require(isSpecialised)
            return requireNotNull(specialisationParent).id
        }

    /** List of specialisation parents, nearest first; empty if none. */
    val ancestors: List<ArchLibArchetype>
        get() {
            val result = mutableListOf<ArchLibArchetype>()
            var csr = specialisationParent
            while (csr != null) {
                result.add(csr)
                csr = csr.specialisationParent
            }
            return result
        }

    val ancestorIds: List<String>
        get() = ancestors.map { it -> it.id.asString() }

    fun hasAncestorDescriptor(anAncestor: ArchLibArchetype): Boolean =
        specialisationParent?.let { it -> it === anAncestor || it.hasAncestorDescriptor(anAncestor) } == true

    fun hasAncestor(anArchetypeId: String): Boolean =
        specialisationParent?.let { it -> it.id.physicalId == anArchetypeId || it.hasAncestor(anArchetypeId) } == true

    /**
     * Semantic key to find the parent node in the semantic id tree: [ArchetypeHrid.qualifiedRmClass]
     * (e.g. `openEHR-EHR-ENTRY`) for a non-specialised archetype — matching [ArchLibClass]'s
     * package-qualified [ArchLibItem.qualifiedName], so the same archetype attaches under a
     * different [ArchLibClass] node depending on which rm_package ([id]'s own) it declares —
     * or the specialisation parent's ref for a specialised one.
     */
    val semanticParentKey: String
        get() = if (isSpecialised) requireNotNull(parentRef) else id.qualifiedRmClass

    /** Semantic id of the parent node in the semantic id tree. */
    val semanticParentId: String
        get() = if (isSpecialised) requireNotNull(specialisationParent).id.asString() else id.qualifiedRmClass
}
