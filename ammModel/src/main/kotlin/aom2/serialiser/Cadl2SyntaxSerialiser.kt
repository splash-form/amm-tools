package org.splashform.aom2.serialiser

import org.splashform.aom2.model.primitive.ConstraintStatus

import org.splashform.aom2.common.Adl2SyntaxDefinitions
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_AFTER
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_ANY
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_ALLOW_ARCHETYPE
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_BEFORE
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_CARDINALITY
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_CLOSED
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_END_CBLOCK
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_EXCLUDE
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_EXISTENCE
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_INCLUDE
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_MATCHES
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_OCCURRENCES
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_START_CBLOCK
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_USE_ARCHETYPE
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_USE_NODE
import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.model.archetype.OperationalTemplate
import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CAttributeTuple
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CComplexObjectProxy
import org.splashform.aom2.model.constraint.CLeafObject
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.constraint.SpecialisationStatus
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.primitive.CString
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.serialiser.AnySerialiser.Companion.FMT_NEWLINE
import org.splashform.aom2.serialiser.AnySerialiser.Companion.FMT_SPACE
import org.splashform.aom2.serialiser.AnySerialiser.Companion.NATIVE_FORMAT_ITEMS
import org.splashform.aom2.serialiser.AnySerialiser.Companion.STYLE_IDENTIFIER
import org.splashform.aom2.serialiser.AnySerialiser.Companion.STYLE_INHERITED_IDENTIFIER
import org.splashform.aom2.serialiser.AnySerialiser.Companion.STYLE_KEYWORD
import org.splashform.aom2.serialiser.AnySerialiser.Companion.STYLE_OPERATOR
import org.splashform.aom2.serialiser.AnySerialiser.Companion.STYLE_REDEFINED_IDENTIFIER
import org.splashform.aom2.serialiser.AnySerialiser.Companion.STYLE_TERM_REF
import org.splashform.aom2.serialiser.AnySerialiser.Companion.STYLE_VALUE
import org.splashform.aom2.visitor.CVisitor

/**
 * Serialiser of an archetype definition (a [CComplexObject] tree) to cADL2 syntax, driven as a
 * [CVisitor] by [org.splashform.aom2.visitor.CObjectVisitorIterator]; the output is in [result].
 * Converted from the Eiffel `CADL_SYNTAX_SERIALISER`, with the symbol and format tables of the
 * Eiffel `NATIVE_CADL_SERIALISATION_PROFILE` and `NATIVE_SERIALISATION_PROFILE`.
 *
 * The definition is serialised as it is in the model, so RM multiplicities (existence,
 * cardinality, occurrences) only appear in the output if they have been added to it, e.g. in an
 * operational template generated with RM multiplicities included.
 *
 * Differences from the Eiffel original:
 *  - no comments ("-- term text") are output after nodes, coded constraints or `use_node` target
 *    paths, so `serialise_comment`, `last_coded_constraint_comment` and the use of `safe_comment`
 *    are not converted; [language] is retained for future use;
 *  - C_STRING values are output without cleaning (`as_string_clean`), since the model keeps the
 *    escape sequences of the source text in the string values;
 *  - `odin_engine` (only used for ADL 1.4 C_DV_QUANTITY) is not converted.
 */
class Cadl2SyntaxSerialiser(archetyped: Archetyped, lang: String) : CVisitor(), AnySerialiser {

    private companion object {
        /** The keyword of the default value of an object, after its block. */
        const val DEFAULT_KEYWORD: String = ".default"
    }

    // ---------------- Initialisation ----------------

    fun initialise(archetyped: Archetyped, lang: String) {
        require(archetyped.languagesAvailable.contains(lang)) { "Language_valid: $lang" }
        language = lang
        initialise(archetyped)
        result.setLength(0)
        lastObjectInline = false
    }

    // ---------------- Access ----------------

    /** The serialised output. */
    val result: StringBuilder = StringBuilder()

    /** Language of any output linguistic elements; an exact match for one of the archetype's languages. */
    var language: String = ""
        private set

    override val symbols: Map<Int, String> = Adl2SyntaxDefinitions.CADL_SYMBOLS

    override val formatItems: Map<Int, String> = NATIVE_FORMAT_ITEMS

    /** True if the last object traversed was a primitive object output inline. */
    private var lastObjectInline: Boolean = false

    init {
        initialise(archetyped, lang)
    }

    // ---------------- Visitor ----------------

