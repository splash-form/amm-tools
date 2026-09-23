package org.splashform.adl2Parser

import adl2Parser.Adl2ReaderListener
import org.antlr.v4.kotlinruntime.*
import org.antlr.v4.kotlinruntime.tree.ParseTreeListener
import org.antlr.v4.kotlinruntime.tree.ParseTreeWalker
import org.splashform.ammParser.generated.Adl2Lexer
import org.splashform.ammParser.generated.Adl2Parser
import org.splashform.elParser.common.SyntaxReader


class Adl2Reader(logging: Boolean, keepAntlrErrors: Boolean) :
    SyntaxReader<Adl2Lexer, Adl2Parser>(logging, keepAntlrErrors)
{

    // ---------------------- Implementation ----------------------
    override fun createLexerParser(textStream: CharStream, listener: ParseTreeListener) {
        val newLexer = Adl2Lexer(textStream)
        lexer = newLexer
        val tokens = CommonTokenStream(newLexer)
        parser = Adl2Parser(tokens)
    }

    override fun doParse(lineOffset: Int, listener: ParseTreeListener) {
        // clear the errors in the listener
        if (listener is Adl2ReaderListener)
            listener.reset()

        // The following gives us a parse tree of the Adl2 grammar, which uses a modal lexer
        // to find all the subordinate syntax (i.e. cADl, ODIN, EL) chunks and keep them as
        // text blocks
        val adlObjectCtx: Adl2Parser.AdlObjectContext = parser!!.adlObject()

        // Now we walk that tree with an Adl2 listener that grabs the syntax blocks and parses
        // each one, using Cadl2Reader, OdinReader, ElReader.
        if (errors.hasNoErrors()) {
            val walker = ParseTreeWalker()
            walker.walk(listener, adlObjectCtx)
        }

        // concatenate the errors from the subordinate Archetype sections to the tope-level error tracker
        if (listener is Adl2ReaderListener)
            listener.errorTrackers.forEach { key, errs ->
                errors.appendMessages(errs)
            }
    }
}
