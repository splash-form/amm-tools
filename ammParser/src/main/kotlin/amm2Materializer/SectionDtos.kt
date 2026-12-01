package org.splashform.amm2Materializer

import kotlinx.serialization.Serializable

/**
 * `@Serializable` DTOs mirroring the shredded JSON fragments written by
 * [org.splashform.adl2Shredder.ShreddedArchetypeWriter], one per file shape. These exist because
 * the real `ammModel` domain classes they map onto ([org.splashform.aom2.model.terminology.ArchetypeTerm],
 * [org.splashform.aom2.model.terminology.ArchetypeTerminology], [org.splashform.resource.ResourceDescription],
 * etc.) use private/protected constructors behind validating companion factories — the right
 * shape for hand-written construction, but not something `kotlinx.serialization` can decode into
 * directly. [SectionMaterializers] converts each of these to its real domain counterpart through
 * those same factories, so construction-time validation still runs.
 *
 * Deliberately not covered here: `metadata.json` (an open-ended key set — known keys plus
 * arbitrary `other_metadata`, better handled as a plain `JsonObject` than a fixed DTO);
 * `annotations/documentation/<lang>.json` (a plain path-keyed map of string maps, decoded
 * directly into [org.splashform.resource.ResourceAnnotations]); and
 * `rm_overlay.json`/`component_terminologies.json` (not materialized).
 *
 * List-valued attributes are always JSON arrays in the shredded form, even when the ODIN source
 * gave a single value (see [org.splashform.adl2Shredder.ShreddedValueTypes]).
 *
 * Each is [TodoSearchable]: the TODOs and FIXMEs of its texts (see [ShreddedTodoFinder]).
 */

/** `description/details/<lang>.json`. */
@Serializable
data class DescriptionItemDto(
    val purpose: String = "",
    val use: String? = null,
    val keywords: List<String> = emptyList(),
    val misuse: String? = null,
    val originalResourceUri: Map<String, String>? = null,
    val otherDetails: Map<String, String>? = null
) : TodoSearchable {
    override fun todos(location: String): List<ArchetypeTodo> =
        textTodos(purpose, ArchetypeSection.DESCRIPTION, "$location.purpose") +
            textTodos(use, ArchetypeSection.DESCRIPTION, "$location.use") +
            keywords.flatMapIndexed { i, it -> textTodos(it, ArchetypeSection.DESCRIPTION, "$location.keywords[${i + 1}]") } +
            textTodos(misuse, ArchetypeSection.DESCRIPTION, "$location.misuse") +
            mapTodos(otherDetails, ArchetypeSection.DESCRIPTION, "$location.other_details")
}

/** `description/description.json` (everything except `details`, which is split per-language — see [DescriptionItemDto]). */
@Serializable
data class DescriptionDto(
    val lifecycleState: String? = null,
    val originalAuthor: Map<String, String> = emptyMap(),
    val originalNamespace: String? = null,
    val originalPublisher: String? = null,
    val custodianNamespace: String? = null,
    val custodianOrganisation: String? = null,
    val copyright: String? = null,
    val licence: String? = null,
    val ipAcknowledgements: Map<String, String>? = null,
    val conversionDetails: Map<String, String>? = null,
    val otherContributors: List<String> = emptyList(),
    val references: Map<String, String>? = null,
    val otherDetails: Map<String, String>? = null,
    val resourcePackageUri: String? = null
) : TodoSearchable {
    override fun todos(location: String): List<ArchetypeTodo> =
        textTodos(copyright, ArchetypeSection.DESCRIPTION, "$location.copyright") +
            textTodos(licence, ArchetypeSection.DESCRIPTION, "$location.licence") +
            mapTodos(ipAcknowledgements, ArchetypeSection.DESCRIPTION, "$location.ip_acknowledgements") +
            mapTodos(conversionDetails, ArchetypeSection.DESCRIPTION, "$location.conversion_details") +
            mapTodos(references, ArchetypeSection.DESCRIPTION, "$location.references") +
            mapTodos(otherDetails, ArchetypeSection.DESCRIPTION, "$location.other_details")
}

/** One entry of `language.json`'s `translations` map. */
@Serializable
data class TranslationDetailsDto(
    val language: String,
    val author: Map<String, String> = emptyMap(),
    val accreditation: String? = null,
    val otherDetails: Map<String, String>? = null
) : TodoSearchable {
    override fun todos(location: String): List<ArchetypeTodo> =
        textTodos(accreditation, ArchetypeSection.LANGUAGE, "$location.accreditation") +
            mapTodos(otherDetails, ArchetypeSection.LANGUAGE, "$location.other_details")
}

/** `language.json`. */
@Serializable
data class LanguageDto(
    val originalLanguage: String,
    val translations: Map<String, TranslationDetailsDto> = emptyMap()
) : TodoSearchable {
    override fun todos(location: String): List<ArchetypeTodo> =
        translations.flatMap { (language, it) -> it.todos("$location.translations[$language]") }
}

/**
 * One entry of a `terminology/term_definitions/<lang>.json` file, keyed externally by code: its
 * text, description, and any other items (e.g. `comment`), in order. Decoded from the plain
 * string map of the entry by [fromItems], rather than by `kotlinx.serialization`, so that the
 * other items, whose keys are open-ended, are kept.
 */
data class TermDto(
    val text: String = "",
    val description: String = "",
    val otherItems: Map<String, String> = emptyMap()
) : TodoSearchable {
    override fun todos(location: String): List<ArchetypeTodo> =
        textTodos(text, ArchetypeSection.TERMINOLOGY, "$location.text") +
            textTodos(description, ArchetypeSection.TERMINOLOGY, "$location.description") +
            otherItems.flatMap { (key, it) -> textTodos(it, ArchetypeSection.TERMINOLOGY, "$location.$key") }

    companion object {
        fun fromItems(items: Map<String, String>): TermDto = TermDto(
            text = items["text"] ?: "",
            description = items["description"] ?: "",
            otherItems = items.filterKeys { it -> it != "text" && it != "description" }
        )
    }
}

/** One entry of `terminology/value_sets.json`. */
@Serializable
data class ValueSetDto(
    val id: String,
    val members: List<String>
) : TodoSearchable {
    // codes only: no texts
    override fun todos(location: String): List<ArchetypeTodo> = emptyList()
}
