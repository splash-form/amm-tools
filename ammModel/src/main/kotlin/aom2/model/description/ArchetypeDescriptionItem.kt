package org.splashform.ammModel.aom2.model.description

/**
 * Archetype meta-data details for one language.
 */
class ArchetypeDescriptionItem(language: String, purpose: String) {

    companion object {
        const val DEFAULT_LANGUAGE: String = "en"
    }

    init {
        require(language.isNotEmpty()) { "Lang_valid" }
        require(purpose.isNotEmpty()) { "Purpose_valid" }
    }

    /** Language of this item. */
    var language: String = language
        private set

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

    /** Rights over the archetype as a knowledge resource; usually copyright and/or licence to use. */
    var copyright: String = ""
        private set

    /** URIs of precursor resources of the archetype, e.g. a natural language document. */
    val originalResourceUri: MutableMap<String, String> = mutableMapOf()

    /** Additional language-sensitive archetype meta-data, as name/value pairs. */
    val otherDetails: MutableMap<String, String> = mutableMapOf()

    fun setPurpose(purpose: String) {
        require(purpose.isNotEmpty()) { "Purpose_valid" }
        this.purpose = purpose
    }

    fun setUse(use: String) {
        require(use.isNotEmpty()) { "Use_valid" }
        this.use = use
    }

    fun setMisuse(misuse: String) {
        require(misuse.isNotEmpty()) { "Misuse_valid" }
        this.misuse = misuse
    }

    fun setCopyright(copyright: String) {
        require(copyright.isNotEmpty()) { "Copyright_valid" }
        this.copyright = copyright
    }

    fun addKeyword(keyword: String) {
        require(keyword.isNotEmpty()) { "Contributor_valid" }
        keywords.add(keyword)
    }

    fun clearKeywords() {
        keywords.clear()
    }

    fun addOtherDetail(key: String, value: String) {
        require(key.isNotEmpty()) { "Key_valid" }
        require(value.isNotEmpty()) { "Value_valid" }
        otherDetails[key] = value
    }

    fun clearOtherDetails() {
        otherDetails.clear()
    }

    fun addOriginalResourceUri(key: String, value: String) {
        require(key.isNotEmpty()) { "Key_valid" }
        require(value.isNotEmpty()) { "Value_valid" }
        originalResourceUri[key] = value
    }

    fun clearOriginalResourceUri() {
        originalResourceUri.clear()
    }
}
