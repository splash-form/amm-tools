package org.splashform.aom2.model.archetype

import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.resource.ResourceDescription

/**
 * Source template: an authored archetype that specialises another archetype, and which may have
 * template overlays ([TemplateOverlay]) used by `use_archetype` nodes in its definition, and
 * defined in the same source artefact. Converted from the Eiffel `TEMPLATE`.
 *
 * The overlays themselves are separate archetypes in the library; this class only records their
 * ids, in [overlays].
 */
open class Template protected constructor(
    archetypeId: ArchetypeHrid,
    definition: CComplexObject,
    terminology: ArchetypeTerminology,
    adlVersion: String,
    rmRelease: String
) : AuthoredArchetype(archetypeId, definition, terminology, adlVersion, rmRelease) {

    companion object {
        /** Make from pieces, typically obtained by parsing. */
        fun make(
            adlVersion: String,
            rmRelease: String,
            archetypeId: ArchetypeHrid,
            uid: String?,
            buildUid: String?,
            description: ResourceDescription,
            definition: CComplexObject,
            terminology: ArchetypeTerminology
        ): Template =
            Template(archetypeId, definition, terminology, adlVersion, rmRelease).also { it ->
                it.initialiseAuthored(uid, buildUid, description)
            }

        /**
         * A template made as a copy of [other], typically the flat parent of a template being
         * flattened. [overlays] is not copied, since it is not a part of [AuthoredArchetype].
         */
        fun makeFromOther(other: AuthoredArchetype): Template =
            Template(
                ArchetypeHrid.makeFromString(other.archetypeId.physicalId), other.definition.deepCopy(),
                other.terminology.deepCopy(), other.adlVersion, other.rmRelease
            ).also { it -> other.copyStateTo(it) }
    }

    // ---------------- Access ----------------

    /** Ids of the overlay archetypes defined in this template. */
    val overlays: MutableList<String> = mutableListOf()

    // ---------------- Modification ----------------

    fun clearOverlays() {
        overlays.clear()
    }

    fun addOverlay(overlayId: String) {
        overlays.add(overlayId)
    }

    fun setOverlays(overlayIds: List<String>) {
        overlays.clear()
        overlays.addAll(overlayIds)
    }

    // ---------------- Duplication ----------------

    override fun deepCopy(): Template =
        Template(ArchetypeHrid.makeFromString(archetypeId.physicalId), definition.deepCopy(),
            terminology.deepCopy(), adlVersion, rmRelease).also { it -> copyStateTo(it) }

    override fun copyStateTo(target: Archetyped) {
        super.copyStateTo(target)
        if (target is Template)
            target.setOverlays(overlays)
    }
}
