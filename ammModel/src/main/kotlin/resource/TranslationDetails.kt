package org.splashform.resource

/**
 * Resource translation meta-data: who translated a resource into [language], and how.
 *
 * Conversion of the Eiffel `TRANSLATION_DETAILS`.
 */
class TranslationDetails(language: String) {

    companion object {
        const val UNKNOWN_VALUE: String = "????"
    }

    init {
        require(language.isNotEmpty()) { "Language_valid" }
    }

    /** Language of this translation. */
    val language: String = language

    /** Translator name and other demographic details; empty until set, as in the Eiffel original. */
    val author: MutableMap<String, String> = mutableMapOf()

    /** Accreditation of the translator, usually a national translators' association id. */
    var accreditation: String? = null
        private set

    /** Any other meta-data about the translation. */
    val otherDetails: MutableMap<String, String> = mutableMapOf()

    /** An independent copy of these details. */
    fun deepCopy(): TranslationDetails = TranslationDetails(language).also { copy ->
        copy.author.clear()
        copy.author.putAll(author)
        copy.accreditation = accreditation
        copy.otherDetails.putAll(otherDetails)
    }

    fun putAuthorItem(key: String, value: String) {
        require(key.isNotEmpty()) { "Key_valid" }
        require(value.isNotEmpty()) { "Value_valid" }
        author[key] = value
    }

    fun removeAuthorItem(key: String) {
        require(author.containsKey(key)) { "Key_valid" }
        author.remove(key)
    }

    fun setAccreditation(accreditation: String) {
        require(accreditation.isNotEmpty()) { "Accreditation_valid" }
        this.accreditation = accreditation
    }

    fun clearAccreditation() {
        accreditation = null
    }

    fun putOtherDetailsItem(key: String, value: String) {
        require(key.isNotEmpty()) { "Key_valid" }
        require(value.isNotEmpty()) { "Value_valid" }
        otherDetails[key] = value
    }

    fun removeOtherDetailsItem(key: String) {
        require(otherDetails.containsKey(key)) { "Key_valid" }
        otherDetails.remove(key)
    }
}
