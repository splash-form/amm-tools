package org.splashform.resource

/**
 * Resource descriptive meta-data: authorship, lifecycle state, licensing/custodianship, and
 * per-language descriptive details.
 *
 * Conversion of the Eiffel `RESOURCE_DESCRIPTION`. Used directly by
 * [org.splashform.aom2.model.archetype.AuthoredArchetype] (which implements [AuthoredResource]);
 * this superseded and replaced an earlier, smaller `ArchetypeDescription` that was missing
 * `originalNamespace`/`originalPublisher`/`custodianNamespace`/`custodianOrganisation`/
 * `copyright`/`licence`/`references`/`ipAcknowledgements`/`conversionDetails`, and used a wrong
 * default lifecycle state of `"initial"` — the real default, per `ResourceDefinitions`, is
 * `"unmanaged"`.
 *
 * Not converted: `parentResource` (a back-reference to the owning [AuthoredResource], used only
 * to support an invariant cross-check — validator/invariant territory, not core structure).
 */
class ResourceDescription(originalAuthorName: String = DEFAULT_ORIGINAL_AUTHOR, originalLanguage: String = DEFAULT_LANGUAGE) {

    companion object {
        const val DEFAULT_ORIGINAL_AUTHOR: String = "????"
        const val DEFAULT_LANGUAGE: String = "en"
    }

    init {
        require(originalAuthorName.isNotEmpty()) { "An_author_name_exists" }
        require(originalLanguage.isNotEmpty()) { "Language_valid" }
    }

    /** Original author of this resource, with all relevant details, including organisation. */
    val originalAuthor: MutableMap<String, String> = mutableMapOf("name" to originalAuthorName)

    /** A copy of the parent [AuthoredResource]'s original language (plain code, e.g. "en"). */
    var originalLanguage: String = originalLanguage
        private set

    /** Original namespace of this resource as a reverse domain name. */
    var originalNamespace: String = ""
        private set

    /** Original publisher of this resource as a string name. */
    var originalPublisher: String = ""
        private set

    /** Namespace of the current custodian organisation of this resource, as a reverse domain name. */
    var custodianNamespace: String = ""
        private set

    /** Current custodian organisation of this resource, as a string name. */
    var custodianOrganisation: String = ""
        private set

    /** Rights over the resource as a knowledge resource; usually copyright and/or licence to use. */
    var copyright: String = ""
        private set

    /** Licence for this resource, if any, typically a short phrase with an embedded URL. */
    var licence: String = ""
        private set

    /** IP acknowledgements, keyed by the tag name of the IP being acknowledged. */
    val ipAcknowledgements: MutableMap<String, String> = mutableMapOf()

    /** Tagged list of conversion information, where applicable. */
    val conversionDetails: MutableMap<String, String> = mutableMapOf()

    /** Translatable descriptive details, keyed by language. */
    val details: MutableMap<String, ResourceDescriptionItem> = mutableMapOf()

    /** Other contributors to the resource, typically listed in "name <email>" form. */
    val otherContributors: MutableList<String> = mutableListOf()

    val references: MutableMap<String, String> = mutableMapOf()

    val otherDetails: MutableMap<String, String> = mutableMapOf()

    /** URI of the resource package. */
    var resourcePackageUri: String? = null
        private set

    /**
     * Lifecycle state of the resource. Includes states such as unmanaged, in_development,
     * release_candidate, published, deprecated, rejected (see [ResourceDefinitions]).
     */
    var lifecycleState: String = ResourceDefinitions.INITIAL_RESOURCE_LIFECYCLE_STATE
        private set

    /** An independent copy of this description. */
    fun deepCopy(): ResourceDescription = ResourceDescription(originalLanguage = originalLanguage).also { copy ->
        copy.originalAuthor.clear()
        copy.originalAuthor.putAll(originalAuthor)
        copy.originalNamespace = originalNamespace
        copy.originalPublisher = originalPublisher
        copy.custodianNamespace = custodianNamespace
        copy.custodianOrganisation = custodianOrganisation
        copy.copyright = copyright
        copy.licence = licence
        copy.ipAcknowledgements.putAll(ipAcknowledgements)
        copy.conversionDetails.putAll(conversionDetails)
        details.forEach { (lang, item) -> copy.details[lang] = item.deepCopy() }
        copy.otherContributors.addAll(otherContributors)
        copy.references.putAll(references)
        copy.otherDetails.putAll(otherDetails)
        copy.resourcePackageUri = resourcePackageUri
        copy.lifecycleState = lifecycleState
    }

