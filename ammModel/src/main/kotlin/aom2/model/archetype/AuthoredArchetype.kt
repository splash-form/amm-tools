package org.splashform.aom2.model.archetype

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.resource.AuthoredResource
import org.splashform.resource.ResourceDescription
import org.splashform.resource.TranslationDetails

/**
 * Authored archetype abstraction: an [Archetype] plus authoring metadata (ADL/RM version,
 * description, unique/build ids, free-form other-metadata), and an [AuthoredResource] (language,
 * translations, description).
 *
 * Trimmed from the Eiffel `AUTHORED_ARCHETYPE` (311 lines): the real `uid`/`build_uid`
 * (`HIER_OBJECT_ID`, an RM identifier type) are simplified to plain strings here.
 * `make_from_other` (only used for templates) is not converted.
 *
 * The Eiffel original inherits *both* `ARCHETYPE` and `AUTHORED_RESOURCE` (Eiffel supports
 * multiple inheritance) and "undefines" `ARCHETYPE`'s `original_language`/`languages_available`
 * in favour of `AUTHORED_RESOURCE`'s own versions, which are independently stored and kept in
 * sync by its `set_original_language` calling both precursors. Kotlin can't do that, and keeping
 * two independently-settable copies of the same value in sync is a trap, not a feature — so here
 * [originalLanguage] stays a single source of truth, delegating to [Archetype.terminology], and
 * [languagesAvailable] is the union of what the terminology and the [translations] map each know
 * about.
 */
open class AuthoredArchetype protected constructor(
    archetypeId: ArchetypeHrid,
    definition: CComplexObject,
    terminology: ArchetypeTerminology,
    adlVersion: String,
    rmRelease: String
) : Archetype(archetypeId, definition, terminology), AuthoredResource {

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
            description: ResourceDescription,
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
                it.isValid = true
                it.setDifferential()
                it.description = ResourceDescription(originalLanguage = originalLanguage)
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
                it.isValid = true
                it.setDifferential()
                it.parentArchetypeId = parentId
                it.description = ResourceDescription(originalLanguage = originalLanguage)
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

    /** Semver-compatible release of the reference model this archetype was based on. */
    var rmRelease: String = rmRelease

    override var description: ResourceDescription = ResourceDescription()

    override val translations: MutableMap<String, TranslationDetails> = mutableMapOf()

    override var annotations: JsonElement? = null

    override val originalLanguage: String
        get() = terminology.originalLanguage

    override val languagesAvailable: Set<String>
        get() = terminology.languagesAvailable + translations.keys

    /** Other top-level meta-data. */
    val otherMetadata: MutableMap<String, String> = mutableMapOf()

    var isControlled: Boolean = false

    // ---------------- Duplication ----------------

    override fun deepCopy(): AuthoredArchetype =
        AuthoredArchetype(ArchetypeHrid.makeFromString(archetypeId.physicalId), definition.deepCopy(), terminology.deepCopy(), adlVersion, rmRelease)
            .also { it -> copyStateTo(it) }

    override fun copyStateTo(target: Archetype) {
        super.copyStateTo(target)
        target as AuthoredArchetype
        target.uid = uid
        target.buildUid = buildUid
        target.description = description.deepCopy()
        translations.forEach { (lang, translation) -> target.translations[lang] = translation.deepCopy() }
        // JSON elements are immutable, so can be shared with the copy
        target.annotations = annotations
        target.otherMetadata.putAll(otherMetadata)
        target.isControlled = isControlled
    }

    // ---------------- Flattening ----------------

    /**
     * As for [Archetype.overlayDifferential]; in addition, if [diff] is an [AuthoredArchetype],
     * the following items from it are used: [buildUid], [otherMetadata] (values from [diff]
     * overwrite any with the same key here; other keys are kept), and [description] (replaced).
     * As in the Eiffel original, [translations] are left as they are.
     */
    override fun overlayDifferential(diff: Archetype) {
        super.overlayDifferential(diff)
        if (diff is AuthoredArchetype) {
            // identifiers
            diff.buildUid?.let { it -> buildUid = it }

            // flatten other_metadata so that child archetype values overwrite any parent values
            // with the same key; otherwise parent key/val pairs are preserved
            diff.otherMetadata.forEach { (key, value) -> putOtherMetadataValue(key, value) }

            // replace description with differential
            description = diff.description.deepCopy()
        }
    }

    /**
     * Merge the annotations of [other], if any, into this archetype's: for each language and
     * path, annotation items of [other] replace any with the same key here, and others are
     * added. Since [annotations] is unmodelled JSON (see [AuthoredResource]), this is done as a
     * recursive merge of JSON objects, in which [other]'s values win.
     */
    fun mergeAnnotationsFrom(other: AuthoredResource) {
        val otherAnnotations = other.annotations ?: return
        annotations = annotations?.let { it -> mergeJson(it, otherAnnotations) } ?: otherAnnotations
    }

    private fun mergeJson(base: JsonElement, overlay: JsonElement): JsonElement =
        if (base is JsonObject && overlay is JsonObject) {
            JsonObject(base + overlay.mapValues { (key, value) -> base[key]?.let { it -> mergeJson(it, value) } ?: value })
        } else {
            overlay
        }

    // ---------------- Modification ----------------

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
