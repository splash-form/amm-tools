package org.splashform.adl2Shredder

import cadlReader.Cadl2SimpleListener
import elReader.ElSimpleListener
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.antlr.v4.kotlinruntime.ParserRuleContext
import org.antlr.v4.kotlinruntime.tree.ErrorNode
import org.antlr.v4.kotlinruntime.tree.TerminalNode
import org.splashform.adl2Parser.Adl2ReaderDefinitions
import org.splashform.adl2Parser.BelReader
import org.splashform.adl2Parser.OdinReader
import org.splashform.adl2Parser.OdinShredderListener
import org.splashform.ammParser.generated.Adl2Parser
import org.splashform.ammParser.generated.Adl2ParserBaseListener
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.grammarUtils.Logger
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
    lineOffset: Int
) : Adl2ParserBaseListener() {

    private val odinReader: OdinReader = OdinReader(logging, keepAntlrErrors)
    private val cadl2Reader: Cadl2Reader = Cadl2Reader(logging, keepAntlrErrors)
    private val elReader: BelReader = BelReader(logging, keepAntlrErrors)

    private val lineOffset: Int = lineOffset

    /** The archetype built up while walking; only valid once [enterAuthoredArchetype] has fired. */
    lateinit var result: ShreddedArchetype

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
        result = ShreddedArchetype()
    }

    override fun exitAuthoredArchetype(ctx: Adl2Parser.AuthoredArchetypeContext) {}

    /**
     * Templates/overlays/operational templates aren't shredded yet (see [ArchetypeShredder]'s
     * class doc) — [result] is deliberately left unset here, and [ArchetypeShredder] checks the
     * parse tree directly (before touching [result] at all) to detect and skip these.
     */
    override fun enterTemplate(ctx: Adl2Parser.TemplateContext) {}

    override fun exitTemplate(ctx: Adl2Parser.TemplateContext) {}

    override fun enterTemplateOverlay(ctx: Adl2Parser.TemplateOverlayContext) {}

    override fun exitTemplateOverlay(ctx: Adl2Parser.TemplateOverlayContext) {}

    override fun enterOperationalTemplate(ctx: Adl2Parser.OperationalTemplateContext) {}

    override fun exitOperationalTemplate(ctx: Adl2Parser.OperationalTemplateContext) {}

    override fun enterHeader(ctx: Adl2Parser.HeaderContext) {
        val idText = ctx.ARCHETYPE_HRID().text
        try {
            result.archetypeId = ArchetypeHrid.makeFromString(idText)
        } catch (e: IllegalArgumentException) {
            Logger.warn { "invalid archetype id '$idText'" }
        }
        ctx.metaData()?.metaDataItem()?.forEach { item -> captureMetaDataItem(item) }
    }

    override fun exitHeader(ctx: Adl2Parser.HeaderContext) {}

    override fun enterMetaData(ctx: Adl2Parser.MetaDataContext) {}

    override fun exitMetaData(ctx: Adl2Parser.MetaDataContext) {}

    override fun enterMetaDataItem(ctx: Adl2Parser.MetaDataItemContext) {}

    override fun exitMetaDataItem(ctx: Adl2Parser.MetaDataItemContext) {}

    override fun enterMetaDataValueItem(ctx: Adl2Parser.MetaDataValueItemContext) {}

    override fun exitMetaDataValueItem(ctx: Adl2Parser.MetaDataValueItemContext) {}

    override fun enterMetaDataFlag(ctx: Adl2Parser.MetaDataFlagContext) {}

    override fun exitMetaDataFlag(ctx: Adl2Parser.MetaDataFlagContext) {}

    override fun enterMetaDataItemValue(ctx: Adl2Parser.MetaDataItemValueContext) {}

    override fun exitMetaDataItemValue(ctx: Adl2Parser.MetaDataItemValueContext) {}

    override fun enterSpecializeSection(ctx: Adl2Parser.SpecializeSectionContext) {
        result.specialise = ctx.ARCHETYPE_REF().text
    }

    override fun exitSpecializeSection(ctx: Adl2Parser.SpecializeSectionContext) {}

    override fun enterLanguageSection(ctx: Adl2Parser.LanguageSectionContext) {
        result.language = readOdinSection(ctx.odinText(), Adl2ReaderDefinitions.LANGUAGE_SECTION_NAME, ctx.LANGUAGE_HEADER().symbol.line)
            ?.let { it -> normalizeLanguageCodes(it) }
    }

    override fun exitLanguageSection(ctx: Adl2Parser.LanguageSectionContext) {}

    override fun enterDescriptionSection(ctx: Adl2Parser.DescriptionSectionContext) {
        result.description = readOdinSection(ctx.odinText(), Adl2ReaderDefinitions.DESCRIPTION_SECTION_NAME, ctx.DESCRIPTION_HEADER().symbol.line)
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
        result.definitionText = linesText(ctx.cadlText().CADL_LINE())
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
        result.rulesText = linesText(ctx.elText().EL_LINE())
    }

    override fun exitRulesSection(ctx: Adl2Parser.RulesSectionContext) {}

    override fun enterRmOverlaySection(ctx: Adl2Parser.RmOverlaySectionContext) {
        result.rmOverlay = readOdinSection(ctx.odinText(), Adl2ReaderDefinitions.RM_OVERLAY_SECTION_NAME, ctx.RM_OVERLAY_HEADER().symbol.line)
    }

    override fun exitRmOverlaySection(ctx: Adl2Parser.RmOverlaySectionContext) {}

    override fun enterTerminologySection(ctx: Adl2Parser.TerminologySectionContext) {
        result.terminology = readOdinSection(ctx.odinText(), Adl2ReaderDefinitions.TERMINOLOGY_SECTION_NAME, ctx.TERMINOLOGY_HEADER().symbol.line)
    }

    override fun exitTerminologySection(ctx: Adl2Parser.TerminologySectionContext) {}

    override fun enterAnnotationsSection(ctx: Adl2Parser.AnnotationsSectionContext) {
        result.annotations = readOdinSection(ctx.odinText(), Adl2ReaderDefinitions.ANNOTATIONS_SECTION_NAME, ctx.ANNOTATIONS_HEADER().symbol.line)
    }

    override fun exitAnnotationsSection(ctx: Adl2Parser.AnnotationsSectionContext) {}

    override fun enterComponentTerminologiesSection(ctx: Adl2Parser.ComponentTerminologiesSectionContext) {
        result.componentTerminologies = readOdinSection(
            ctx.odinText(), Adl2ReaderDefinitions.COMPONENT_TERMINOLOGIES_SECTION_NAME, ctx.COMPONENT_TERMINOLOGIES_HEADER().symbol.line
        )
    }

    override fun exitComponentTerminologiesSection(ctx: Adl2Parser.ComponentTerminologiesSectionContext) {}

    override fun enterOdinText(ctx: Adl2Parser.OdinTextContext) {}

    override fun exitOdinText(ctx: Adl2Parser.OdinTextContext) {}

    override fun enterCadlText(ctx: Adl2Parser.CadlTextContext) {}

    override fun exitCadlText(ctx: Adl2Parser.CadlTextContext) {}

    override fun enterElText(ctx: Adl2Parser.ElTextContext) {}

    override fun exitElText(ctx: Adl2Parser.ElTextContext) {}

    override fun enterEveryRule(ctx: ParserRuleContext) {}

    override fun exitEveryRule(ctx: ParserRuleContext) {}

    override fun visitTerminal(node: TerminalNode) {}

    override fun visitErrorNode(node: ErrorNode) {}

    // ---------------------- Implementation ----------------------

    private fun captureMetaDataItem(ctx: Adl2Parser.MetaDataItemContext) {
        ctx.metaDataValueItem()?.let { it -> result.metadata[it.ALPHANUM_ID().text] = JsonPrimitive(it.metaDataItemValue().text) }
        ctx.metaDataFlag()?.let { it -> result.metadata[it.ALPHANUM_ID().text] = JsonPrimitive(true) }
    }

    private fun readOdinSection(odinTextCtx: Adl2Parser.OdinTextContext, sectionName: String, headerLine: Int): JsonElement? {
        odinReader.read(SyntaxUtils.textToCharStream(odinTextCtx.ODIN_LINE()), sectionName, headerLine, OdinShredderListener())
        errorTrackers[sectionName]!!.appendMessages(odinReader.errors)
        val tree = odinReader.resultTree
        return if (odinReader.errors.hasNoErrors() && tree != null) OdinJsonConverter.toJson(tree) else null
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
}
