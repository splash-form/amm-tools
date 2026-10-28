package org.splashform.archetypeLibrary

import org.splashform.amm2Materializer.ArchetypeMaterializer
import org.splashform.aom2.model.archetype.AmmDefinitions
import org.splashform.aom2.model.archetype.ArchetypeHrid

/**
 * Descriptor of an authored archetype in the archetype library.
 *
 * [path] is the path of the directory archeytype_id/vN
 *
 * Converted from the Eiffel
 * `ARCH_LIB_AUTHORED_ARCHETYPE`, keeping only the `make` creation routine (read an archetype
 * found on disk). `make_legacy` (ADL 1.4) and `make_new`/`make_new_specialised` (authoring a
 * brand new archetype — an editing workflow, not a read path) are not converted.
 */
class ArchLibAuthoredArchetype(
    path: String,
    repository: ArchetypeLibrarySource,  // TODO: REMOVE
    id: ArchetypeHrid
    ) : ArchLibArchetype() {

    init {
        require(path.isNotEmpty())
        this.id = id
        // parentRef (and so isSpecialised) isn't set here: that used to come from a full header
        // parse (ArchetypeMiniParser's thumbnail), which the id-file-based directory walk in
        // ArchetypeFileSource no longer does. It needs to come from metadata.json's `specialise`
        // key instead, once something here reads shredded metadata ahead of full materialization.
    }

    val materializer: ArchetypeMaterializer = ArchetypeMaterializer(path)

    override val artefactType: String = AmmDefinitions.ARTEFACT_TYPE_ARCHETYPE
}
