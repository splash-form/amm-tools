package org.splashform.adl14Converter

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.splashform.adl14Coding.Adl14CodeRestorer
import org.splashform.amm2Materializer.DescriptionDto
import org.splashform.amm2Materializer.DescriptionItemDto
import org.splashform.amm2Materializer.LanguageDto
import org.splashform.amm2Materializer.TranslationDetailsDto
import org.splashform.amm2Materializer.toResourceDescription
import org.splashform.amm2Materializer.toResourceDescriptionItem
import org.splashform.amm2Materializer.toTranslations
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.serialiser.ArchetypeAdl2Serialiser
import org.splashform.amm2Comparator.ArchetypeComparator
import org.splashform.aom2.model.terminology.ArchetypeTerm
import org.splashform.grammarUtils.logger.CompileStatusReporter
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.resource.ResourceDescription
import org.splashform.terminology.TerminologyAccess
import java.time.LocalDate

/**
 * The result of converting an ADL 1.4 archetype: the archetype built, with ADL 2 codes, in its
 * saved (flat) form, its differential form if it is specialised, and its code map.
 */
class Adl14Conversion(
    archetype: AuthoredArchetype?,
    codeMap: Map<String, String>,
    messages: Adl14ConversionMessages,
    parent: Adl14Conversion? = null,
    differential: AuthoredArchetype? = null
) {

    /**
     * The archetype, with ADL 2 codes, in its saved form, i.e. flat (a specialised ADL 1.4
     * archetype is a copy of its parent, with changes), with use_nodes not expanded; null if it
     * could not be converted (see [messages]).
     */
    val archetype: AuthoredArchetype? = archetype

    /** The differential form of [archetype], if it is specialised. */
    val differential: AuthoredArchetype? = differential

    /** The ADL 1.4 code of each ADL 2 code of [archetype]. */
    val codeMap: Map<String, String> = codeMap

    val messages: Adl14ConversionMessages = messages

    /** The node ids created by the conversion of this archetype and its specialisation parents, for objects with none. */
    var lineageCreatedNodeIds: Set<String> = parent?.lineageCreatedNodeIds ?: emptySet()

    /** The code maps of this archetype and its specialisation parents, in order. */
    val lineageCodeMaps: List<Map<String, String>> = listOf(codeMap) + (parent?.lineageCodeMaps ?: emptyList())

    /** The archetype in legacy ADL 2, i.e. ADL 2 syntax with the ADL 1.4 coding, for `adl2/`: its differential form, if specialised. */
    fun legacyAdl2(): String? {
        val result = (if (archetype?.isSpecialised == true) differential else archetype) ?: return null
        val text = ArchetypeAdl2Serialiser().serialise(result)
        val restorer = Adl14CodeRestorer(null)
        val restored = restorer.restoreAdl(text, result.archetypeId.physicalId, lineageCodeMaps)
        restorer.unrestoredCodes.values.flatten().takeIf { it -> it.isNotEmpty() }?.let { it ->
            messages.warning("ADL 1.4 codes not restored: ${it.joinToString()}")
        }
        return restored
    }
}

/**
 * Converts an ADL 1.4 archetype ([Adl14Source]) to an AOM 2 [AuthoredArchetype] with ADL 2 codes
 * (Task16), as the Archie converter does:
 *
 *  - the header: the id gets a full version (`.v1` -> `.v1.0.0`, or the `revision` of the
 *    description's `other_details`); the ADL version is [ADL_VERSION]; an OID `uid` is moved to
 *    the description's `other_details` as `oid`; the archetype is marked `generated`;
 *  - the description: the items of `other_details` that are items of an ADL 2 description
 *    (`licence`, `original_namespace`, `original_publisher`, `custodian_namespace`,
 *    `custodian_organisation`, `references`, `ip_acknowledgements`; `build_uid` to the header)
 *    are moved to them; the copyright of the original language's details becomes the
 *    description's; the `conversion_details` say when and by what the archetype was converted;
 *  - the definition, by [Adl14DefinitionBuilder]; the terminology, by [Adl14TerminologyBuilder].
 */