    override fun startCComplexObject(node: CComplexObject, depth: Int) {
        serialiseSiblingOrder(node, depth)
        result.append(createIndent(depth))
        serialiseTypeNodeId(node)

        // output occurrences
        serialiseOccurrences(node)

        // output 'matches {%N', unless any allowed; a prohibited object (occurrences {0}) of a flat
        // form keeps its subtree (shown as removed)
        if (hasBlock(node)) {
            result.append(applyStyle(symbol(SYM_MATCHES), STYLE_OPERATOR) + formatItem(FMT_SPACE))
            result.append(symbol(SYM_START_CBLOCK))
            result.append(formatItem(FMT_NEWLINE))
        } else if (node.hasDefaultObject) {
            // an object with only a default value: 'matches {}.default matches {...}'
            result.append(applyStyle(symbol(SYM_MATCHES), STYLE_OPERATOR) + formatItem(FMT_SPACE))
            result.append(symbol(SYM_START_CBLOCK) + symbol(SYM_END_CBLOCK))
        }
    }

    override fun endCComplexObject(node: CComplexObject, depth: Int) {
        if (hasBlock(node)) {
            // deal with attribute tuples
            node.attributeTuples.forEach { attrTuple ->
                startCAttributeTuple(attrTuple, depth + 1)
                endCAttributeTuple(depth + 1)
            }

            // output '%T}'
            result.append(createIndent(depth))
            result.append(symbol(SYM_END_CBLOCK))
        }
        node.defaultObject?.let { it -> serialiseDefaultObject(it, depth) }
        result.append(formatItem(FMT_NEWLINE))
    }

    /**
     * The default value of an object, after its block: `.default matches {`, then each attribute
     * with its single value (`value matches {2}`), or object (`defining_code matches { CODE_PHRASE
     * matches {...} }`), then `}` at [depth].
     */
    private fun serialiseDefaultObject(defaultObject: CComplexObject, depth: Int) {
        result.append(applyStyle(DEFAULT_KEYWORD, STYLE_KEYWORD) + formatItem(FMT_SPACE))
        result.append(applyStyle(symbol(SYM_MATCHES), STYLE_OPERATOR) + formatItem(FMT_SPACE) + symbol(SYM_START_CBLOCK) + formatItem(FMT_NEWLINE))
        serialiseDefaultAttributes(defaultObject, depth + 1)
        result.append(createIndent(depth) + symbol(SYM_END_CBLOCK))
    }

    private fun serialiseDefaultAttributes(obj: CComplexObject, depth: Int) {
        obj.attributes.forEach { attr ->
            result.append(createIndent(depth) + applyStyle(attr.rmAttributeName, STYLE_IDENTIFIER) + formatItem(FMT_SPACE))
            result.append(applyStyle(symbol(SYM_MATCHES), STYLE_OPERATOR) + formatItem(FMT_SPACE) + symbol(SYM_START_CBLOCK))
            when (val value = attr.children.singleOrNull()) {
                is CPrimitiveObject -> result.append(applyStyle(value.asString(), STYLE_VALUE))
                is CComplexObject -> {
                    result.append(formatItem(FMT_NEWLINE))
                    result.append(createIndent(depth + 1) + applyStyle(value.rmTypeName, STYLE_IDENTIFIER) + formatItem(FMT_SPACE))
                    result.append(applyStyle(symbol(SYM_MATCHES), STYLE_OPERATOR) + formatItem(FMT_SPACE) + symbol(SYM_START_CBLOCK) + formatItem(FMT_NEWLINE))
                    serialiseDefaultAttributes(value, depth + 2)
                    result.append(createIndent(depth + 1) + symbol(SYM_END_CBLOCK) + formatItem(FMT_NEWLINE) + createIndent(depth))
                }
                else -> {}
            }
            result.append(symbol(SYM_END_CBLOCK) + formatItem(FMT_NEWLINE))
        }
    }

    /** True if [node] has a `matches {...}` block: if it has attributes (or tuples). */
    private fun hasBlock(node: CComplexObject): Boolean = node.hasAttributes || node.hasAttributeTuples

