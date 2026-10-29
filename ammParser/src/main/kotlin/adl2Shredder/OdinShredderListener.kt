package org.splashform.adl2Parser

import org.antlr.v4.kotlinruntime.ParserRuleContext
import org.antlr.v4.kotlinruntime.tree.ErrorNode
import org.antlr.v4.kotlinruntime.tree.TerminalNode
import org.splashform.ammParser.generated.OdinParser
import org.splashform.ammParser.generated.OdinParserBaseListener
import org.splashform.ammParser.generated.OdinParserListener

/**
 * This class provides an empty implementation of [OdinParserListener],
 * which can be extended to create a listener which only needs to handle a subset
 * of the available methods.
 */
open class OdinShredderListener : OdinParserBaseListener() {

    /**
     * The default implementation does nothing.
     */
    override fun visitErrorNode(node: ErrorNode) {}
}