class Adl14ArchetypeConverter(rmModel: BmmModel, terminologyAccess: TerminologyAccess?) {

    companion object {
        const val ADL_VERSION: String = "2.4.0"
        const val DEFAULT_RM_RELEASE: String = "1.1.0"
        const val TOOL_NAME: String = "SPLASH amm-tools ADL 1.4 converter"

        /** The code of the root node of a non-specialised archetype (`at0000.1` etc. at depth 1 etc.). */
        const val ROOT_CODE: String = "at0000"

        private val OID_REGEX: Regex = Regex("""[0-9]+(\.[0-9]+)+""")
        private val SHORT_VERSION_REGEX: Regex = Regex("""\.v[0-9]+$""")
        private val TERM_CODE_REGEX: Regex = Regex("""\[[^:\]]+::([^\]]+)\]""")
    }

    private val rmModel: BmmModel = rmModel

    private val terminologyAccess: TerminologyAccess? = terminologyAccess

    /** The date written in the conversion details; today by default. */
    var conversionDate: LocalDate = LocalDate.now()

    /**
     * Convert [source]; if it is specialised, [parent] is the conversion of its parent, against
     * whose saved form its differential form is made, by the comparator in ADL 1.4 mode.
     */
    fun convert(source: Adl14Source, parent: Adl14Conversion? = null): Adl14Conversion {
        val messages = Adl14ConversionMessages()
        if (source.parentId != null && parent?.archetype == null) {
            messages.error("parent ${source.parentId} " + (if (parent == null) "not found" else "not converted"))
            return Adl14Conversion(null, emptyMap(), messages)
        }
        return try {
            convert(source, parent, messages)
        } catch (e: IllegalArgumentException) {
            messages.error("not converted: ${e.message} (${e.stackTrace.firstOrNull()})")
            Adl14Conversion(null, emptyMap(), messages)
        } catch (e: IllegalStateException) {
            messages.error("not converted: ${e.message} (${e.stackTrace.firstOrNull()})")
            Adl14Conversion(null, emptyMap(), messages)
        }
    }

