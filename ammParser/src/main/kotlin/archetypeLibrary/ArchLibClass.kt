package org.splashform.archetypeLibrary

import org.splashform.bmmModel.metaModel.metaClass.BmmClass

/**
 * Descriptor of an RM class node in the semantic tree of an archetype library, nested under an
 * [ArchLibPackage]. Converted from the Eiffel `ARCH_LIB_CLASS`.
 *
 * Eiffel keys a class node as `rm_publisher-rm_model_name-class_name` (e.g. `openEHR-EHR-ENTRY`)
 * because in the old BMM format that whole subtree belongs to a single `BMM_MODEL` named by that
 * triple. Here, the rm_publisher/rm_package part is purely an archetype-scoping concept (which
 * [ArchLibPackage] groups by), not a real class identity — a class is just itself, regardless of
 * which package's archetypes happen to use it — so [qualifiedName] is the bare RM class name
 * (e.g. `LOCATABLE`), matching [classDefinition]'s own name. [ArchetypeLibrary.initialiseItemTree]
 * indexes each node under its *owning package's* package-qualified key for archetype attachment
 * purposes, since the same `BmmClass` gets a separate `ArchLibClass` node per [ArchLibPackage] —
 * that key lives in the index, not in this node's identity.
 *
 * Also not converted: `global_artefact_identifier` (GUI history tracking, out of scope — see
 * [ArchLibItem]'s class doc) and `entity_category` as [groupName] (a GUI icon-lookup key with no
 * equivalent on this toolchain's `BmmClass`; a plain constant is used instead, matching
 * [ArchLibFilesysItem]/[ArchLibArtefactTypeItem]'s style).
 */
class ArchLibClass(library: ArchetypeLibrary, classDefinition: BmmClass) : ArchLibModelItem(library) {

    val classDefinition: BmmClass = classDefinition

    init {
        qualifiedName = classDefinition.name
        name = classDefinition.name
        groupName = GROUP_NAME
    }

    companion object {
        private const val GROUP_NAME = "class"
    }
}
