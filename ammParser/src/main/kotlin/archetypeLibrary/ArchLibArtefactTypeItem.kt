package org.splashform.archetypeLibrary

/**
 * Top-level category node in a directory of archetypes, e.g. 'archetype', 'template' etc.
 * Converted from the Eiffel `ARCH_LIB_ARTEFACT_TYPE_ITEM`.
 */
class ArchLibArtefactTypeItem(aName: String) : ArchLibModelItem() {

    init {
        require(aName.isNotEmpty())
        qualifiedName = aName
        name = aName
        groupName = "archetype_category"
    }
}