    private fun convert(source: Adl14Source, parent: Adl14Conversion?, messages: Adl14ConversionMessages): Adl14Conversion {
        val ontology = source.ontology as? JsonObject
        val definitionCtx = source.definition
        val language = source.language as? JsonObject
        if (ontology == null || definitionCtx == null || language == null) {
            messages.error("archetype not read")
            return Adl14Conversion(null, emptyMap(), messages)
        }

        val specialisationDepth = source.conceptCode.count { it -> it == '.' }
        val usedCodes = Adl14Codes.codesIn(definitionCtx.text) + Adl14Codes.codesIn(ontology.toString()) +
            (parent?.lineageCodeMaps?.flatMap { it -> it.values } ?: emptyList())
        val rootCode = definitionCtx.cComplexObject().cObjectType().nodeId()?.nodeIdCode()?.text
        val validRootCode = ROOT_CODE + ".1".repeat(specialisationDepth)
        if (rootCode != validRootCode || source.conceptCode != validRootCode) {
            messages.error("root node code ${rootCode ?: "(none)"} and concept code ${source.conceptCode} must be $validRootCode")
            return Adl14Conversion(null, emptyMap(), messages)
        }
        val codes = Adl14Codes(usedCodes, specialisationDepth)
        val terminologyBuilder = Adl14TerminologyBuilder(ontology, codes, terminologyAccess, messages)
        terminologyBuilder.parentTerminology = parent?.archetype?.terminology
        terminologyBuilder.parentCodeMaps = parent?.lineageCodeMaps ?: emptyList()
        val termConstraints = Adl14TermConstraintConverter(codes, terminologyBuilder, terminologyAccess, messages)
        val definitionBuilder = Adl14DefinitionBuilder(rmModel, codes, terminologyBuilder, termConstraints, messages, parent, terminologyAccess)

        val definition = definitionBuilder.build(definitionCtx)

        val languageDto = languageDto(language)
        val conceptCode = codes.nodeId(source.conceptCode)
        val terminology = terminologyBuilder.build(languageDto.originalLanguage, conceptCode, definitionBuilder.internalCodes)

        val otherDetails = linkedMapOf<String, String>()
        val descriptionJson = source.description as? JsonObject ?: JsonObject(emptyMap())
        stringMap(descriptionJson["other_details"]).let { it -> otherDetails.putAll(it) }
        var uid = source.metaData["uid"]
        if (uid != null && OID_REGEX.matches(uid)) {
            otherDetails["oid"] = uid
            uid = null
        }
        val buildUid = otherDetails.remove("build_uid")
        val revision = otherDetails.remove("revision")
        val description = description(descriptionJson, otherDetails, languageDto.originalLanguage)

        val archetypeId = ArchetypeHrid.makeFromString(adl2Id(source.archetypeId, revision))
        val archetype = AuthoredArchetype.make(ADL_VERSION, DEFAULT_RM_RELEASE, archetypeId, uid, buildUid, description, definition, terminology)
        archetype.translations.putAll(languageDto.toTranslations())
        archetype.parentArchetypeId = source.parentId
        archetype.isGenerated = true
        archetype.isControlled = source.metaData.containsKey("controlled")
        source.invariantText?.let { _ -> messages.warning("invariant section not converted") }
        parent?.archetype?.let { it -> Adl14ChildReconciler(archetype, it, codes, messages).run() }
        archetype.setGeneratedFlat()
        archetype.isValid = true

        val parentArchetype = parent?.archetype
            ?: return Adl14Conversion(archetype, codes.codeMap, messages).also { it -> it.lineageCreatedNodeIds = codes.createdNodeIds.toSet() }
        val reporter = CompileStatusReporter(archetype.archetypeId.physicalId)
        val differential = ArchetypeComparator.differential(parentArchetype, archetype, rmModel, true, reporter)
        reporter.statuses.values.flatten().forEach { it -> messages.error(it.message) }
        differential?.let { it -> addParentLanguages(it, parentArchetype) }
        return Adl14Conversion(archetype, codes.codeMap, messages, parent, differential).also { it ->
            it.lineageCreatedNodeIds = codes.createdNodeIds + parent.lineageCreatedNodeIds
        }
    }

    /**
     * Add to the specialised [archetype] the languages of its [parent] it doesn't have (its
     * parent having been translated after it was made), with the terms of its own codes in the
     * original language marked as untranslated (`*text (en)`), the description details of the
     * original language, and the parent's translation details.
     */
    private fun addParentLanguages(archetype: AuthoredArchetype, parent: AuthoredArchetype) {
        val terminology = archetype.terminology
        val originalLanguage = terminology.originalLanguage
        val originalTerms = terminology.termDefinitions[originalLanguage] ?: return
        parent.terminology.termDefinitions.keys.filter { it -> it !in terminology.termDefinitions }.forEach { language ->
            terminology.termDefinitions[language] = originalTerms.mapValuesTo(linkedMapOf()) { (code, term) ->
                ArchetypeTerm.makeAll(code, untranslated(term.text, originalLanguage), untranslated(term.description, originalLanguage))
            }
            if (!archetype.description.details.containsKey(language))
                archetype.description.addLanguage(language)
            if (language != originalLanguage && !archetype.translations.containsKey(language))
                parent.translations[language]?.let { it -> archetype.translations[language] = it.deepCopy() }
        }
    }

    private fun untranslated(text: String, language: String): String = "*$text ($language)"

    /** The ADL 2 id of the ADL 1.4 id [id]: with the [revision] as version if it has one, else `.0.0` added. */
    private fun adl2Id(id: String, revision: String?): String = when {
        !SHORT_VERSION_REGEX.containsMatchIn(id) -> id
        revision != null && Regex("""[0-9]+\.[0-9]+\.[0-9]+.*""").matches(revision) -> id.substringBeforeLast(".v") + ".v" + revision
        else -> "$id.0.0"
    }

    // ---- Language and description ----

