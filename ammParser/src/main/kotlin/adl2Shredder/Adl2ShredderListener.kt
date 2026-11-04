package org.splashform.adl2Shredder

import org.splashform.adl2Common.Adl2ReaderDefinitions
import org.splashform.elParser.cadlReader.Cadl2SimpleListener
import org.splashform.elParser.elReader.ElSimpleListener
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.antlr.v4.kotlinruntime.tree.TerminalNode
import org.splashform.adl2Parser.OdinShredderListener
import org.splashform.ammParser.generated.Adl2Parser
import org.splashform.ammParser.generated.Adl2ParserBaseListener
import org.splashform.aom2.common.AmmDefinitions
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.grammarUtils.antlr.ANTLRParserErrors
import org.splashform.elParser.cadlReader.Cadl2Reader
import org.splashform.grammarUtils.common.SyntaxUtils

/**
 * An Adl2ParserListener that takes the meta-data and sub-parts of an archetype and builds a
 * [ShreddedArchetype] in memory, ready to be written out to the new multi-file shredded form by
 * [ShreddedArchetypeWriter]. Converted from a validation-only stub (see [org.splashform.adl2Parser.Adl2ReaderListener]
 * for the full-model-building equivalent this is based on) into one that actually captures
 * content, for Task04.
 *
 * `definition`/`rules` sections are kept as raw cADL2/EL source text (only ODIN is being retired
 * to JSON — see [ShreddedArchetype]'s class doc); [cadl2Reader]/[elReader] are still run here
 * purely to detect a malformed section, same as before.
 */
