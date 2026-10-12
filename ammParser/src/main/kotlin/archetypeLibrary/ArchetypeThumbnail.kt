package org.splashform.archetypeLibrary

import org.splashform.aom2.model.archetype.AmmDefinitions
import org.splashform.aom2.model.archetype.ArchetypeHrid

/**
 * A thumbnail version of an archetype, built by [ArchetypeMiniParser] from just its header,
 * sufficient to build the archetype directory. Converted from the Eiffel `ARCHETYPE_THUMBNAIL`.
 *
 * ADL 1.4 support (`is_legacy`, and the Eiffel original's `adl_14_version` fallback when
 * [adlVersion] isn't a recognised standard version) is not converted — this toolchain only
 * handles ADL2 archetypes so far.
 */
class ArchetypeThumbnail(
    val adlVersion: String,
    id: String,
    val artefactType: String,
    val isDifferential: Boolean,
    val isGenerated: Boolean
) {
    val archetypeId: ArchetypeHrid = ArchetypeHrid.makeFromString(id)

    /** Id of the specialisation parent of this archetype, if any. */
    var parentArchetypeId: String? = null

    var otherDetails: Map<String, String>? = null

    /** True if [artefactType] is any type other than archetype. */
    val isTemplate: Boolean
        get() = artefactType == AmmDefinitions.ARTEFACT_TYPE_TEMPLATE

    /** True if a 'specialise' statement with a parent archetype id was found. */
    val isSpecialised: Boolean
        get() = parentArchetypeId != null

    /** True if the differential form was generated. */
    val differentialGenerated: Boolean
        get() = isDifferential && isGenerated
}