    override fun startArchetypeSlot(node: ArchetypeSlot, depth: Int) {
        serialiseSiblingOrder(node, depth)
        result.append(createIndent(depth))
        result.append(applyStyle(symbol(SYM_ALLOW_ARCHETYPE), STYLE_KEYWORD) + formatItem(FMT_SPACE))
        serialiseTypeNodeId(node)

        if (node.isClosed)
            // output 'closed '
            result.append(applyStyle(symbol(SYM_CLOSED), STYLE_KEYWORD) + formatItem(FMT_SPACE))
        else {
            // output occurrences
            serialiseOccurrences(node)

            // output 'matches {%N'
            if (!node.anyAllowed) {
                result.append(applyStyle(symbol(SYM_MATCHES), STYLE_OPERATOR) + formatItem(FMT_SPACE))
                result.append(symbol(SYM_START_CBLOCK))
                result.append(formatItem(FMT_NEWLINE))
            }
        }
    }

    override fun endArchetypeSlot(node: ArchetypeSlot, depth: Int) {
        when {
            node.isClosed || node.anyAllowed ->
                result.append(formatItem(FMT_NEWLINE))

            // output includes & excludes, indent the end block, since must be on new line
            else -> {
                if (node.hasAnyIncludes) {
                    result.append(createIndent(depth + 1) + applyStyle(symbol(SYM_INCLUDE), STYLE_KEYWORD) + formatItem(FMT_NEWLINE))
                    node.includes.forEach { it -> result.append(createIndent(depth + 2) + it.asString() + formatItem(FMT_NEWLINE)) }
                }
                if (node.hasAnyExcludes) {
                    result.append(createIndent(depth + 1) + applyStyle(symbol(SYM_EXCLUDE), STYLE_KEYWORD) + formatItem(FMT_NEWLINE))
                    node.excludes.forEach { it -> result.append(createIndent(depth + 2) + it.asString() + formatItem(FMT_NEWLINE)) }
                }
                result.append(createIndent(depth))
                result.append(symbol(SYM_END_CBLOCK))
                result.append(formatItem(FMT_NEWLINE))
            }
        }
    }

    override fun startCAttribute(node: CAttribute, depth: Int) {
        // ignore attrs which are in c_attribute_tuples
        if (!node.isSecondOrderConstrained) {
            // path-compressed output form
            val p = if (node.hasDifferentialPath) node.path else node.rmAttributeName
            result.append(createIndent(depth) + applyStyle(p, identifierStyle(node)) + formatItem(FMT_SPACE))

            serialiseExistence(node)
            serialiseCardinality(node)

            // output 'matches {%N', with any constraint strength: 'matches {preferred %N'
            // a prohibited attribute (existence {0}) of a flat form keeps its objects (shown as removed)
            if (node.hasChildren) {
                result.append(applyStyle(symbol(SYM_MATCHES), STYLE_OPERATOR) + formatItem(FMT_SPACE))
                result.append(symbol(SYM_START_CBLOCK))
                node.constraintStatus?.takeIf { it -> it != ConstraintStatus.REQUIRED }?.let { it ->
                    result.append(applyStyle(it.keyword, STYLE_KEYWORD) + formatItem(FMT_SPACE))
                }
                result.append(formatItem(FMT_NEWLINE))
            }
        }
    }

    override fun endCAttribute(node: CAttribute, depth: Int) {
        // ignore attrs which are in c_attribute_tuples
        if (!node.isSecondOrderConstrained) {
            when {
                // for inline objects, output '}'
                lastObjectInline -> {
                    result.append(symbol(SYM_END_CBLOCK))
                    lastObjectInline = false
                }

                node.hasChildren -> {
                    result.append(createIndent(depth))
                    result.append(symbol(SYM_END_CBLOCK))
                }
            }
            result.append(formatItem(FMT_NEWLINE))
        }
    }

    override fun startCComplexObjectProxy(node: CComplexObjectProxy, depth: Int) {
        result.append(createIndent(depth) + applyStyle(symbol(SYM_USE_NODE), STYLE_KEYWORD) + formatItem(FMT_SPACE))
        serialiseTypeNodeId(node)
        if (!node.useTargetOccurrences)
            serialiseOccurrences(node)
        result.append(node.targetPath)
        result.append(formatItem(FMT_NEWLINE))
    }

