package org.splashform.resource

import kotlinx.serialization.json.JsonElement

/**
 * Abstract informational resource/artefact created by a (usually) human author: original
 * language, translation meta-data, a description, and annotations.
 *
 * Conversion of the Eiffel `AUTHORED_RESOURCE` (a `deferred class` — ported as a Kotlin interface,
 * same reasoning as [LinguisticResource]). In the Eiffel original, `AUTHORED_ARCHETYPE` inherits
 * *both* `ARCHETYPE` and `AUTHORED_RESOURCE` (Eiffel supports multiple inheritance); Kotlin
 * doesn't, so [org.splashform.aom2.model.archetype.AuthoredArchetype] extends `Archetype` (as it
 * already did) and separately implements this interface.
 *
 * [annotations] is kept as opaque, unmodeled JSON (matching the ADL2 shredder's own treatment of
 * the `annotations`/`rm_overlay` sections) rather than a structured conversion of the Eiffel
 * `RESOURCE_ANNOTATIONS` (path-keyed free-form annotations) — deferred until there's a concrete
 * need for path-based annotation lookups.
 *
 * Not converted: `uid`/`buildUid` (simplified elsewhere in this project to plain strings living
 * directly on `AuthoredArchetype`, not part of this interface); `revisionHistory`/`isControlled`
 * (version-control territory — `REVISION_HISTORY` isn't converted).
 */
interface AuthoredResource : LinguisticResource {

    /** Translation meta-data (translator, accreditation, ...), keyed by language tag. */
    val translations: MutableMap<String, TranslationDetails>

    var description: ResourceDescription

    /** Opaque, unmodeled annotations content (see class doc) — raw JSON, not yet a structured model. */
    var annotations: JsonElement?

    override val languagesAvailable: Set<String>
        get() = setOf(originalLanguage) + translations.keys

    fun hasTranslations(): Boolean = translations.isNotEmpty()

    /** Translation details for [language], or null if there is none. */
    fun translationForLanguage(language: String): TranslationDetails? = translations[language]

    fun hasAnnotations(): Boolean = annotations != null
}
