package org.splashform.archetypeLibrary

import org.splashform.aom2.model.archetype.AmmDefinitions

/**
 * Descriptor of an authored archetype in the archetype library. Converted from the Eiffel
 * `ARCH_LIB_AUTHORED_ARCHETYPE`, keeping only the `make` creation routine (read an archetype
 * found on disk). `make_legacy` (ADL 1.4) and `make_new`/`make_new_specialised` (authoring a
 * brand new archetype — an editing workflow, not a read path) are not converted.
 */
class ArchLibAuthoredArchetype(
    path: String,
    repository: ArchetypeLibrarySource,
    archThumbnail: ArchetypeThumbnail
) : ArchLibArchetype() {

    init {
        require(path.isNotEmpty())
        id = archThumbnail.archetypeId
        if (archThumbnail.isSpecialised) {
            parentRef = archThumbnail.parentArchetypeId
        }
    }

    val fileMgr: AuthArchPersistenceMgr = AuthArchPersistenceMgr(path, repository, archThumbnail)

    override val artefactType: String = AmmDefinitions.ARTEFACT_TYPE_ARCHETYPE
}
