package org.splashform.resource

/**
 * Language-specific detail of a resource description. When a resource is translated for use in
 * another language environment, each `ResourceDescriptionItem` is copied and translated into the
 * new language (see [translatedCopy]).
 *
 * Conversion of the Eiffel `RESOURCE_DESCRIPTION_ITEM`. This has no `copyright` property — the
 * real Eiffel class doesn't have one either (only [ResourceDescription] does).
 *
 * [purpose] may be empty, as it is in early-stage (draft) resources; whether that is acceptable
 * is up to whoever builds the item.
 */
class ResourceDescriptionItem(language: String, purpose: String) {

    companion object {
        const val DEFAULT_PURPOSE: String = "???"
    }

    init {
        require(language.isNotEmpty()) { "Lang_valid" }
    }

    /** Language of this item. */
    val language: String = language

    /** Purpose of the archetype. */
    var purpose: String = purpose
        private set

    /** Description of the uses of the archetype, i.e. contexts in which it could be used. */
    var use: String = ""
        private set

    /** Keywords which characterise this archetype, used e.g. for indexing and searching. */
    val keywords: MutableList<String> = mutableListOf()

    /** Description of any misuses of the archetype, i.e. contexts in which it should not be used. */
    var misuse: String = ""
        private set

    /** URIs of precursor resources of the archetype, e.g. a natural language document. */
    val originalResourceUri: MutableMap<String, String> = mutableMapOf()

    /** Additional language-sensitive archetype meta-data, as name/value pairs. */
    val otherDetails: MutableMap<String, String> = mutableMapOf()

    /** An independent copy of this item. */
    fun deepCopy(): ResourceDescriptionItem = ResourceDescriptionItem(language, purpose).also { copy ->
        copy.use = use
        copy.keywords.addAll(keywords)
        copy.misuse = misuse
        copy.originalResourceUri.putAll(originalResourceUri)
        copy.otherDetails.putAll(otherDetails)
    }

    fun setPurpose(purpose: String) {
        this.purpose = purpose
    }

    fun setUse(use: String) {
        require(use.isNotEmpty()) { "Use_valid" }
        this.use = use
    }

    fun clearUse() {
        use = ""
    }

    fun setMisuse(misuse: String) {
        require(misuse.isNotEmpty()) { "Misuse_valid" }
        this.misuse = misuse
    }

    fun clearMisuse() {
        misuse = ""
    }

    fun addKeyword(keyword: String) {
        require(keyword.isNotEmpty()) { "Keyword_valid" }
        require(!keywords.contains(keyword)) { "Keyword_not_already_present" }
        keywords.add(keyword)
    }

    fun removeKeyword(keyword: String) {
        require(keywords.contains(keyword)) { "Has_keyword" }
        keywords.remove(keyword)
    }

    fun putOriginalResourceUriItem(key: String, value: String) {
        require(key.isNotEmpty()) { "Key_valid" }
        require(value.isNotEmpty()) { "Value_valid" }
        originalResourceUri[key] = value
    }

    fun removeOriginalResourceUriItem(key: String) {
        require(originalResourceUri.containsKey(key)) { "Key_valid" }
        originalResourceUri.remove(key)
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

    /**
     * A copy of this item translated into [language], with every string field prefixed with '*'
     * and suffixed with "($language)" — an obvious placeholder for translation, matching the
     * Eiffel original's convention.
     */
    fun translatedCopy(language: String): ResourceDescriptionItem {
        require(language != this.language) { "Different_language" }
        val prefix = "*"
        val suffix = "($language)"
        return ResourceDescriptionItem(language, prefix + purpose + suffix).also { copy ->
            if (use.isNotEmpty()) copy.setUse(prefix + use + suffix)
            if (misuse.isNotEmpty()) copy.setMisuse(prefix + misuse + suffix)
            keywords.forEach { keyword -> copy.addKeyword(prefix + keyword + suffix) }
            originalResourceUri.forEach { (key, value) -> copy.putOriginalResourceUriItem(prefix + key + suffix, value) }
            otherDetails.forEach { (key, value) -> copy.putOtherDetailsItem(prefix + key + suffix, prefix + value + suffix) }
        }
    }
}