class Adl2ShredderListener(
    logging: Boolean,
    keepAntlrErrors: Boolean,
    archetypeErrors: ANTLRParserErrors,
    lineOffset: Int
) : Adl2ParserBaseListener() {

    val archetypeErrors: ANTLRParserErrors = archetypeErrors

    private val lineOffset: Int = lineOffset

    /**
     * The artefact built up while walking: an archetype or template; only valid once
     * [enterAuthoredArchetype] or [enterTemplate] has fired. The overlays of a template are in
     * its [ShreddedArchetype.overlays].
     */
    lateinit var result: ShreddedArchetype

    /**
     * Artefacts being built, innermost last: [result], and while within a `template_overlay`,
     * the overlay being built. Each section is written to the top of the stack ([current]).
     */
    private val resultStack: ArrayDeque<ShreddedArchetype> = ArrayDeque()

    /** Artefact to which the section currently being walked belongs. */
    private val current: ShreddedArchetype
        get() = resultStack.last()

    fun reset() {
        errorTrackers = mutableMapOf(
            Adl2ReaderDefinitions.LANGUAGE_SECTION_NAME to ANTLRParserErrors(),
            Adl2ReaderDefinitions.DESCRIPTION_SECTION_NAME to ANTLRParserErrors(),
            Adl2ReaderDefinitions.DEFINITION_SECTION_NAME to ANTLRParserErrors(),
            Adl2ReaderDefinitions.RULES_SECTION_NAME to ANTLRParserErrors(),
            Adl2ReaderDefinitions.TERMINOLOGY_SECTION_NAME to ANTLRParserErrors(),
            Adl2ReaderDefinitions.RM_OVERLAY_SECTION_NAME to ANTLRParserErrors(),
            Adl2ReaderDefinitions.ANNOTATIONS_SECTION_NAME to ANTLRParserErrors(),
            Adl2ReaderDefinitions.COMPONENT_TERMINOLOGIES_SECTION_NAME to ANTLRParserErrors()
        )
    }

    /**
     * Error collectors for each part of the parse
     */
    var errorTrackers: MutableMap<String, ANTLRParserErrors> = mutableMapOf()


    override fun enterAdlObject(ctx: Adl2Parser.AdlObjectContext) {}

    override fun exitAdlObject(ctx: Adl2Parser.AdlObjectContext) {}

    override fun enterAuthoredArchetype(ctx: Adl2Parser.AuthoredArchetypeContext) {
        startResult(AmmDefinitions.ARTEFACT_TYPE_ARCHETYPE)
    }

    override fun exitAuthoredArchetype(ctx: Adl2Parser.AuthoredArchetypeContext) {}

    override fun enterTemplate(ctx: Adl2Parser.TemplateContext) {
        startResult(AmmDefinitions.ARTEFACT_TYPE_TEMPLATE)
    }

    override fun exitTemplate(ctx: Adl2Parser.TemplateContext) {}

    /** Sections from here to [exitTemplateOverlay] belong to a new overlay of the template [result]. */
    override fun enterTemplateOverlay(ctx: Adl2Parser.TemplateOverlayContext) {
        resultStack.addLast(ShreddedArchetype(AmmDefinitions.ARTEFACT_TYPE_TEMPLATE_OVERLAY))
    }

    override fun exitTemplateOverlay(ctx: Adl2Parser.TemplateOverlayContext) {
        result.overlays.add(resultStack.removeLast())
    }

    /**
     * Operational templates aren't shredded (see [ArchetypeShredder]'s class doc): [ArchetypeShredder]
     * checks the parse tree directly to detect and skip these. The sections are still read into
     * [result], so that the syntax of a (e.g. generated) operational template can be checked.
     */
    override fun enterOperationalTemplate(ctx: Adl2Parser.OperationalTemplateContext) {
        startResult(AmmDefinitions.ARTEFACT_TYPE_OPERATIONAL_TEMPLATE)
    }

    override fun exitOperationalTemplate(ctx: Adl2Parser.OperationalTemplateContext) {}

    override fun enterHeader(ctx: Adl2Parser.HeaderContext) {
        val idText = ctx.ARCHETYPE_HRID().text
        if (ArchetypeHrid.isValidAdl2Id(idText))
            current.archetypeId = ArchetypeHrid.makeFromString(idText)
        else
            archetypeErrors.addError("archetype", "ID error", "invalid archetype id '$idText'", ctx.ARCHETYPE_HRID().symbol.line + lineOffset, 0)
    }

    override fun exitHeader(ctx: Adl2Parser.HeaderContext) {}

    override fun enterMetaData(ctx: Adl2Parser.MetaDataContext) {}

    override fun exitMetaData(ctx: Adl2Parser.MetaDataContext) {}

    override fun enterMetaDataItem(ctx: Adl2Parser.MetaDataItemContext) {
        captureMetaDataItem(ctx)
    }

    override fun exitMetaDataItem(ctx: Adl2Parser.MetaDataItemContext) {}

    override fun enterMetaDataValueItem(ctx: Adl2Parser.MetaDataValueItemContext) {}

    override fun exitMetaDataValueItem(ctx: Adl2Parser.MetaDataValueItemContext) {}

    override fun enterMetaDataFlag(ctx: Adl2Parser.MetaDataFlagContext) {}

    override fun exitMetaDataFlag(ctx: Adl2Parser.MetaDataFlagContext) {}

    override fun enterMetaDataItemValue(ctx: Adl2Parser.MetaDataItemValueContext) {}

    override fun exitMetaDataItemValue(ctx: Adl2Parser.MetaDataItemValueContext) {}

    override fun enterSpecializeSection(ctx: Adl2Parser.SpecializeSectionContext) {
        current.specialise = ctx.ARCHETYPE_REF().text
    }

    override fun exitSpecializeSection(ctx: Adl2Parser.SpecializeSectionContext) {}

    override fun enterLanguageSection(ctx: Adl2Parser.LanguageSectionContext) {
        current.language = readOdinSection(ctx.odinText(),
            Adl2ReaderDefinitions.LANGUAGE_SECTION_NAME, ctx.LANGUAGE_HEADER().symbol.line)
            ?.let { it -> normalizeLanguageCodes(it) }
    }

    override fun exitLanguageSection(ctx: Adl2Parser.LanguageSectionContext) {}

    override fun enterDescriptionSection(ctx: Adl2Parser.DescriptionSectionContext) {
        current.description = readOdinSection(ctx.odinText(),
            Adl2ReaderDefinitions.DESCRIPTION_SECTION_NAME, ctx.DESCRIPTION_HEADER().symbol.line)
    }

    override fun exitDescriptionSection(ctx: Adl2Parser.DescriptionSectionContext) {}

    override fun enterDefinitionSection(ctx: Adl2Parser.DefinitionSectionContext) {
        cadl2Reader.read(
            SyntaxUtils.textToCharStream(ctx.cadlText().CADL_LINE()),
            Adl2ReaderDefinitions.DEFINITION_SECTION_NAME,
            ctx.DEFINITION_HEADER().symbol.line,
            Cadl2SimpleListener()
        )
        errorTrackers[Adl2ReaderDefinitions.DEFINITION_SECTION_NAME]!!.appendMessages(cadl2Reader.errors)
        current.definitionText = linesText(ctx.cadlText().CADL_LINE())
    }

    override fun exitDefinitionSection(ctx: Adl2Parser.DefinitionSectionContext) {}

    override fun enterRulesSection(ctx: Adl2Parser.RulesSectionContext) {
        elReader.read(
            SyntaxUtils.textToCharStream(ctx.elText().EL_LINE()),
            Adl2ReaderDefinitions.RULES_SECTION_NAME,
            ctx.RULES_HEADER().symbol.line,
            ElSimpleListener()
        )
        errorTrackers[Adl2ReaderDefinitions.RULES_SECTION_NAME]!!.appendMessages(elReader.errors)
        current.rulesText = linesText(ctx.elText().EL_LINE())
    }

    override fun exitRulesSection(ctx: Adl2Parser.RulesSectionContext) {}

    override fun enterRmOverlaySection(ctx: Adl2Parser.RmOverlaySectionContext) {
        current.rmOverlay = readOdinSection(ctx.odinText(),
            Adl2ReaderDefinitions.RM_OVERLAY_SECTION_NAME, ctx.RM_OVERLAY_HEADER().symbol.line)
    }

    override fun exitRmOverlaySection(ctx: Adl2Parser.RmOverlaySectionContext) {}

    override fun enterTerminologySection(ctx: Adl2Parser.TerminologySectionContext) {
        current.terminology = readOdinSection(ctx.odinText(),
            Adl2ReaderDefinitions.TERMINOLOGY_SECTION_NAME, ctx.TERMINOLOGY_HEADER().symbol.line)
    }

    override fun exitTerminologySection(ctx: Adl2Parser.TerminologySectionContext) {}

    override fun enterAnnotationsSection(ctx: Adl2Parser.AnnotationsSectionContext) {
        current.annotations = readOdinSection(ctx.odinText(),
            Adl2ReaderDefinitions.ANNOTATIONS_SECTION_NAME, ctx.ANNOTATIONS_HEADER().symbol.line)
    }

    override fun exitAnnotationsSection(ctx: Adl2Parser.AnnotationsSectionContext) {}

    override fun enterComponentTerminologiesSection(ctx: Adl2Parser.ComponentTerminologiesSectionContext) {
        current.componentTerminologies = readOdinSection(
            ctx.odinText(),
            Adl2ReaderDefinitions.COMPONENT_TERMINOLOGIES_SECTION_NAME, ctx.COMPONENT_TERMINOLOGIES_HEADER().symbol.line
        )
    }

    override fun exitComponentTerminologiesSection(ctx: Adl2Parser.ComponentTerminologiesSectionContext) {}

    // ---------------------- Implementation ----------------------

    private fun startResult(artefactType: String) {
        result = ShreddedArchetype(artefactType)
        resultStack.clear()
        resultStack.addLast(result)
    }

    private fun captureMetaDataItem(ctx: Adl2Parser.MetaDataItemContext) {
        ctx.metaDataValueItem()?.let { it -> current.metadata[it.ALPHANUM_ID().text] = JsonPrimitive(it.metaDataItemValue().text) }
        ctx.metaDataFlag()?.let { it -> current.metadata[it.ALPHANUM_ID().text] = JsonPrimitive(true) }
    }

    private fun readOdinSection(odinTextCtx: Adl2Parser.OdinTextContext, sectionName: String, headerLine: Int): JsonElement? {
        odinReader.read(SyntaxUtils.textToCharStream(odinTextCtx.ODIN_LINE()), sectionName, headerLine, OdinShredderListener())
        errorTrackers[sectionName]!!.appendMessages(odinReader.errors)
        val tree = odinReader.resultTree
        return if (odinReader.errors.hasNoErrors() && tree != null)
            ShreddedValueTypes.normalise(sectionName, OdinJsonConverter.toJson(tree))
        else
            null
    }

    private fun linesText(nodeList: List<TerminalNode>): String = nodeList.joinToString("") { it -> it.text }

    /**
     * The `language` section's `original_language` and each `translations.*.language` are raw
     * ODIN `TERM_CODE` text (e.g. `"[ISO_639-1::en]"` — see [OdinJsonConverter]'s class doc on
     * why term codes are otherwise kept verbatim). Here specifically, they're meant to be plain
     * language codes (e.g. `"en"`), consistent with [org.splashform.aom2.model.terminology.ArchetypeTerminology.originalLanguage]
     * and [org.splashform.resource.TranslationDetails.language] — so this one spot normalizes them.
     */
    private fun normalizeLanguageCodes(languageSection: JsonElement): JsonElement {
        val obj = languageSection.jsonObject
        return buildJsonObject {
            obj.forEach { (key, value) ->
                when (key) {
                    ORIGINAL_LANGUAGE_KEY -> put(key, JsonPrimitive(extractTermCode(value.jsonPrimitive.content)))
                    TRANSLATIONS_KEY -> put(key, normalizeTranslations(value.jsonObject))
                    else -> put(key, value)
                }
            }
        }
    }

    private fun normalizeTranslations(translations: JsonObject): JsonObject = buildJsonObject {
        translations.forEach { (lang, details) ->
            val detailsObj = details.jsonObject
            put(lang, buildJsonObject {
                detailsObj.forEach { (key, value) ->
                    if (key == LANGUAGE_KEY) put(key, JsonPrimitive(extractTermCode(value.jsonPrimitive.content)))
                    else put(key, value)
                }
            })
        }
    }

    /** `"[ISO_639-1::en]"` -> `"en"`; anything not matching that shape is passed through unchanged. */
    private fun extractTermCode(raw: String): String = TERM_CODE_PATTERN.find(raw)?.groupValues?.get(1) ?: raw

    companion object {
        private const val ORIGINAL_LANGUAGE_KEY: String = "original_language"
        private const val TRANSLATIONS_KEY: String = "translations"
        private const val LANGUAGE_KEY: String = "language"
        private val TERM_CODE_PATTERN: Regex = Regex("""^\[.*::(.*)]$""")
    }

    private val odinReader: OdinReader = OdinReader(logging, keepAntlrErrors)
    private val cadl2Reader: Cadl2Reader = Cadl2Reader(logging, keepAntlrErrors)
    private val elReader: BelReader = BelReader(logging, keepAntlrErrors)
}
