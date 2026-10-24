package org.splashform.adl2Shredder

import org.antlr.v4.kotlinruntime.*
import org.antlr.v4.kotlinruntime.tree.ParseTreeListener
import org.antlr.v4.kotlinruntime.tree.ParseTreeWalker
import org.splashform.ammParser.generated.Adl2Lexer
import org.splashform.ammParser.generated.Adl2Parser
import org.splashform.grammarUtils.common.SyntaxReader


class Adl2Shredder(logging: Boolean, keepAntlrErrors: Boolean) :
    SyntaxReader<Adl2Lexer, Adl2Parser>(logging, keepAntlrErrors)
{

    /** The parsed tree from the last [read] call, regardless of whether it had errors. */
    var resultTree: Adl2Parser.AdlObjectContext? = null
        private set

    // ---------------------- Implementation ----------------------
    override fun createLexerParser(textStream: CharStream, listener: ParseTreeListener) {
        val newLexer = Adl2Lexer(textStream)
        lexer = newLexer
        val tokens = CommonTokenStream(newLexer)
        parser = Adl2Parser(tokens)
    }

    override fun doParse(lineOffset: Int, listener: ParseTreeListener) {
        // clear the errors in the listener
        if (listener is Adl2ShredderListener)
            listener.reset()

        // The following gives us a parse tree of the Adl2 grammar, which uses a modal lexer
        // to find all the subordinate syntax (i.e. cADl, ODIN, EL) chunks and keep them as
        // text blocks
        val adlObjectCtx: Adl2Parser.AdlObjectContext = parser!!.adlObject()
        resultTree = adlObjectCtx

        // Now we walk that tree with an Adl2 listener that grabs the syntax blocks and parses
        // each one, using Cadl2Reader, OdinReader, ElReader.
        if (errors.hasNoErrors()) {
            val walker = ParseTreeWalker()
            walker.walk(listener, adlObjectCtx)
        }

        // concatenate the errors from the subordinate Archetype sections to the tope-level error tracker
        if (listener is Adl2ShredderListener)
            listener.errorTrackers.values.forEach { errs ->
                errors.appendMessages(errs)
            }
    }
}
