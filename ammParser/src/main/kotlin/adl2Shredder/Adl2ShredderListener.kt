package org.splashform.adl2Shredder

import org.splashform.adl14Coding.Adl14CodeConverter
import org.splashform.adl14Coding.Adl14LineageResolver
import org.antlr.v4.kotlinruntime.CharStreams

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
    lineOffset: Int,
    convertAdl14Codes: Boolean = false,
    lineageResolver: Adl14LineageResolver? = null
) : Adl2ParserBaseListener() {

    val archetypeErrors: ANTLRParserErrors = archetypeErrors

    private val lineOffset: Int = lineOffset

    /**
     * True if ADL 1.4-coded artefacts are converted to ADL 2 coding, i.e. they are in a library
     * whose `idCoding` is `adl14`; otherwise an ADL 1.4-coded artefact is an error.
     */
    private val convertAdl14Codes: Boolean = convertAdl14Codes

    /**
     * Finds the node id codes of the specialisation parents of an ADL 1.4-coded archetype, for
     * [adl14Coding.Adl14CodeConverter]; if null, only the archetype's own definition is used.
     */
    private val lineageResolver: Adl14LineageResolver? = lineageResolver

    /**
     * Code converters of the ADL 1.4-coded artefacts (archetype, template or overlays) being built,
     * created when their definition is reached (see [enterDefinitionSection]).
     */
    private val codeConverters: MutableMap<ShreddedArchetype, Adl14CodeConverter> = mutableMapOf()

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

    /**
     * If the definition is ADL 1.4-coded (Task10), and [convertAdl14Codes], its codes, and those of
     * the following sections, are converted to ADL 2 codes, before its syntax is checked; the
     * conversions are recorded in [ShreddedArchetype.adl14CodeMap] (Task10).
     */
    override fun enterDefinitionSection(ctx: Adl2Parser.DefinitionSectionContext) {
        val headerLine = ctx.DEFINITION_HEADER().symbol.line
        val sourceText = linesText(ctx.cadlText().CADL_LINE())
        val isAdl14Coded = Adl14CodeConverter.isAdl14Coded(sourceText)
        val definitionText = when {
            isAdl14Coded && convertAdl14Codes -> {
                val lineageIdCodes = current.specialise?.let { it -> lineageResolver?.lineageIdCodes(it) } ?: emptySet()
                val converter = Adl14CodeConverter(sourceText, lineageIdCodes)
                codeConverters[current] = converter
                current.adl14CodeMap = converter.codeMap
                converter.convertDefinition().also { it -> reportConversionErrors(converter, headerLine) }
            }

            isAdl14Coded -> {
                archetypeErrors.addError("archetype", "ADL 1.4 coding",
                    "archetype is ADL 1.4-coded, but its library's idCoding is not adl14", headerLine + lineOffset, 0)
                sourceText
            }

            else -> sourceText
        }

        cadl2Reader.read(
            CharStreams.fromString(definitionText),
            Adl2ReaderDefinitions.DEFINITION_SECTION_NAME,
            headerLine,
            Cadl2SimpleListener()
        )
        errorTrackers[Adl2ReaderDefinitions.DEFINITION_SECTION_NAME]!!.appendMessages(cadl2Reader.errors)
        current.definitionText = definitionText
    }

    override fun exitDefinitionSection(ctx: Adl2Parser.DefinitionSectionContext) {}

    override fun enterRulesSection(ctx: Adl2Parser.RulesSectionContext) {
        val sourceText = linesText(ctx.elText().EL_LINE())
        val converter = codeConverters[current]
        val rulesText = converter?.convertRules(sourceText)?.also { it -> reportConversionErrors(converter, ctx.RULES_HEADER().symbol.line) } ?: sourceText
        elReader.read(
            CharStreams.fromString(rulesText),
            Adl2ReaderDefinitions.RULES_SECTION_NAME,
            ctx.RULES_HEADER().symbol.line,
            ElSimpleListener()
        )
        errorTrackers[Adl2ReaderDefinitions.RULES_SECTION_NAME]!!.appendMessages(elReader.errors)
        current.rulesText = rulesText
    }

    override fun exitRulesSection(ctx: Adl2Parser.RulesSectionContext) {}

    /** If the artefact is ADL 1.4-coded, the codes of the section (in its paths and aliases) are converted. */
    override fun enterRmOverlaySection(ctx: Adl2Parser.RmOverlaySectionContext) {
        val rmOverlay = readOdinSection(ctx.odinText(),
            Adl2ReaderDefinitions.RM_OVERLAY_SECTION_NAME, ctx.RM_OVERLAY_HEADER().symbol.line)
        current.rmOverlay = rmOverlay?.let { it -> codeConverters[current]?.convertRmOverlay(it) ?: it }
    }

    override fun exitRmOverlaySection(ctx: Adl2Parser.RmOverlaySectionContext) {}

    override fun enterTerminologySection(ctx: Adl2Parser.TerminologySectionContext) {
        val headerLine = ctx.TERMINOLOGY_HEADER().symbol.line
        val terminology = readOdinSection(ctx.odinText(), Adl2ReaderDefinitions.TERMINOLOGY_SECTION_NAME, headerLine)
        val converter = codeConverters[current]
        current.terminology = if (terminology != null && converter != null)
            converter.convertTerminology(terminology).also { it -> reportConversionErrors(converter, headerLine) }
        else
            terminology
    }

    override fun exitTerminologySection(ctx: Adl2Parser.TerminologySectionContext) {}

    override fun enterAnnotationsSection(ctx: Adl2Parser.AnnotationsSectionContext) {
        val headerLine = ctx.ANNOTATIONS_HEADER().symbol.line
        val annotations = readOdinSection(ctx.odinText(), Adl2ReaderDefinitions.ANNOTATIONS_SECTION_NAME, headerLine)
        val converter = codeConverters[current]
        current.annotations = if (annotations != null && converter != null)
            converter.convertAnnotations(annotations).also { it -> reportConversionErrors(converter, headerLine) }
        else
            annotations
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
        codeConverters.clear()
    }

    /** Add the errors found by [converter] to [archetypeErrors], so that the artefact isn't shredded. */
    private fun reportConversionErrors(converter: Adl14CodeConverter, line: Int) {
        converter.takeErrors().forEach { it ->
            archetypeErrors.addError("archetype", "ADL 1.4 code conversion error", it, line + lineOffset, 0)
        }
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