    private fun languageDto(language: JsonObject): LanguageDto {
        val translations = (language["translations"] as? JsonObject)?.mapValues { (key, value) ->
            val obj = value as? JsonObject ?: JsonObject(emptyMap())
            TranslationDetailsDto(
                language = codeOf(stringOf(obj["language"]) ?: key),
                author = stringMap(obj["author"]),
                accreditation = stringOf(obj["accreditation"]),
                otherDetails = stringMap(obj["other_details"]).takeIf { it -> it.isNotEmpty() }
            )
        } ?: emptyMap()
        return LanguageDto(codeOf(stringOf(language["original_language"]) ?: "en"), translations)
    }

    private fun description(json: JsonObject, otherDetails: MutableMap<String, String>, originalLanguage: String): ResourceDescription {
        val details = (json["details"] as? JsonObject) ?: JsonObject(emptyMap())
        val originalDetails = details[originalLanguage] as? JsonObject ?: details.values.firstOrNull() as? JsonObject
        val dto = DescriptionDto(
            lifecycleState = stringOf(json["lifecycle_state"]),
            originalAuthor = stringMap(json["original_author"]),
            originalNamespace = otherDetails.remove("original_namespace"),
            originalPublisher = otherDetails.remove("original_publisher"),
            custodianNamespace = otherDetails.remove("custodian_namespace"),
            custodianOrganisation = otherDetails.remove("custodian_organisation"),
            copyright = originalDetails?.let { it -> stringOf(it["copyright"]) },
            licence = otherDetails.remove("licence"),
            ipAcknowledgements = otherDetails.remove("ip_acknowledgements")?.let { it -> numberedLines(it) },
            conversionDetails = linkedMapOf("date" to conversionDate.toString(), "tool" to TOOL_NAME, "source_adl_version" to "1.4"),
            otherContributors = stringList(json["other_contributors"]),
            references = otherDetails.remove("references")?.let { it -> numberedLines(it) },
            otherDetails = otherDetails.takeIf { it -> it.isNotEmpty() },
            resourcePackageUri = stringOf(json["resource_package_uri"])
        )
        val items = details.entries.associate { (key, value) ->
            val obj = value as? JsonObject ?: JsonObject(emptyMap())
            val lang = codeOf(stringOf(obj["language"]) ?: key)
            lang to DescriptionItemDto(
                purpose = stringOf(obj["purpose"]) ?: "",
                use = stringOf(obj["use"]),
                keywords = stringList(obj["keywords"]),
                misuse = stringOf(obj["misuse"]),
                originalResourceUri = stringMap(obj["original_resource_uri"]).takeIf { it -> it.isNotEmpty() },
                otherDetails = stringMap(obj["other_details"]).takeIf { it -> it.isNotEmpty() }
            ).toResourceDescriptionItem(lang)
        }
        return dto.toResourceDescription(originalLanguage, items)
    }

    /** The non-empty lines of [text], keyed by their numbers from 1 (as the Archie converter does). */
    private fun numberedLines(text: String): Map<String, String> =
        text.split(Regex("\r?\n")).filter { it -> it.isNotBlank() }.withIndex().associate { (i, line) -> (i + 1).toString() to line }

    /** The code of a term code string, e.g. `[ISO_639-1::en]` -> `en`; else the string. */
    private fun codeOf(text: String): String = TERM_CODE_REGEX.matchEntire(text.trim())?.groupValues?.get(1) ?: text.trim()

    private fun stringOf(element: JsonElement?): String? = (element as? JsonPrimitive)?.contentOrNull

    private fun stringList(element: JsonElement?): List<String> = when (element) {
        is JsonArray -> element.mapNotNull { it -> stringOf(it) }
        is JsonPrimitive -> listOfNotNull(element.contentOrNull)
        else -> emptyList()
    }

    /** The non-empty string items of [element]. */
    private fun stringMap(element: JsonElement?): Map<String, String> =
        (element as? JsonObject)?.entries?.mapNotNull { (key, value) ->
            stringOf(value)?.takeIf { it -> it.isNotEmpty() }?.let { it -> key to it }
        }?.toMap() ?: emptyMap()
}
