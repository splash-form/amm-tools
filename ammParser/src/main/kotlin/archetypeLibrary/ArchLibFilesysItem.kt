package org.splashform.archetypeLibrary

import java.io.File

/**
 * Archetype Library descriptor of a single archetype in the shredded shredded archetypes file system.
 *
 * Converted from the Eiffel `ARCH_LIB_FILESYS_ITEM`.
 *
 * [dirPath] null constructs the top-level directory at the root of the file system (the Eiffel
 * original's separate `make_root` creation routine) — the two Eiffel creation routines collapse
 * to one Kotlin constructor since they're disambiguated by the presence of the argument.
 */
class ArchLibFilesysItem(library: ArchetypeLibrary, dirPath: String? = null) : ArchLibModelItem(library) {

    init {
        groupName = "file_folder"
        if (dirPath != null) {
            require(dirPath.isNotEmpty())
            qualifiedName = dirPath
            name = File(dirPath).name
        } else {
            qualifiedName = ""
            name = ""
        }
    }

    /**
     * Unlike the base [ArchLibItem.putChild], only reassigns [child]'s parent when [child] is
     * itself a filesystem node — an [ArchLibArchetype] can be listed here (for the physical
     * directory listing) without this tree claiming ownership of its logical parent, which is
     * set elsewhere (by the RM-class-tree attachment in `ArchetypeLibrary.populateItemIndex`).
     */
    override fun putChild(child: ArchLibItem) {
        require(child !== this && !hasChild(child))
        childrenList.add(child)
        childrenList.sortBy { it -> it.qualifiedName }
        if (child is ArchLibFilesysItem) {
            child.setParent(this)
        }
        resetSubtreeArtefactCount()
    }
}
