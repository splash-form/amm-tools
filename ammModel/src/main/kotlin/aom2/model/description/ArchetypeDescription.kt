package org.splashform.ammModel.aom2.model.description

/**
 * Archetype meta-data: authorship, lifecycle state, and per-language descriptive details.
 */
class ArchetypeDescription(originalAuthorName: String = DEFAULT_ORIGINAL_AUTHOR) {

    companion object {
        const val DEFAULT_LIFECYCLE_STATE: String = "initial"
        const val DEFAULT_ORIGINAL_AUTHOR: String = "unknown"
    }

    init {
        require(originalAuthorName.isNotEmpty()) { "An_author_name_exists" }
    }

    /** Original author of this archetype, with all relevant details, including organisation. */
    val originalAuthor: MutableMap<String, String> = mutableMapOf("name" to originalAuthorName)

    /** URI of the archetype package. */
    var archetypePackageUri: String? = null
        private set

    /** Descriptive details, keyed by language. */
    val details: MutableMap<String, ArchetypeDescriptionItem> = mutableMapOf()

    /**
     * Lifecycle state of the archetype. Includes states such as submitted, experimental,
     * awaiting_approval, approved, superseded, obsolete. The state machine is defined by the
     * archetype system, not fixed here.
     */
    var lifecycleState: String = DEFAULT_LIFECYCLE_STATE
        private set

    val otherContributors: MutableList<String> = mutableListOf()

    val otherDetails: MutableMap<String, String> = mutableMapOf()

    /** Details for [language], or null if there are none. */
    fun detailsForLang(language: String): ArchetypeDescriptionItem? {
        require(language.isNotEmpty()) { "Lang_valid" }
        return details[language]
    }

    fun addOriginalAuthorItem(key: String, value: String) {
        require(key.isNotEmpty()) { "Key_valid" }
        require(value.isNotEmpty()) { "Value_valid" }
        originalAuthor[key] = value
    }

    fun clearOriginalAuthor() {
        originalAuthor.clear()
    }

    fun addOtherContributor(contributor: String) {
        require(contributor.isNotEmpty()) { "Contributor_valid" }
        otherContributors.add(contributor)
    }

    fun clearOtherContributors() {
        otherContributors.clear()
    }

    fun setArchetypePackageUri(uri: String) {
        require(uri.isNotEmpty()) { "Uri_valid" }
        archetypePackageUri = uri
    }

    fun setLifecycleState(lifecycleState: String) {
        require(lifecycleState.isNotEmpty()) { "Lifecycle_state_valid" }
        this.lifecycleState = lifecycleState
    }

    fun addDetail(language: String, value: ArchetypeDescriptionItem) {
        require(language.isNotEmpty()) { "Key_valid" }
        require(value.language == language) { "Value_valid" }
        details[language] = value
    }

    fun clearDetails() {
        details.clear()
    }

    fun addOtherDetail(key: String, value: String) {
        require(key.isNotEmpty()) { "Key_valid" }
        require(value.isNotEmpty()) { "Value_valid" }
        otherDetails[key] = value
    }

    fun clearOtherDetails() {
        otherDetails.clear()
    }
}
