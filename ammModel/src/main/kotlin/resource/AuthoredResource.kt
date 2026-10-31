package org.splashform.resource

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
 * Not converted: `uid`/`buildUid` (simplified elsewhere in this project to plain strings living
 * directly on `AuthoredArchetype`, not part of this interface); `revisionHistory`/`isControlled`
 * (version-control territory — `REVISION_HISTORY` isn't converted).
 */
interface AuthoredResource : LinguisticResource {

    /** Translation meta-data (translator, accreditation, ...), keyed by language tag. */
    val translations: MutableMap<String, TranslationDetails>

    var description: ResourceDescription

    /**
     * Annotations, keyed by language. Annotations may be present for only one or some languages;
     * if they are present for more than one, the structures must match.
     */
    var annotations: ResourceAnnotations?

    // ---------------- Access ----------------

    override val languagesAvailable: Set<String>
        get() = setOf(originalLanguage) + translations.keys

    /** Translation details for [language], or null if there is none. */
    fun translationForLanguage(language: String): TranslationDetails? = translations[language]

    /** Annotations for [lang] at [path], or null if there are none. */
    fun annotationsAtPath(lang: String, path: String): Map<String, String>? = annotations?.annotationsAtPathInLang(lang, path)

    // ---------------- Status Report ----------------

    fun hasTranslations(): Boolean = translations.isNotEmpty()

    fun hasAnnotations(): Boolean = annotations != null

    /** True if [path] is found in [annotations] for [lang]. */
    fun hasAnnotationsAtPath(lang: String, path: String): Boolean = annotations?.hasAnnotationAtPath(lang, path) == true

    // ---------------- Modification ----------------

    /** Merge [values] into the annotations for [lang] at [path], replacing any with the same key. */
    fun mergeAnnotations(lang: String, path: String, values: Map<String, String>) {
        (annotations ?: ResourceAnnotations().also { it -> annotations = it }).mergeAnnotationItems(lang, path, values)
    }

    /** Merge the annotations, if any, of [other] into these. */
    fun mergeAnnotationsFromResource(other: AuthoredResource) {
        val otherAnnotations = other.annotations ?: return
        annotations?.merge(otherAnnotations) ?: run { annotations = otherAnnotations.deepCopy() }
    }
}