    /**
     * Enter a [CArchetypeRoot]: if it has no children, the archetype is in differential (or
     * flat, non-OPT) form; else it is in an operational template, and its terminology is pushed
     * onto [terminologies].
     */
    override fun startCArchetypeRoot(node: CArchetypeRoot, depth: Int) {
        result.append(createIndent(depth))

        val expandedInOpt = archetyped is OperationalTemplate && node.hasAttributes
        if (expandedInOpt)
            terminologies.addLast((archetyped as OperationalTemplate).componentTerminology(node.archetypeRef))

        // output '%Tuse_archetype TYPE[node_id, archetype_id] '
        result.append(applyStyle(symbol(SYM_USE_ARCHETYPE), STYLE_KEYWORD) + formatItem(FMT_SPACE))
        result.append(applyStyle(node.rmTypeName, identifierStyle(node)))
        result.append(applyStyle("[" + node.nodeId + ", " + node.archetypeRef + "]", STYLE_TERM_REF))
        result.append(formatItem(FMT_SPACE))
        serialiseOccurrences(node)

        // for OPTs, output 'matches {'
        if (expandedInOpt) {
            result.append(applyStyle(symbol(SYM_MATCHES), STYLE_OPERATOR) + formatItem(FMT_SPACE))
            result.append(symbol(SYM_START_CBLOCK))
        }
        result.append(formatItem(FMT_NEWLINE))
    }

    override fun endCArchetypeRoot(node: CArchetypeRoot, depth: Int) {
        if (archetyped is OperationalTemplate && node.hasAttributes) {
            // output '%T}%N'
            result.append(createIndent(depth))
            result.append(symbol(SYM_END_CBLOCK))
            node.defaultObject?.let { it -> serialiseDefaultObject(it, depth) }
            result.append(formatItem(FMT_NEWLINE))

            // pop terminology of the current component archetype off the stack
            terminologies.removeLast()
        }
    }

    override fun startCLeafObject(node: CLeafObject, depth: Int) {}

    override fun startCPrimitiveObject(node: CPrimitiveObject, depth: Int) {
        doAnyCPrimitiveObject(node, depth) { serialiseCPrimitive(node) }
    }

    override fun startCTerminologyCode(node: CTerminologyCode, depth: Int) {
        doAnyCPrimitiveObject(node, depth) { serialiseCTerminologyCode(node) }
    }

    override fun startCString(node: CString, depth: Int) {
        doAnyCPrimitiveObject(node, depth) { serialiseCString(node) }
    }

    // ---------------- Implementation ----------------

    /** Output an attribute tuple, i.e. `[attr1, attr2, ...] matches {` followed by the tuples, one per line. */
    private fun startCAttributeTuple(attrTuple: CAttributeTuple, depth: Int) {
        // output '[attr1, attr2, ...] matches {'
        result.append(createIndent(depth) + "[")
        result.append(attrTuple.members.joinToString(", ") { it -> it.rmAttributeName })
        result.append("]" + formatItem(FMT_SPACE))
        result.append(applyStyle(symbol(SYM_MATCHES), STYLE_OPERATOR) + formatItem(FMT_SPACE))
        result.append(symbol(SYM_START_CBLOCK))
        result.append(formatItem(FMT_NEWLINE))

        // loop across the tuples, and in each, the attributes contributing to the tuple
        attrTuple.tuples.forEachIndexed { i, primTuple ->
            result.append(createIndent(depth + 1))
            result.append(Adl2SyntaxDefinitions.TUPLE_LEFT_DELIMITER)
            primTuple.members.forEachIndexed { j, cpo ->
                result.append(symbol(SYM_START_CBLOCK))
                when (cpo) {
                    is CString -> serialiseCString(cpo)
                    else -> serialiseCPrimitive(cpo)
                }
                result.append(symbol(SYM_END_CBLOCK))
                if (j < primTuple.members.size - 1)
                    result.append(", ")
            }
            result.append(Adl2SyntaxDefinitions.TUPLE_RIGHT_DELIMITER)
            if (i < attrTuple.tuples.size - 1)
                result.append(",")
            lastObjectInline = false
            result.append(formatItem(FMT_NEWLINE))
        }
    }

    private fun endCAttributeTuple(depth: Int) {
        result.append(createIndent(depth) + symbol(SYM_END_CBLOCK))
        result.append(formatItem(FMT_NEWLINE))
    }

    /** Output 'occurrences matches {N..M} ', if [node] has occurrences. */
    private fun serialiseOccurrences(node: CObject) {
        node.occurrences?.let { occ ->
            result.append(applyStyle(symbol(SYM_OCCURRENCES), STYLE_OPERATOR) + formatItem(FMT_SPACE))
            result.append(applyStyle(symbol(SYM_MATCHES), STYLE_OPERATOR) + formatItem(FMT_SPACE))
            result.append(symbol(SYM_START_CBLOCK) + applyStyle(occ.asString(), STYLE_VALUE) + symbol(SYM_END_CBLOCK) + formatItem(FMT_SPACE))
        }
    }

