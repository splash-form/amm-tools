package org.splashform.resource

/**
 * Just the language/translations part of an [AuthoredResource]: the ADL2 `language` section
 * of an archetype.
 *
 * Conversion of the Eiffel `LANGUAGE_TRANSLATIONS` — a helper class holding only the
 * `original_language`/`translations` pair, used to move that pair as a unit between the ODIN
 * `language` section and an [AuthoredResource].
 */
class LanguageTranslations {

    /** Plain language code of the language this resource was originally authored in, e.g. "en". */
    var originalLanguage: String = ""

    /** Translation meta-data, keyed by language tag. */
    val translations: MutableMap<String, TranslationDetails> = mutableMapOf()

    fun addNewTranslation(language: String) {
        require(language.isNotEmpty()) { "Language_valid" }
        require(!translations.containsKey(language)) { "Language_not_already_present" }
        translations[language] = TranslationDetails(language)
    }
}
