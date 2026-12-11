package org.splashform.aom2.model.archetype

import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.resource.ResourceAnnotations

/**
 * An artefact of archetype form ([Archetyped]) in its own right: with its identifiers ([uid],
 * [buildUid]), the versions of ADL and of the reference model it is based on ([adlVersion],
 * [rmRelease]), and its [annotations]. The parent of [AuthoredArchetype] (which adds the
 * authoring metadata: description, translations, other metadata) and of [OperationalTemplate]
 * (a generated, read-only artefact, which has none).
 */
abstract class ArchetypedArtefact protected constructor(
    adlVersion: String,
    rmRelease: String,
    archetypeId: ArchetypeHrid,
    definition: CComplexObject,
    terminology: ArchetypeTerminology
) : Archetyped(archetypeId, definition, terminology) {

    /** Unique identifier of this archetype artefact instance. Simplified to a plain string (see [AuthoredArchetype]). */
    var uid: String? = null
        private set

    /** Identifier of the current revision/snapshot of this artefact. Simplified to a plain string. */
    var buildUid: String? = null
        private set

    /** Semver-compatible version of ADL/AOM used in this archetype. */
    var adlVersion: String = adlVersion

    /** Semver-compatible release of the reference model this archetype was based on. */
    var rmRelease: String = rmRelease

    /**
     * Annotations, keyed by language. Annotations may be present for only one or some languages;
     * if they are present for more than one, the structures must match.
     */
    var annotations: ResourceAnnotations? = null

    /** Set the identifiers supplied to the `make` functions of this class and its descendants. */
    protected fun initialiseArtefact(uid: String?, buildUid: String?) {
        this.uid = uid
        this.buildUid = buildUid
    }

    // ---------------- Duplication ----------------

    override fun copyStateTo(target: Archetyped) {
        super.copyStateTo(target)
        copyArtefactStateTo(target as ArchetypedArtefact)
    }

    /**
     * Copy the state of this class (not of a descendant) to [target]: [uid], [buildUid] and
     * [annotations] ([adlVersion] and [rmRelease] are given to its constructor). With
     * [copyArchetypedStateTo], what [OperationalTemplate.makeFromOther] copies from a template.
     */
    internal fun copyArtefactStateTo(target: ArchetypedArtefact) {
        target.uid = uid
        target.buildUid = buildUid
        target.annotations = annotations?.deepCopy()
    }

    // ---------------- Flattening ----------------

    /**
     * As for [Archetyped.overlayDifferential]; in addition, if [diff] is an [ArchetypedArtefact],
     * its [buildUid], if it has one.
     */
    override fun overlayDifferential(diff: Archetyped) {
        super.overlayDifferential(diff)
        if (diff is ArchetypedArtefact)
            diff.buildUid?.let { it -> buildUid = it }
    }
}
