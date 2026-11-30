package org.splashform.aom2.model.terminology

/**
 * Archetype notion of a coded term: a code plus text and description. Either may be empty, so
 * that an archetype with incomplete terms can still be built and then reported on by validation.
 * Any other items of the term (e.g. `comment`, or `adl14_code`, the ADL 1.4 code of a converted
 * term) are in [otherItems], in order.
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

        fun makeAll(code: String, text: String, description: String, otherItems: Map<String, String> = emptyMap()): ArchetypeTerm {
            require(code.isNotEmpty()) { "Code_valid" }
            return ArchetypeTerm(code, text, description).also { it -> it.otherItems.putAll(otherItems) }
        }
    }

    var code: String = code
        private set

    var text: String = text
        private set

    var description: String = description
        private set

    /** The items of the term other than its text and description, e.g. `comment`, in order. */
    val otherItems: MutableMap<String, String> = linkedMapOf()

    /** True if [other] has the same text, description and other items as this term. */
    fun hasSameContent(other: ArchetypeTerm): Boolean =
        text == other.text && description == other.description && otherItems == other.otherItems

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
        this.text = text
    }

    fun setDescription(description: String) {
        this.description = description
    }

    /** An independent copy of this term. */
    fun deepCopy(): ArchetypeTerm = makeAll(code, text, description, otherItems)

    /** An independent copy of this term, with [newCode]. */
    fun copyWithCode(newCode: String): ArchetypeTerm = makeAll(newCode, text, description, otherItems)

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
