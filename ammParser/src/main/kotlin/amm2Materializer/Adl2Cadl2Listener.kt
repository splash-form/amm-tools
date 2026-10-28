package org.splashform.amm2Materializer

import org.splashform.elParser.generated.Cadl2Parser
import org.splashform.elParser.generated.Cadl2ParserBaseListener

/**
 * Captures the root [Cadl2Parser.CRootObjectContext] of a `model/definition.cdl` parse, so it can
 * be handed to [Cadl2BuilderVisitor] afterwards. [org.splashform.elParser.cadlReader.Cadl2Reader]
 * only walks a listener over the parse tree rather than returning it (unlike
 * [org.splashform.adl2Shredder.OdinReader], which keeps its own `resultTree`) — this is the
 * listener-side equivalent for cADL2.
 */
class Adl2Cadl2Listener : Cadl2ParserBaseListener() {

    /** The parsed root, once [enterCRootObject] has fired; null if the parse never reached it. */
    var result: Cadl2Parser.CRootObjectContext? = null
        private set

    override fun enterCRootObject(ctx: Cadl2Parser.CRootObjectContext) {
        result = ctx
    }

    override fun exitCRootObject(ctx: Cadl2Parser.CRootObjectContext) {}
}
