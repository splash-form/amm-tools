package org.splashform.resource

/**
 * Partial abstract interface of a language-enabled resource.
 *
 * Conversion of the Eiffel `LINGUISTIC_RESOURCE` (a `deferred class`, i.e. an abstract class —
 * ported as a Kotlin interface so [AuthoredResource] can be mixed into a class that already has
 * an unrelated superclass, e.g. `AuthoredArchetype` extending `Archetype`).
 *
 * Not converted: `matchingLanguageTag`/`hasMatchingLanguageTag` (partial-tag matching, e.g. "es"
 * matching an available "es-CL") — no caller needs it yet, only exact lookups by full tag.
 */
interface LinguisticResource {

    /** Language in which this resource was initially authored, as a plain code, e.g. "en". */
    val originalLanguage: String

    /**
     * Total set of languages available in this resource, derived from [originalLanguage] and its
     * translations. Always includes [originalLanguage].
     */
    val languagesAvailable: Set<String>

    fun hasLanguage(language: String): Boolean = languagesAvailable.contains(language)
}
