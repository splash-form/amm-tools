package org.splashform.ammModel.aom2.model.archetype

import org.splashform.ammModel.aom2.model.constraint.CComplexObject
import org.splashform.ammModel.aom2.model.description.ArchetypeDescription
import org.splashform.ammModel.aom2.model.terminology.ArchetypeTerminology

/**
 * Authored archetype abstraction: an [Archetype] plus authoring metadata (ADL/RM version,
 * description, unique/build ids, free-form other-metadata).
 *
 * Trimmed from the Eiffel `AUTHORED_ARCHETYPE` (311 lines): the `AUTHORED_RESOURCE` fields this
 * inherits in the original — `translations`, `annotations`, and the real `uid`/`build_uid`
 * (`HIER_OBJECT_ID`, an RM identifier type) — are not converted; `uid`/`buildUid` are
 * simplified to plain strings here. `overlayDifferential` (flattener-restricted in the
 * original) and `make_from_other` (deep-copy duplication) are likewise not converted —
 * both are flattener/phase-3 territory.
 */
open class AuthoredArchetype protected constructor(
    archetypeId: ArchetypeHrid,
    definition: CComplexObject,
    terminology: ArchetypeTerminology,
    adlVersion: String,
    rmRelease: String
) : Archetype(archetypeId, definition, terminology) {

    companion object {
        /** A plausible-looking default; the Eiffel original derives this from `OPENEHR_VERSION`, not converted here. */
        const val LATEST_ADL_VERSION: String = "2.3.0"

        /** Make from pieces, typically obtained by parsing. */
        fun make(
            adlVersion: String,
            rmRelease: String,
            archetypeId: ArchetypeHrid,
            uid: String?,
            buildUid: String?,
            description: ArchetypeDescription,
            definition: CComplexObject,
            terminology: ArchetypeTerminology
        ): AuthoredArchetype =
            AuthoredArchetype(archetypeId, definition, terminology, adlVersion, rmRelease).also {
                it.uid = uid
                it.buildUid = buildUid
                it.description = description
            }

        /** Make a new differential-form archetype. */
        fun makeEmptyDifferential(archetypeId: ArchetypeHrid, rmRelease: String, originalLanguage: String): AuthoredArchetype {
            val terminology = ArchetypeTerminology.makeDifferentialEmpty(originalLanguage, 0)
            val definition = CComplexObject(archetypeId.rmClass, terminology.conceptCode)
            return AuthoredArchetype(archetypeId, definition, terminology, LATEST_ADL_VERSION, rmRelease).also {
                it.setIsValid()
                it.setDifferential()
                it.description = ArchetypeDescription()
            }
        }

        /** Make a new differential-form archetype as a child of [parentId]. */
        fun makeEmptyDifferentialChild(
            specDepth: Int,
            archetypeId: ArchetypeHrid,
            parentId: String,
            rmRelease: String,
            originalLanguage: String
        ): AuthoredArchetype {
            val terminology = ArchetypeTerminology.makeDifferentialEmpty(originalLanguage, specDepth)
            val definition = CComplexObject(archetypeId.rmClass, terminology.conceptCode)
            return AuthoredArchetype(archetypeId, definition, terminology, LATEST_ADL_VERSION, rmRelease).also {
                it.setIsValid()
                it.setDifferential()
                it.setParentArchetypeId(parentId)
                it.description = ArchetypeDescription()
            }
        }

        /** A default, empty differential authored archetype of RM type ENTRY. */
        fun default(): AuthoredArchetype = makeEmptyDifferential(ArchetypeHrid.makeDefault(), "1.0.0", DEFAULT_LANGUAGE)
    }

    /** Unique identifier of this archetype artefact instance. Simplified to a plain string (see class doc). */
    var uid: String? = null
        private set

    /** Identifier of the current revision/snapshot of this artefact. Simplified to a plain string. */
    var buildUid: String? = null
        private set

    /** Semver-compatible version of ADL/AOM used in this archetype. */
    var adlVersion: String = adlVersion
        private set

    /** Semver-compatible release of the reference model this archetype was based on. */
    var rmRelease: String = rmRelease
        private set

    var description: ArchetypeDescription = ArchetypeDescription()
        private set

    /** Other top-level meta-data. */
    val otherMetadata: MutableMap<String, String> = mutableMapOf()

    var isControlled: Boolean = false
        private set

    fun setIsControlled(value: Boolean) {
        isControlled = value
    }

    fun setAdlVersion(version: String) {
        adlVersion = version
    }

    fun setRmRelease(version: String) {
        rmRelease = version
    }

    fun setBuildUid(buildUid: String) {
        this.buildUid = buildUid
    }

    fun setDescription(description: ArchetypeDescription) {
        this.description = description
    }

    fun setOtherMetadata(metadata: Map<String, String>) {
        otherMetadata.clear()
        otherMetadata.putAll(metadata)
    }

    /** Add [key]/[value] to [otherMetadata], overwriting any existing value for [key]. */
    fun putOtherMetadataValue(key: String, value: String) {
        otherMetadata[key] = value
    }

    /** Add a flag-style meta-data item (value "true"), overwriting any existing value for [key]. */
    fun putOtherMetadataFlag(key: String) {
        putOtherMetadataValue(key, "true")
    }
}
