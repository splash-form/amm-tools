package org.splashform.aom2.model.archetype

/**
 * What an operational template is reduced to for a project (Task24): its [languages] and the
 * [terminologies] of its term bindings (`term_bindings` keys, as written in the archetypes, e.g.
 * `snomed`, `loinc`). Applied by [OperationalTemplate.filtered].
 *
 * The OPT has exactly the [languages] of the filter, as spelled there, each made from the
 * languages of an archetype that match it, ignoring case ([sources]). A language with no region
 * (`en`) is itself only. A regional variant (`en-GB`) is differential with respect to its
 * language: it is the language's terms (`en`), with the variant's own (`en-GB`) replacing them
 * where the archetype has some; so it is the language's terms alone in an archetype with no
 * variant. Terminologies are matched exactly (`SNOMED-CT` and `snomed` are two).
 */
data class OptFilter(val languages: Set<String>, val terminologies: Set<String>) {

    /**
     * The languages of the OPT made from those [available] in an archetype, keyed by language of
     * the filter, sorted, each with the languages of [available] it is made from, in the order
     * they apply: for a variant, its language (if available), then the variant (if available).
     * Languages of the filter made from none of [available] are not included.
     */
    fun sources(available: Collection<String>): Map<String, List<String>> {
        fun find(language: String): String? = available.firstOrNull { it -> it.equals(language, ignoreCase = true) }
        return languages.sorted().associateWith { it ->
            listOfNotNull(if (isVariant(it)) find(baseLanguage(it)) else null, find(it))
        }.filterValues { it -> it.isNotEmpty() }
    }

    /** True if the bindings to [terminologyId] are kept. */
    fun keepsTerminology(terminologyId: String): Boolean = terminologyId in terminologies

    companion object {
        /** The separator of a language and its region, as in `en-GB`. */
        const val REGION_SEPARATOR: Char = '-'

        /** The language of [language] without its region: `en` for `en-GB`. */
        fun baseLanguage(language: String): String = language.substringBefore(REGION_SEPARATOR)

        /** True if [language] is a regional variant, such as `en-GB`. */
        fun isVariant(language: String): Boolean = language.contains(REGION_SEPARATOR)
    }
}
