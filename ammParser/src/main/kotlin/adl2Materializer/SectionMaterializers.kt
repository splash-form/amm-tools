package org.splashform.adl2Materializer

import org.splashform.aom2.model.terminology.ArchetypeTerm
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.aom2.model.terminology.ValueSet
import org.splashform.resource.ResourceDescription
import org.splashform.resource.ResourceDescriptionItem
import org.splashform.resource.TranslationDetails

/**
 * Converts [SectionDtos] (plain decoded JSON shapes) into their real `ammModel` domain
 * equivalents, going through each class's own validating factory/mutators rather than
 * constructing them directly.
 */

fun TermDto.toArchetypeTerm(code: String): ArchetypeTerm = ArchetypeTerm.makeAll(code, text, description)

fun ValueSetDto.toValueSet(): ValueSet = ValueSet(id, members)

fun TranslationDetailsDto.toTranslationDetails(): TranslationDetails =
    TranslationDetails(language).also { details ->
        author.forEach { (key, value) -> details.putAuthorItem(key, value) }
        accreditation?.let { it -> details.setAccreditation(it) }
        otherDetails?.forEach { (key, value) -> details.putOtherDetailsItem(key, value) }
    }

fun LanguageDto.toTranslations(): Map<String, TranslationDetails> =
    translations.mapValues { (_, dto) -> dto.toTranslationDetails() }

fun DescriptionItemDto.toResourceDescriptionItem(language: String): ResourceDescriptionItem =
    ResourceDescriptionItem(language, purpose).also { item ->
        use?.let { it -> item.setUse(it) }
        misuse?.let { it -> item.setMisuse(it) }
        keywords.forEach { keyword -> item.addKeyword(keyword) }
        originalResourceUri?.forEach { (key, value) -> item.putOriginalResourceUriItem(key, value) }
        otherDetails?.forEach { (key, value) -> item.putOtherDetailsItem(key, value) }
    }

/** [details] (already converted via [toResourceDescriptionItem]) is keyed by language, matching the shredded directory layout. */
fun DescriptionDto.toResourceDescription(originalLanguage: String, details: Map<String, ResourceDescriptionItem>): ResourceDescription =
    ResourceDescription(
        originalAuthorName = originalAuthor["name"] ?: ResourceDescription.DEFAULT_ORIGINAL_AUTHOR,
        originalLanguage = originalLanguage
    ).also { desc ->
        originalAuthor.forEach { (key, value) -> desc.putOriginalAuthorItem(key, value) }
        lifecycleState?.let { it -> desc.setLifecycleState(it) }
        originalNamespace?.let { it -> desc.setOriginalNamespace(it) }
        originalPublisher?.let { it -> desc.setOriginalPublisher(it) }
        custodianNamespace?.let { it -> desc.setCustodianNamespace(it) }
        custodianOrganisation?.let { it -> desc.setCustodianOrganisation(it) }
        copyright?.takeIf { it -> it.isNotEmpty() }?.let { it -> desc.setCopyright(it) }
        licence?.let { it -> desc.setLicence(it) }
        ipAcknowledgements?.forEach { (key, value) -> desc.putIpAcknowledgementsItem(key, value) }
        conversionDetails?.forEach { (key, value) -> desc.putConversionDetailsItem(key, value) }
        otherContributors.forEach { contributor -> desc.addOtherContributor(contributor) }
        references?.forEach { (key, value) -> desc.putReferencesItem(key, value) }
        otherDetails?.forEach { (key, value) -> desc.putOtherDetailsItem(key, value) }
        resourcePackageUri?.let { it -> desc.setResourcePackageUri(it) }
        details.values.forEach { item -> desc.addDetail(item) }
    }

/**
 * Builds an [ArchetypeTerminology] from the decoded contents of the `terminology/term_definitions`
 * and `terminology/term_bindings` directories and `terminology/value_sets.json`. [conceptCode] (the archetype's
 * own root term code, e.g. `"id1"`) isn't present anywhere in the terminology JSON — it comes
 * from the `definition` section's root node, so for now it's a required parameter here, to be
 * filled in by whatever future step parses `model/definition.cdl`.
 */
fun materializeTerminology(
    originalLanguage: String,
    conceptCode: String,
    termDefinitions: Map<String, Map<String, TermDto>>,
    termBindings: Map<String, Map<String, String>>,
    valueSets: Map<String, ValueSetDto>
): ArchetypeTerminology {
    val terminology = ArchetypeTerminology.makeDifferential(originalLanguage, conceptCode)
    termDefinitions.forEach { (language, terms) ->
        terminology.termDefinitions[language] = terms.mapValues { (code, dto) -> dto.toArchetypeTerm(code) }.toMutableMap()
    }
    termBindings.forEach { (terminologyName, bindings) -> terminology.termBindings[terminologyName] = bindings.toMutableMap() }
    valueSets.forEach { (id, dto) -> terminology.valueSets[id] = dto.toValueSet() }
    return terminology
}
