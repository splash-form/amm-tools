package org.splashform.adl2Parser

import adl2Parser.Adl2ReaderListener
import org.antlr.v4.kotlinruntime.*
import org.antlr.v4.kotlinruntime.tree.ParseTreeListener
import org.antlr.v4.kotlinruntime.tree.ParseTreeWalker
import org.splashform.ammParser.generated.Adl2Lexer
import org.splashform.ammParser.generated.Adl2Parser
import org.splashform.ammParser.generated.BelLexer
import org.splashform.ammParser.generated.BelParser
import org.splashform.ammParser.generated.OdinLexer
import org.splashform.ammParser.generated.OdinParser
import org.splashform.elParser.common.SyntaxReader


class BelReader(logging: Boolean, keepAntlrErrors: Boolean) :
    SyntaxReader<BelLexer, BelParser>(logging, keepAntlrErrors)
{

    // ---------------------- Implementation ----------------------
    override fun createLexerParser(textStream: CharStream, listener: ParseTreeListener) {
        val newLexer = BelLexer(textStream)
        lexer = newLexer
        val tokens = CommonTokenStream(newLexer)
        parser = BelParser(tokens)
    }

    override fun doParse(lineOffset: Int, listener: ParseTreeListener) {
        val rules: BelParser.StatementBlockContext = parser!!.statementBlock()

        // perform second level parsing if artefact well-formed
        if (errors.hasNoErrors()) {
            val walker = ParseTreeWalker()
            walker.walk(listener, rules)
        }
    }
}