    /** Output 'existence matches {N..M} ', if [node] has existence; can only be 0..1 or 1..1. */
    private fun serialiseExistence(node: CAttribute) {
        node.existence?.let { ex ->
            result.append(applyStyle(symbol(SYM_EXISTENCE), STYLE_OPERATOR) + formatItem(FMT_SPACE))
            result.append(applyStyle(symbol(SYM_MATCHES), STYLE_OPERATOR) + formatItem(FMT_SPACE))
            result.append(symbol(SYM_START_CBLOCK) + applyStyle(ex.asString(), STYLE_VALUE) + symbol(SYM_END_CBLOCK) + formatItem(FMT_SPACE))
        }
    }

    /** Output 'cardinality matches {N..M; ordered} ', if [node] is multiple and has cardinality. */
    private fun serialiseCardinality(node: CAttribute) {
        val card = node.cardinality
        if (node.isMultiple && card != null) {
            result.append(applyStyle(symbol(SYM_CARDINALITY), STYLE_OPERATOR) + formatItem(FMT_SPACE))
            result.append(applyStyle(symbol(SYM_MATCHES), STYLE_OPERATOR) + formatItem(FMT_SPACE))
            result.append(symbol(SYM_START_CBLOCK) + applyStyle(card.asString(), STYLE_VALUE) + symbol(SYM_END_CBLOCK) + formatItem(FMT_SPACE))
        }
    }

    /** Output the sibling order of [node] if this is a differential archetype (it should not be there otherwise). */
    private fun serialiseSiblingOrder(node: CObject, depth: Int) {
        val sibOrd = node.siblingOrder
        if (differentialView && sibOrd != null) {
            result.append(createIndent(depth))
            result.append(applyStyle(symbol(if (sibOrd.isAfter) SYM_AFTER else SYM_BEFORE), STYLE_KEYWORD) + formatItem(FMT_SPACE))
            result.append(applyStyle("[" + sibOrd.siblingNodeId + "]", STYLE_TERM_REF))
            result.append(formatItem(FMT_NEWLINE))
        }
    }

    /** Output 'TYPE[node_id] ', common to all [CObject]s. */
    private fun serialiseTypeNodeId(node: CObject) {
        result.append(applyStyle(node.rmTypeName, identifierStyle(node)))
        result.append(applyStyle("[" + node.nodeId + "]", STYLE_TERM_REF))
        result.append(formatItem(FMT_SPACE))
    }

    private fun serialiseCPrimitive(node: CPrimitiveObject) {
        result.append(applyStyle(node.asString(), STYLE_VALUE))
    }

    private fun serialiseCString(node: CString) {
        result.append(applyStyle(node.asString(), STYLE_VALUE))
    }

    private fun serialiseCTerminologyCode(node: CTerminologyCode) {
        result.append(applyStyle(node.asString(), STYLE_TERM_REF))
    }

    /** The formatting identifier style appropriate to the specialisation status of [constraint]. */
    private fun identifierStyle(constraint: ArchetypeConstraint): Int =
        when (constraint.specialisationStatus) {
            SpecialisationStatus.INHERITED -> STYLE_INHERITED_IDENTIFIER
            SpecialisationStatus.REDEFINED -> STYLE_REDEFINED_IDENTIFIER
            else -> STYLE_IDENTIFIER
        }

    /**
     * Serialise any kind of [CPrimitiveObject] inline, using [serialiseConstraint] to output its
     * constraint, or `*` if it has none. A primitive object's node id is generated on
     * materialisation, so it is never serialised.
     */
    private fun doAnyCPrimitiveObject(node: CPrimitiveObject, depth: Int, serialiseConstraint: () -> Unit) {
        // ignore objs which are under c_attribute_tuples
        if (!node.isSecondOrderConstrained) {
            // remove last newline due to C_ATTRIBUTE
            result.setLength(result.length - formatItem(FMT_NEWLINE).length)
            val start = result.length
            serialiseConstraint()
            if (result.length == start)
                result.append(applyStyle(symbol(SYM_ANY), STYLE_OPERATOR))

            // mark as inline
            lastObjectInline = true
        }
    }
}
