package org.splashform.amm2Materializer

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.splashform.aom2.model.archetype.RmOverlay
import org.splashform.aom2.model.archetype.RmVisibility
import org.splashform.aom2.model.archetype.VisibilityType
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.common.AmmDefinitions
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.archetype.Template
import org.splashform.aom2.model.archetype.TemplateOverlay
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.terminology.ArchetypeTerm
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.aom2.model.terminology.ValueSet
import org.splashform.resource.ResourceAnnotations
import org.splashform.resource.ResourceDescription
import org.splashform.resource.ResourceDescriptionItem
import org.splashform.resource.TranslationDetails

/**
 * Converts [SectionDtos] (plain decoded JSON shapes) into their real `ammModel` domain
 * equivalents, going through each class's own validating factory/mutators rather than
 * constructing them directly.
 */

/** Empty texts are allowed here; their validity is checked by [org.splashform.archetypeCompiler.AmmPhase1Validator]. */
fun TermDto.toArchetypeTerm(code: String): ArchetypeTerm = ArchetypeTerm.makeAll(code, text, description, otherItems)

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
        // empty texts are treated as absent; whether they are allowed is checked by
        // AmmPhase1Validator, according to the archetype's version
        use?.takeIf { it -> it.isNotEmpty() }?.let { it -> item.setUse(it) }
        misuse?.takeIf { it -> it.isNotEmpty() }?.let { it -> item.setMisuse(it) }
        // duplicate keywords (found in real CKM data) are dropped
        keywords.filter { it -> it.isNotEmpty() }.distinct().forEach { keyword -> item.addKeyword(keyword) }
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
        otherContributors.distinct().forEach { contributor -> desc.addOtherContributor(contributor) }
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

/**
 * Builds the [RmOverlay] of an artefact from the decoded contents of its `rm_overlay.json`: the
 * `rm_visibility` settings by path, each with a `visibility` (`hide`, `show`) and an `alias` (a
 * term code, e.g. `[local::at12]`, kept as `local::at12`).
 */
fun materializeRmOverlay(json: JsonObject): RmOverlay = RmOverlay().also { overlay ->
    (json[RM_VISIBILITY_KEY] as? JsonObject)?.forEach { (path, value) ->
        val obj = value as? JsonObject ?: return@forEach
        val visibility = (obj[VISIBILITY_KEY] as? JsonPrimitive)?.contentOrNull
        val alias = (obj[ALIAS_KEY] as? JsonPrimitive)?.contentOrNull?.trim()?.removePrefix("[")?.removeSuffix("]")
        overlay.rmVisibility[path] = RmVisibility(visibility?.let { it -> VisibilityType.fromKeyword(it) }, alias)
    }
}

private const val RM_VISIBILITY_KEY: String = "rm_visibility"
private const val VISIBILITY_KEY: String = "visibility"
private const val ALIAS_KEY: String = "alias"

/**
 * Builds the [AuthoredArchetype] itself from the decoded contents of `metadata.json`, plus the
 * already-materialized [language]/[description]/[terminology]/[annotations]. Unlike the other
 * sections, `metadata.json`'s keys aren't a fixed shape (see [SectionDtos]'s class doc) — a known
 * subset map onto [AuthoredArchetype]'s own fields, and everything else is free-form
 * `other_metadata`, copied across verbatim via [AuthoredArchetype.putOtherMetadataValue]/
 * [AuthoredArchetype.putOtherMetadataFlag]. The result is a [Template] if the `artefact_type`
 * is `template`.
 *
 * The definition is a placeholder root node made from [terminology]'s own concept code (same
 * construction as [AuthoredArchetype]'s own `makeEmptyDifferential` uses), to be replaced by the
 * caller with the definition parsed from `model/definition.cdl`.
 */
fun materializeAuthoredArchetype(
    metadata: JsonObject,
    language: LanguageDto,
    description: ResourceDescription,
    terminology: ArchetypeTerminology,
    annotations: ResourceAnnotations?
): AuthoredArchetype {
    val archetypeId = ArchetypeHrid.makeFromString(requireNotNull(metadata["id"]?.jsonPrimitive?.content) { "metadata.json missing 'id'" })
    val adlVersion = requireNotNull(metadata["adl_version"]?.jsonPrimitive?.content) { "metadata.json missing 'adl_version'" }
    val rmRelease = requireNotNull(metadata["rm_release"]?.jsonPrimitive?.content) { "metadata.json missing 'rm_release'" }
    val definition = CComplexObject(archetypeId.rmClass, terminology.conceptCode)
    val uid = metadata["uid"]?.jsonPrimitive?.content
    val buildUid = metadata["build_uid"]?.jsonPrimitive?.content

    val archetype = when (metadata[ARTEFACT_TYPE_KEY]?.jsonPrimitive?.content) {
        AmmDefinitions.ARTEFACT_TYPE_TEMPLATE ->
            Template.make(adlVersion, rmRelease, archetypeId, uid, buildUid, description, definition, terminology)
        else ->
            AuthoredArchetype.make(adlVersion, rmRelease, archetypeId, uid, buildUid, description, definition, terminology)
    }
    archetype.translations.putAll(language.toTranslations())
    archetype.annotations = annotations
    archetype.parentArchetypeId = metadata["specialise"]?.jsonPrimitive?.content
    archetype.isControlled = metadata["is_controlled"]?.jsonPrimitive?.booleanOrNull ?: false

    metadata.forEach { (key, value) ->
        if (key !in KNOWN_METADATA_KEYS) {
            val primitive = value.jsonPrimitive
            if (primitive.booleanOrNull == true) archetype.putOtherMetadataFlag(key) else archetype.putOtherMetadataValue(key, primitive.content)
        }
    }
    return archetype
}

/**
 * Builds a [TemplateOverlay] from the decoded contents of its `metadata.json`, plus the
 * already-materialized [terminology]; as for [materializeAuthoredArchetype], the definition is a
 * placeholder, to be replaced by the caller. An overlay has no authoring meta-data, so any other
 * `metadata.json` items are ignored.
 */
fun materializeTemplateOverlay(metadata: JsonObject, terminology: ArchetypeTerminology): TemplateOverlay {
    val archetypeId = ArchetypeHrid.makeFromString(requireNotNull(metadata["id"]?.jsonPrimitive?.content) { "metadata.json missing 'id'" })
    return TemplateOverlay.makeAll(
        archetypeId = archetypeId,
        parentArchetypeId = metadata["specialise"]?.jsonPrimitive?.content,
        definition = CComplexObject(archetypeId.rmClass, terminology.conceptCode),
        rules = null,
        terminology = terminology
    )
}

private const val ARTEFACT_TYPE_KEY: String = "artefact_type"

private val KNOWN_METADATA_KEYS: Set<String> =
    setOf("id", ARTEFACT_TYPE_KEY, "specialise", "adl_version", "rm_release", "uid", "build_uid", "is_controlled")
