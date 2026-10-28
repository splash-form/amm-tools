package org.splashform.adl2Shredder

import org.antlr.v4.kotlinruntime.CharStream
import org.antlr.v4.kotlinruntime.CommonTokenStream
import org.antlr.v4.kotlinruntime.tree.ParseTreeListener
import org.antlr.v4.kotlinruntime.tree.ParseTreeWalker
import org.splashform.ammParser.generated.OdinLexer
import org.splashform.ammParser.generated.OdinParser
import org.splashform.grammarUtils.common.SyntaxReader

class OdinReader(logging: Boolean, keepAntlrErrors: Boolean) :
    SyntaxReader<OdinLexer, OdinParser>(logging, keepAntlrErrors)
{

    /** The parsed tree from the last [read] call, regardless of whether it had errors. */
    var resultTree: OdinParser.OdinObjectContext? = null
        private set

    // ---------------------- Implementation ----------------------
    override fun createLexerParser(textStream: CharStream, listener: ParseTreeListener) {
        val newLexer = OdinLexer(textStream)
        lexer = newLexer
        val tokens = CommonTokenStream(newLexer)
        parser = OdinParser(tokens)
    }

    override fun doParse(lineOffset: Int, listener: ParseTreeListener) {
        val odinObjectCtx: OdinParser.OdinObjectContext = parser!!.odinObject()
        resultTree = odinObjectCtx

        // perform second level parsing if artefact well-formed
        if (errors.hasNoErrors()) {
            val walker = ParseTreeWalker()
            walker.walk(listener, odinObjectCtx)
        }
    }
}