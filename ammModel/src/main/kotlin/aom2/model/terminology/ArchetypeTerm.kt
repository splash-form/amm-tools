package org.splashform.ammModel.aom2.model.terminology

/**
 * Archetype notion of a coded term: a code plus text and description.
 */
class ArchetypeTerm private constructor(code: String, text: String, description: String) {

    companion object {
        const val UNKNOWN_VALUE: String = "-"
        const val TEXT_KEY: String = "text"
        const val DESCRIPTION_KEY: String = "description"
        val KEYS: List<String> = listOf(TEXT_KEY, DESCRIPTION_KEY)

        fun make(code: String): ArchetypeTerm {
            require(code.isNotEmpty()) { "Code_valid" }
            return ArchetypeTerm(code, UNKNOWN_VALUE, UNKNOWN_VALUE)
        }

        fun makeAll(code: String, text: String, description: String): ArchetypeTerm {
            require(code.isNotEmpty()) { "Code_valid" }
            require(text.isNotEmpty()) { "Text_valid" }
            require(description.isNotEmpty()) { "Description_valid" }
            return ArchetypeTerm(code, text, description)
        }
    }

    var code: String = code
        private set

    var text: String = text
        private set

    var description: String = description
        private set

    fun item(key: String): String? {
        require(hasKey(key)) { "has_key" }
        return when (key) {
            TEXT_KEY -> text
            DESCRIPTION_KEY -> description
            else -> null
        }
    }

    fun hasKey(key: String): Boolean = KEYS.contains(key)

    fun setValue(value: String, key: String) {
        require(hasKey(key)) { "has_key" }
        when (key) {
            TEXT_KEY -> text = value
            DESCRIPTION_KEY -> description = value
        }
    }

    fun setCode(code: String) {
        require(code.isNotEmpty()) { "Code_valid" }
        this.code = code
    }

    fun setText(text: String) {
        require(text.isNotEmpty()) { "Text_valid" }
        this.text = text
    }

    fun setDescription(description: String) {
        require(description.isNotEmpty()) { "Description_valid" }
        this.description = description
    }

    /**
     * A new term with the same code, text/description prefixed with '*' and suffixed with
     * "(lang)" — an obvious placeholder for translation.
     */
    fun createTranslatedTerm(lang: String): ArchetypeTerm {
        require(lang.isNotEmpty()) { "Lang_valid" }
        return makeAll(code, "*$text($lang)", "*$description($lang)")
    }

    /**
     * A new term with [newCode], text/description wrapped in '!' to indicate that it needs to
     * be edited.
     */
    fun createDerivedTerm(newCode: String): ArchetypeTerm {
        require(newCode.isNotEmpty()) { "Code_valid" }
        return makeAll(newCode, "!$text!", "!$description!")
    }
}
