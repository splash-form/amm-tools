package org.splashform.aom2.model.archetype

import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.resource.AuthoredResource
import org.splashform.resource.ResourceDescription
import org.splashform.resource.TranslationDetails

/**
 * Authored archetype abstraction: an [Archetyped] plus authoring metadata (ADL/RM version,
 * description, unique/build ids, free-form other-metadata), and an [AuthoredResource] (language,
 * translations, description).
 *
 * Trimmed from the Eiffel `AUTHORED_ARCHETYPE` (311 lines): the real `uid`/`build_uid`
 * (`HIER_OBJECT_ID`, an RM identifier type) are simplified to plain strings here.
 * `make_from_other` (only used for templates) is [Template.makeFromOther] and
 * [OperationalTemplate.makeFromOther].
 *
 * The Eiffel original inherits *both* `ARCHETYPE` and `AUTHORED_RESOURCE` (Eiffel supports
 * multiple inheritance) and "undefines" `ARCHETYPE`'s `original_language`/`languages_available`
 * in favour of `AUTHORED_RESOURCE`'s own versions, which are independently stored and kept in
 * sync by its `set_original_language` calling both precursors. Kotlin can't do that, and keeping
 * two independently-settable copies of the same value in sync is a trap, not a feature — so here
 * [originalLanguage] stays a single source of truth, delegating to [Archetyped.terminology], and
 * [languagesAvailable] is the union of what the terminology and the [translations] map each know
 * about.
 */
open class AuthoredArchetype protected constructor(
    archetypeId: ArchetypeHrid,
    definition: CComplexObject,
    terminology: ArchetypeTerminology,
    adlVersion: String,
    rmRelease: String
) : ArchetypedArtefact(adlVersion, rmRelease, archetypeId, definition, terminology), AuthoredResource {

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
            AuthoredArchetype(archetypeId, definition, terminology, adlVersion, rmRelease).also { it ->
                it.initialiseAuthored(uid, buildUid, description)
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

    override var description: ResourceDescription = ResourceDescription()

    override val translations: MutableMap<String, TranslationDetails> = mutableMapOf()

    override val originalLanguage: String
        get() = terminology.originalLanguage

    override val languagesAvailable: Set<String>
        get() = terminology.languagesAvailable + translations.keys

    /** Other top-level meta-data. */
    val otherMetadata: MutableMap<String, String> = mutableMapOf()

    var isControlled: Boolean = false

    /** Set the authoring items supplied to the `make` functions of this class and its descendants. */
    protected fun initialiseAuthored(uid: String?, buildUid: String?, description: ResourceDescription) {
        initialiseArtefact(uid, buildUid)
        this.description = description
    }

    // ---------------- Duplication ----------------

    override fun deepCopy(): AuthoredArchetype =
        AuthoredArchetype(ArchetypeHrid.makeFromString(archetypeId.physicalId), definition.deepCopy(), terminology.deepCopy(), adlVersion, rmRelease)
            .also { it -> copyStateTo(it) }

    override fun copyStateTo(target: Archetyped) {
        super.copyStateTo(target)
        target as AuthoredArchetype
        target.description = description.deepCopy()
        translations.forEach { (lang, translation) -> target.translations[lang] = translation.deepCopy() }
        target.otherMetadata.putAll(otherMetadata)
        target.isControlled = isControlled
    }

    // ---------------- Flattening ----------------

    /**
     * As for [ArchetypedArtefact.overlayDifferential]; in addition, if [diff] is an [AuthoredArchetype],
     * the following items from it are used: [otherMetadata] (values from [diff]
     * overwrite any with the same key here; other keys are kept), and [description] (replaced).
     * As in the Eiffel original, [translations] are left as they are.
     */
    override fun overlayDifferential(diff: Archetyped) {
        super.overlayDifferential(diff)
        if (diff is AuthoredArchetype) {
            // flatten other_metadata so that child archetype values overwrite any parent values
            // with the same key; otherwise parent key/val pairs are preserved
            diff.otherMetadata.forEach { (key, value) -> putOtherMetadataValue(key, value) }

            // replace description with differential
            description = diff.description.deepCopy()
        }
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
