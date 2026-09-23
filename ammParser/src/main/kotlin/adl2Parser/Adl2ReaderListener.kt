// Generated from /home/thomas/Splash/splashform/amm-tools/ammParser/src/main/antlr/Adl2Parser.g4 by ANTLR 4.13.1
package adl2Parser

import cadlReader.Cadl2SimpleListener
import elReader.ElSimpleListener
import org.antlr.v4.kotlinruntime.ParserRuleContext
import org.antlr.v4.kotlinruntime.tree.ErrorNode
import org.antlr.v4.kotlinruntime.tree.TerminalNode
import org.splashform.adl2Parser.BelReader
import org.splashform.adl2Parser.OdinReader
import org.splashform.ammParser.generated.Adl2Parser
import org.splashform.ammParser.generated.Adl2ParserBaseListener
import org.splashform.antlr.ANTLRParserErrors
import org.splashform.elParser.cadlReader.Cadl2Reader
import org.splashform.elParser.common.SyntaxUtils
import org.splashform.elParser.elReader.ElReader

/**
 * An Adl2ParserListener that takes the meta-data and sub-parts of an archetype and dispatches
 * the relevant syntax readers on the sub-parts, to generate q full AMM in memory representation
 * of an archetype.
 */
class Adl2ReaderListener(
    logging: Boolean,
    keepAntlrErrors: Boolean,
    lineOffset: Int
) : Adl2ParserBaseListener() {

    private val odinReader: OdinReader = OdinReader(logging, keepAntlrErrors)
    private val cadl2Reader: Cadl2Reader = Cadl2Reader(logging, keepAntlrErrors)
    private val elReader: BelReader = BelReader(logging, keepAntlrErrors)

    private val lineOffset: Int = lineOffset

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


    /**
     * The default implementation does nothing.
     */
    override fun enterAdlObject(ctx: Adl2Parser.AdlObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitAdlObject(ctx: Adl2Parser.AdlObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterAuthoredArchetype(ctx: Adl2Parser.AuthoredArchetypeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitAuthoredArchetype(ctx: Adl2Parser.AuthoredArchetypeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterTemplate(ctx: Adl2Parser.TemplateContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitTemplate(ctx: Adl2Parser.TemplateContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterTemplateOverlay(ctx: Adl2Parser.TemplateOverlayContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitTemplateOverlay(ctx: Adl2Parser.TemplateOverlayContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterOperationalTemplate(ctx: Adl2Parser.OperationalTemplateContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitOperationalTemplate(ctx: Adl2Parser.OperationalTemplateContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterHeader(ctx: Adl2Parser.HeaderContext) {

    }

    /**
     * The default implementation does nothing.
     */
    override fun exitHeader(ctx: Adl2Parser.HeaderContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterMetaData(ctx: Adl2Parser.MetaDataContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitMetaData(ctx: Adl2Parser.MetaDataContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterMetaDataItem(ctx: Adl2Parser.MetaDataItemContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitMetaDataItem(ctx: Adl2Parser.MetaDataItemContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterMetaDataValueItem(ctx: Adl2Parser.MetaDataValueItemContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitMetaDataValueItem(ctx: Adl2Parser.MetaDataValueItemContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterMetaDataFlag(ctx: Adl2Parser.MetaDataFlagContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitMetaDataFlag(ctx: Adl2Parser.MetaDataFlagContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterMetaDataItemValue(ctx: Adl2Parser.MetaDataItemValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitMetaDataItemValue(ctx: Adl2Parser.MetaDataItemValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterSpecializeSection(ctx: Adl2Parser.SpecializeSectionContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitSpecializeSection(ctx: Adl2Parser.SpecializeSectionContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterLanguageSection(ctx: Adl2Parser.LanguageSectionContext) {
        odinReader.read(
            SyntaxUtils.textToCharStream(ctx.odinText().ODIN_LINE()),
            Adl2ReaderDefinitions.LANGUAGE_SECTION_NAME,
            ctx.LANGUAGE_HEADER().symbol.line,
            OdinSimpleListener()
        )
        errorTrackers[Adl2ReaderDefinitions.LANGUAGE_SECTION_NAME]!!.appendMessages(odinReader.errors)
    }

    /**
     * The default implementation does nothing.
     */
    override fun exitLanguageSection(ctx: Adl2Parser.LanguageSectionContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDescriptionSection(ctx: Adl2Parser.DescriptionSectionContext) {
        odinReader.read(
            SyntaxUtils.textToCharStream(ctx.odinText().ODIN_LINE()),
            Adl2ReaderDefinitions.DESCRIPTION_SECTION_NAME,
            ctx.DESCRIPTION_HEADER().symbol.line,
            OdinSimpleListener()
        )
        errorTrackers[Adl2ReaderDefinitions.DESCRIPTION_SECTION_NAME]!!.appendMessages(odinReader.errors)
    }

    /**
     * The default implementation does nothing.
     */
    override fun exitDescriptionSection(ctx: Adl2Parser.DescriptionSectionContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDefinitionSection(ctx: Adl2Parser.DefinitionSectionContext) {
        cadl2Reader.read(
            SyntaxUtils.textToCharStream(ctx.cadlText().CADL_LINE()),
            Adl2ReaderDefinitions.DEFINITION_SECTION_NAME,
            ctx.DEFINITION_HEADER().symbol.line,
            Cadl2SimpleListener()
        )
        errorTrackers[Adl2ReaderDefinitions.DEFINITION_SECTION_NAME]!!.appendMessages(cadl2Reader.errors)
    }

    /**
     * The default implementation does nothing.
     */
    override fun exitDefinitionSection(ctx: Adl2Parser.DefinitionSectionContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterRulesSection(ctx: Adl2Parser.RulesSectionContext) {
        elReader.read(
            SyntaxUtils.textToCharStream(ctx.elText().EL_LINE()),
            Adl2ReaderDefinitions.RULES_SECTION_NAME,
            ctx.RULES_HEADER().symbol.line,
            ElSimpleListener()
        )
        errorTrackers[Adl2ReaderDefinitions.RULES_SECTION_NAME]!!.appendMessages(elReader.errors)
    }

    /**
     * The default implementation does nothing.
     */
    override fun exitRulesSection(ctx: Adl2Parser.RulesSectionContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterRmOverlaySection(ctx: Adl2Parser.RmOverlaySectionContext) {
        odinReader.read(
            SyntaxUtils.textToCharStream(ctx.odinText().ODIN_LINE()),
            Adl2ReaderDefinitions.RM_OVERLAY_SECTION_NAME,
            ctx.RM_OVERLAY_HEADER().symbol.line,
            OdinSimpleListener()
        )
        errorTrackers[Adl2ReaderDefinitions.RM_OVERLAY_SECTION_NAME]!!.appendMessages(odinReader.errors)
    }

    /**
     * The default implementation does nothing.
     */
    override fun exitRmOverlaySection(ctx: Adl2Parser.RmOverlaySectionContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterTerminologySection(ctx: Adl2Parser.TerminologySectionContext) {
        odinReader.read(
            SyntaxUtils.textToCharStream(ctx.odinText().ODIN_LINE()),
            Adl2ReaderDefinitions.TERMINOLOGY_SECTION_NAME,
            ctx.TERMINOLOGY_HEADER().symbol.line,
            OdinSimpleListener()
        )
        errorTrackers[Adl2ReaderDefinitions.TERMINOLOGY_SECTION_NAME]!!.appendMessages(odinReader.errors)
    }

    /**
     * The default implementation does nothing.
     */
    override fun exitTerminologySection(ctx: Adl2Parser.TerminologySectionContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterAnnotationsSection(ctx: Adl2Parser.AnnotationsSectionContext) {
        odinReader.read(
            SyntaxUtils.textToCharStream(ctx.odinText().ODIN_LINE()),
            Adl2ReaderDefinitions.ANNOTATIONS_SECTION_NAME,
            ctx.ANNOTATIONS_HEADER().symbol.line,
            OdinSimpleListener()
        )
        errorTrackers[Adl2ReaderDefinitions.ANNOTATIONS_SECTION_NAME]!!.appendMessages(odinReader.errors)

    }

    /**
     * The default implementation does nothing.
     */
    override fun exitAnnotationsSection(ctx: Adl2Parser.AnnotationsSectionContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterComponentTerminologiesSection(ctx: Adl2Parser.ComponentTerminologiesSectionContext) {
        odinReader.read(
            SyntaxUtils.textToCharStream(ctx.odinText().ODIN_LINE()),
            Adl2ReaderDefinitions.COMPONENT_TERMINOLOGIES_SECTION_NAME,
            ctx.COMPONENT_TERMINOLOGIES_HEADER().symbol.line,
            OdinSimpleListener()
        )
        errorTrackers[Adl2ReaderDefinitions.COMPONENT_TERMINOLOGIES_SECTION_NAME]!!.appendMessages(odinReader.errors)
    }

    /**
     * The default implementation does nothing.
     */
    override fun exitComponentTerminologiesSection(ctx: Adl2Parser.ComponentTerminologiesSectionContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterOdinText(ctx: Adl2Parser.OdinTextContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitOdinText(ctx: Adl2Parser.OdinTextContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCadlText(ctx: Adl2Parser.CadlTextContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCadlText(ctx: Adl2Parser.CadlTextContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElText(ctx: Adl2Parser.ElTextContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElText(ctx: Adl2Parser.ElTextContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterEveryRule(ctx: ParserRuleContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitEveryRule(ctx: ParserRuleContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun visitTerminal(node: TerminalNode) {}

    /**
     * The default implementation does nothing.
     */
    override fun visitErrorNode(node: ErrorNode) {}


}