    /** All languages found in [details]. */
    val languages: Set<String>
        get() = details.keys

    fun detailForLanguage(language: String): ResourceDescriptionItem? = details[language]

    fun detailForOriginalLanguage(): ResourceDescriptionItem? = details[originalLanguage]

    fun hasIpAcknowledgements(key: String): Boolean = ipAcknowledgements.containsKey(key)

    fun hasConversionDetails(key: String): Boolean = conversionDetails.containsKey(key)

    fun putOriginalAuthorItem(key: String, value: String) {
        require(key.isNotEmpty()) { "Key_valid" }
        require(value.isNotEmpty()) { "Value_valid" }
        originalAuthor[key] = value
    }

    fun clearOriginalAuthor() {
        originalAuthor.clear()
    }

    fun setOriginalLanguage(language: String) {
        require(language.isNotEmpty()) { "Language_valid" }
        originalLanguage = language
    }

    fun setOriginalNamespace(namespace: String) {
        originalNamespace = namespace
    }

    fun setOriginalPublisher(name: String) {
        originalPublisher = name
    }

    fun setCustodianNamespace(namespace: String) {
        custodianNamespace = namespace
    }

    fun setCustodianOrganisation(name: String) {
        custodianOrganisation = name
    }

    fun setCopyright(copyright: String) {
        require(copyright.isNotEmpty()) { "Copyright_valid" }
        this.copyright = copyright
    }

    fun setLicence(licence: String) {
        this.licence = licence
    }

    fun putIpAcknowledgementsItem(key: String, value: String) {
        require(key.isNotEmpty()) { "Key_valid" }
        require(value.isNotEmpty()) { "Value_valid" }
        ipAcknowledgements[key] = value
    }

    fun removeIpAcknowledgementsItem(key: String) {
        require(hasIpAcknowledgements(key)) { "Key_valid" }
        ipAcknowledgements.remove(key)
    }

    fun putConversionDetailsItem(key: String, value: String) {
        require(key.isNotEmpty()) { "Key_valid" }
        require(value.isNotEmpty()) { "Value_valid" }
        conversionDetails[key] = value
    }

    fun removeConversionDetailsItem(key: String) {
        require(hasConversionDetails(key)) { "Key_valid" }
        conversionDetails.remove(key)
    }

    fun addOtherContributor(contributor: String) {
        require(contributor.isNotEmpty()) { "Contributor_valid" }
        otherContributors.add(contributor)
    }

    fun removeOtherContributor(contributor: String) {
        require(otherContributors.contains(contributor)) { "Contributor_valid" }
        otherContributors.removeAll { it -> it == contributor }
    }

    fun clearOtherContributors() {
        otherContributors.clear()
    }

    fun setResourcePackageUri(uri: String) {
        require(uri.isNotEmpty()) { "Uri_valid" }
        resourcePackageUri = uri
    }

    fun clearResourcePackageUri() {
        resourcePackageUri = null
    }

    fun setLifecycleState(lifecycleState: String) {
        require(lifecycleState.isNotEmpty()) { "Lifecycle_state_valid" }
        this.lifecycleState = lifecycleState
    }

    /** Add [detail], requiring that [details] has no existing entry for its language. */
    fun addDetail(detail: ResourceDescriptionItem) {
        require(!details.containsKey(detail.language)) { "Detail_valid" }
        details[detail.language] = detail
    }

    /** Add a details object for the resource's original language. */
    fun addOriginalLanguageDetails() {
        addDetail(ResourceDescriptionItem(originalLanguage, ResourceDescriptionItem.DEFAULT_PURPOSE))
    }

    /** Add a new details object translated from the original-language one, ready for translation. */
    fun addLanguage(newLanguage: String) {
        require(!details.containsKey(newLanguage)) { "New_lang_valid" }
        details[originalLanguage]?.let { original -> addDetail(original.translatedCopy(newLanguage)) }
    }

    fun removeLanguage(language: String) {
        require(details.containsKey(language)) { "Lang_valid" }
        details.remove(language)
    }

    fun clearDetails() {
        details.clear()
    }

    fun putReferencesItem(key: String, value: String) {
        require(key.isNotEmpty()) { "Key_valid" }
        references[key] = value
    }

    fun removeReferencesItem(key: String) {
        references.remove(key)
    }

    fun putOtherDetailsItem(key: String, value: String) {
        require(key.isNotEmpty()) { "Key_valid" }
        otherDetails[key] = value
    }

    fun removeOtherDetailsItem(key: String) {
        otherDetails.remove(key)
    }

    fun clearOtherDetails() {
        otherDetails.clear()
    }
}
