package org.splashform.adl14Converter

import kotlinx.serialization.json.JsonElement
import org.antlr.v4.kotlinruntime.CharStream
import org.antlr.v4.kotlinruntime.CharStreams
import org.antlr.v4.kotlinruntime.CommonTokenStream
import org.antlr.v4.kotlinruntime.tree.ParseTreeListener
import org.antlr.v4.kotlinruntime.tree.TerminalNode
import org.splashform.adl14Converter.generated.Adl14Lexer
import org.splashform.adl14Converter.generated.Adl14Parser
import org.splashform.adl14Converter.generated.Cadl14Lexer
import org.splashform.adl14Converter.generated.Cadl14Parser
import org.splashform.adl14Converter.generated.Cadl14ParserBaseListener
import org.splashform.adl2Shredder.OdinJsonConverter
import org.splashform.adl2Shredder.OdinReader
import org.splashform.adl2Parser.OdinShredderListener
import org.splashform.grammarUtils.antlr.ANTLRParserErrors
import org.splashform.grammarUtils.common.SyntaxReader

/**
 * The sections of an ADL 1.4 archetype, as read by [Adl14Reader]: the ODIN sections as JSON
 * trees (as by the ADL 2 shredder's [OdinJsonConverter]), and the definition as its cADL 1.4
 * parse tree. A section is null if it had syntax errors (in [Adl14Reader.errors]).
 */
class Adl14Source {

    /** The archetype id, as in the source. */
    var archetypeId: String = ""

    /** The meta-data items of the header, e.g. `adl_version` -> `1.4`; flags map to null. */
    val metaData: MutableMap<String, String?> = linkedMapOf()

    /** The id of the specialisation parent, if any. */
    var parentId: String? = null

    /** The concept code, e.g. `at0000` or `at0000.1`. */
    var conceptCode: String = ""

    var language: JsonElement? = null

    var description: JsonElement? = null

    var definition: Cadl14Parser.CRootObjectContext? = null

    /** The text of the `invariant` section, if any (not converted). */
    var invariantText: String? = null

    var ontology: JsonElement? = null
}

/**
 * Reads an ADL 1.4 archetype into an [Adl14Source]: the top level with the line-oriented
 * [Adl14Parser], each ODIN section with the ADL 2 shredder's [OdinReader], and the definition
 * with [Cadl14Parser]. All syntax errors are in [errors], with the line numbers of the file.
 */
class Adl14Reader(logging: Boolean, keepAntlrErrors: Boolean) :
    SyntaxReader<Adl14Lexer, Adl14Parser>(logging, keepAntlrErrors) {

    companion object {
        const val LANGUAGE_SECTION_NAME: String = "language"
        const val DESCRIPTION_SECTION_NAME: String = "description"
        const val DEFINITION_SECTION_NAME: String = "definition"
        const val ONTOLOGY_SECTION_NAME: String = "ontology"
        private const val BYTE_ORDER_MARK: Char = '﻿'

        /** Read the ADL 1.4 [text]; [tag] identifies it in error messages. */
        fun readText(text: String, tag: String): Pair<Adl14Source, ANTLRParserErrors> {
            val reader = Adl14Reader(logging = false, keepAntlrErrors = false)
            val normalised = text.trimStart(BYTE_ORDER_MARK).let { it -> if (it.endsWith("\n")) it else it + "\n" }
            reader.read(CharStreams.fromString(normalised), tag, 0, Cadl14ParserBaseListener())
            return Pair(reader.result, reader.errors)
        }
    }

    /** The result of the last [read]. */
    var result: Adl14Source = Adl14Source()
        private set

    private val odinReader: OdinReader = OdinReader(logging, keepAntlrErrors)

    private val cadl14Reader: Cadl14Reader = Cadl14Reader(logging, keepAntlrErrors)

    // ---------------------- Implementation ----------------------
    override fun createLexerParser(textStream: CharStream, listener: ParseTreeListener) {
        val newLexer = Adl14Lexer(textStream)
        lexer = newLexer
        parser = Adl14Parser(CommonTokenStream(newLexer))
    }

    override fun doParse(lineOffset: Int, listener: ParseTreeListener) {
        result = Adl14Source()
        val archetype = parser!!.adlObject().archetype()
        if (errors.hasErrors() || archetype == null)
            return

        result.archetypeId = archetype.archetypeId().text
        archetype.metaData()?.metaDataItem()?.forEach { item ->
            item.metaDataValueItem()?.let { it -> result.metaData[it.ALPHANUM_ID().text] = it.metaDataItemValue().text }
            item.metaDataFlag()?.let { it -> result.metaData[it.ALPHANUM_ID().text] = null }
        }
        archetype.specializeSection()?.let { it -> result.parentId = (it.ARCHETYPE_HRID() ?: it.ARCHETYPE_REF())?.text }
        result.conceptCode = archetype.conceptSection().CONCEPT_CODE().text.trim('[', ']').trim()

        result.language = readOdin(archetype.languageSection().odinText().ODIN_LINE(), LANGUAGE_SECTION_NAME,
            archetype.languageSection().LANGUAGE_HEADER().symbol.line)
        result.description = readOdin(archetype.descriptionSection().odinText().ODIN_LINE(), DESCRIPTION_SECTION_NAME,
            archetype.descriptionSection().DESCRIPTION_HEADER().symbol.line)

        val definitionSection = archetype.definitionSection()
        cadl14Reader.read(CharStreams.fromString(linesText(definitionSection.cadlText().CADL_LINE())),
            DEFINITION_SECTION_NAME, definitionSection.DEFINITION_HEADER().symbol.line, Cadl14ParserBaseListener())
        errors.appendMessages(cadl14Reader.errors)
        result.definition = if (cadl14Reader.errors.hasNoErrors()) cadl14Reader.resultTree else null

        result.invariantText = archetype.invariantSection()?.invariantText()?.INVARIANT_LINE()?.let { it -> linesText(it) }

        result.ontology = readOdin(archetype.ontologySection().odinText().ODIN_LINE(), ONTOLOGY_SECTION_NAME,
            archetype.ontologySection().ONTOLOGY_HEADER().symbol.line)
    }

    private fun readOdin(lines: List<TerminalNode>, sectionName: String, headerLine: Int): JsonElement? {
        odinReader.read(CharStreams.fromString(linesText(lines)), sectionName, headerLine, OdinShredderListener())
        errors.appendMessages(odinReader.errors)
        val tree = odinReader.resultTree
        return if (odinReader.errors.hasNoErrors() && tree != null) OdinJsonConverter.toJson(tree) else null
    }

    private fun linesText(lines: List<TerminalNode>): String = lines.joinToString("") { it -> it.text }
}

/** Reads the cADL 1.4 text of a definition section with [Cadl14Parser], keeping the parse tree. */
class Cadl14Reader(logging: Boolean, keepAntlrErrors: Boolean) :
    SyntaxReader<Cadl14Lexer, Cadl14Parser>(logging, keepAntlrErrors) {

    /** The parse tree of the last [read], regardless of whether it had errors. */
    var resultTree: Cadl14Parser.CRootObjectContext? = null
        private set

    override fun createLexerParser(textStream: CharStream, listener: ParseTreeListener) {
        val newLexer = Cadl14Lexer(textStream)
        lexer = newLexer
        parser = Cadl14Parser(CommonTokenStream(newLexer))
    }

    override fun doParse(lineOffset: Int, listener: ParseTreeListener) {
        resultTree = parser!!.cRootObject()
    }
}
