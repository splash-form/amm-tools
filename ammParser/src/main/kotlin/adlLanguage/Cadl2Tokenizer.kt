package org.splashform.adlLanguage

import org.antlr.v4.kotlinruntime.CharStreams
import org.antlr.v4.kotlinruntime.Lexer
import org.antlr.v4.kotlinruntime.Token
import org.splashform.ammParser.generated.Adl2Lexer
import org.splashform.elParser.generated.Cadl2Lexer
import org.splashform.ammParser.generated.Adl2Lexer.Tokens as AdlTokens
import org.splashform.elParser.generated.Cadl2Lexer.Tokens as CadlTokens

// ---- Tokens ----

/** What a span of cADL text (the definition section of ADL) is, for display (e.g. colouring). */
enum class CadlTokenCategory {
    /** A keyword of cADL (e.g. `matches`, `occurrences`, `use_node`), or of the sections of ADL (e.g. `definition`). */
    KEYWORD,
    /** The name of an RM type (e.g. `OBSERVATION`, `DV_QUANTITY`). */
    RM_TYPE,
    /** The name of an RM attribute (e.g. `data`, `items`). */
    ATTRIBUTE,
    /** The code of a node (e.g. `id5`). */
    NODE_ID,
    /** A term or value set code (e.g. `at12`, `ac3`), or a term code reference (e.g. `[snomed_ct::1234]`). */
    TERM_CODE,
    /** An archetype id or reference (e.g. in `use_archetype` and slots). */
    ARCHETYPE_ID,
    STRING,
    /** A regular expression (e.g. `/.+/`). */
    REGEX,
    /** A number, date, time, duration or other literal value (but not a string), or a pattern of them (e.g. `yyyy-mm-dd`). */
    NUMBER,
    /** A `--` comment. */
    COMMENT,
    /** An operator, e.g. `|`, `..`, `<`, `*`. */
    OPERATOR,
    /** Brackets, braces, `;`, `,`, `.`, `:`, `/` (of paths). */
    PUNCTUATION,
    /** Text the lexer did not recognise. */
    BAD_CHARACTER
}

/**
 * A span of cADL text from [start] up to (not including) [end], counted in chars of the text
 * (i.e. UTF-16 units, as in a Kotlin [String]), of [category].
 */
data class CadlToken(val start: Int, val end: Int, val category: CadlTokenCategory) {

    val range: IntRange
        get() = start until end
}

/**
 * The lexical structure of cADL text (the definition section of ADL), as seen by the cADL
 * lexer of the compiler ([Cadl2Lexer]), so that whatever is shown follows the language as
 * compiled; and that of the definition sections in ADL text ([adlTokens]), found by the ADL
 * lexer ([Adl2Lexer]). Any text can be tokenised, including incomplete or wrong text: the
 * characters the lexer does not recognise become [CadlTokenCategory.BAD_CHARACTER] tokens.
 * White space is left out.
 */
object Cadl2Tokenizer {

    /** The tokens of the cADL [text], in order, not overlapping; without white space. */
    fun tokens(text: String): List<CadlToken> = tokens(text, 0, text.length)

    /**
     * The tokens of the ADL [text] (e.g. a `.adls` file, or a flat archetype or OPT serialised
     * in ADL): those of the cADL of its definition sections (one per artefact, for a template with
     * its overlays), and the keywords of its artefacts and sections (e.g. `archetype`, `language`);
     * in order, not overlapping. The rest of the text (the header, and the ODIN and rules
     * sections) has no tokens.
     */
    fun adlTokens(text: String): List<CadlToken> {
        val charIndex = charIndexOf(text)
        val result = mutableListOf<CadlToken>()
        var definitionStart: Int? = null
        allTokens(Adl2Lexer(CharStreams.fromString(text))).forEach { token ->
            val start = charIndex(token.startIndex)
            val end = charIndex(token.stopIndex + 1)
            when (token.type) {
                in SECTION_TYPES, in ARTEFACT_TYPES -> {
                    definitionStart?.let { it -> result.addAll(tokens(text, it, start)) }
                    definitionStart = if (token.type == AdlTokens.DEFINITION_HEADER) end else null
                    keywordRange(text, start, end)?.let { it -> result.add(CadlToken(it.first, it.last + 1, CadlTokenCategory.KEYWORD)) }
                }
                // a template overlay ends at the divider before it
                AdlTokens.H_CMT_LINE -> {
                    definitionStart?.let { it -> result.addAll(tokens(text, it, start)) }
                    definitionStart = null
                }
            }
        }
        definitionStart?.let { it -> result.addAll(tokens(text, it, text.length)) }
        return result
    }

    /** The tokens of the cADL of [text] from [from] up to (not including) [to]. */
    private fun tokens(text: String, from: Int, to: Int): List<CadlToken> {
        val section = text.substring(from, to)
        val charIndex = charIndexOf(section)
        val result = mutableListOf<CadlToken>()
        var previousEnd = 0
        fun addBadCharacters(until: Int) {
            // the lexer skips white space; anything else it skipped, it did not recognise
            badRanges(section, previousEnd, until).forEach { it -> result.add(CadlToken(from + it.first, from + it.last + 1, CadlTokenCategory.BAD_CHARACTER)) }
        }
        allTokens(Cadl2Lexer(CharStreams.fromString(section))).forEach { token ->
            val start = charIndex(token.startIndex)
            val end = charIndex(token.stopIndex + 1)
            if (start > previousEnd)
                addBadCharacters(start)
            when {
                end <= start -> {}
                // the `{/`, `/}`, `/;` (or with `^`) around a regex: the brace or semicolon, and the delimiter of the regex
                token.type in REGEX_DELIMITER_TYPES && end - start == 2 -> {
                    val first = CadlToken(from + start, from + start + 1, CadlTokenCategory.PUNCTUATION)
                    val second = CadlToken(from + start + 1, from + end, CadlTokenCategory.PUNCTUATION)
                    when (token.type) {
                        CadlTokens.SYM_LCURLY -> result.addAll(listOf(first, second.copy(category = CadlTokenCategory.REGEX)))
                        else -> result.addAll(listOf(first.copy(category = CadlTokenCategory.REGEX), second))
                    }
                }
                else -> result.add(CadlToken(from + start, from + end, category(token)))
            }
            previousEnd = maxOf(previousEnd, end)
        }
        if (section.length > previousEnd)
            addBadCharacters(section.length)
        return result
    }

    /** The tokens of [lexer], to the end, without reporting errors (the lexer recovers from them by itself). */
    private fun allTokens(lexer: Lexer): List<Token> {
        lexer.removeErrorListeners()
        return lexer.allTokens
    }

    // ---- Categories ----

    private fun category(token: Token): CadlTokenCategory =
        when (token.type) {
            CadlTokens.CMT_LINE -> CadlTokenCategory.COMMENT
            CadlTokens.UC_ID -> CadlTokenCategory.RM_TYPE
            CadlTokens.LC_ID -> CadlTokenCategory.ATTRIBUTE
            in NODE_ID_TYPES -> CadlTokenCategory.NODE_ID
            in TERM_CODE_TYPES -> CadlTokenCategory.TERM_CODE
            in ARCHETYPE_ID_TYPES -> CadlTokenCategory.ARCHETYPE_ID
            in STRING_TYPES -> CadlTokenCategory.STRING
            CadlTokens.DELIMITED_REGEX -> CadlTokenCategory.REGEX
            in NUMBER_TYPES -> CadlTokenCategory.NUMBER
            in PUNCTUATION_TYPES -> CadlTokenCategory.PUNCTUATION
            else -> when {
                isSymbol(token.type) && token.text?.firstOrNull()?.isLetter() == true -> CadlTokenCategory.KEYWORD
                isSymbol(token.type) -> CadlTokenCategory.OPERATOR
                else -> CadlTokenCategory.ATTRIBUTE
            }
        }

    private val symbolicNames: Array<String?> by lazy {
        val vocabulary = Cadl2Lexer(CharStreams.fromString("")).vocabulary
        Array(vocabulary.maxTokenType + 1) { it -> vocabulary.getSymbolicName(it) }
    }

    /** True if [type] is that of a keyword or operator token (named `SYM_...` in the grammars). */
    private fun isSymbol(type: Int): Boolean = symbolicNames.getOrNull(type)?.startsWith(SYMBOL_PREFIX) == true

    // ---- Text ----

    /** The range of the keyword of the header token of [text] from [start] to [end]: without the white space around it; null if none. */
    private fun keywordRange(text: String, start: Int, end: Int): IntRange? {
        val first = (start until end).firstOrNull { it -> !text[it].isWhitespace() } ?: return null
        val last = (first until end).last { it -> !text[it].isWhitespace() }
        return first..last
    }

    /** The ranges of the runs of characters of [text] from [from] to [to] that are not white space. */
    private fun badRanges(text: String, from: Int, to: Int): List<IntRange> {
        val result = mutableListOf<IntRange>()
        var index = from
        while (index < to) {
            when {
                text[index].isWhitespace() -> index++
                else -> {
                    val runEnd = (index until to).firstOrNull { it -> text[it].isWhitespace() } ?: to
                    result.add(index until runEnd)
                    index = runEnd
                }
            }
        }
        return result
    }

    /**
     * Function from the indexes of a lexer (counted in code points) to those of [text]: the
     * same, unless [text] has characters outside the Basic Multilingual Plane (e.g. emoji).
     */
    private fun charIndexOf(text: String): (Int) -> Int {
        val codePointCount = text.codePointCount(0, text.length)
        if (codePointCount == text.length)
            return { it -> it.coerceIn(0, text.length) }
        val offsets = IntArray(codePointCount + 1)
        var charIndex = 0
        (0 until codePointCount).forEach { it ->
            offsets[it] = charIndex
            charIndex += Character.charCount(text.codePointAt(charIndex))
        }
        offsets[codePointCount] = text.length
        return { it -> offsets[it.coerceIn(0, codePointCount)] }
    }

    private const val SYMBOL_PREFIX: String = "SYM_"

    /** The ADL tokens starting the artefacts (e.g. `archetype`). */
    private val ARTEFACT_TYPES: Set<Int> = setOf(
        AdlTokens.SYM_ARCHETYPE, AdlTokens.SYM_TEMPLATE, AdlTokens.SYM_TEMPLATE_OVERLAY, AdlTokens.SYM_OPERATIONAL_TEMPLATE
    )

    /** The ADL tokens of the headers of the sections. */
    private val SECTION_TYPES: Set<Int> = setOf(
        AdlTokens.SPECIALIZE_HEADER, AdlTokens.LANGUAGE_HEADER, AdlTokens.DESCRIPTION_HEADER, AdlTokens.DEFINITION_HEADER,
        AdlTokens.RULES_HEADER, AdlTokens.RM_OVERLAY_HEADER, AdlTokens.TERMINOLOGY_HEADER, AdlTokens.ANNOTATIONS_HEADER,
        AdlTokens.COMPONENT_TERMINOLOGIES_HEADER
    )

    /** The tokens that may include the delimiter of a regex (see [Cadl2Lexer]). */
    private val REGEX_DELIMITER_TYPES: Set<Int> = setOf(CadlTokens.SYM_LCURLY, CadlTokens.SYM_RCURLY, CadlTokens.SYM_SEMI_COLON)

    private val NODE_ID_TYPES: Set<Int> = setOf(CadlTokens.ID_CODE, CadlTokens.ROOT_ID_CODE)

    private val TERM_CODE_TYPES: Set<Int> = setOf(
        CadlTokens.AT_CODE, CadlTokens.AC_CODE, CadlTokens.ADL14_AT_CODE, CadlTokens.ADL14_AC_CODE,
        CadlTokens.LOCAL_TERM_CODE_ID, CadlTokens.QUALIFIED_TERM_CODE_ID, CadlTokens.QUALIFIED_TERM_CODE_REF
    )

    private val ARCHETYPE_ID_TYPES: Set<Int> = setOf(
        CadlTokens.ARCHETYPE_HRID, CadlTokens.ARCHETYPE_REF, CadlTokens.ARCHETYPE_ID_ROOT, CadlTokens.OBJECT_VERSION_ID
    )

    private val STRING_TYPES: Set<Int> = setOf(CadlTokens.STRING, CadlTokens.STRING_LIT, CadlTokens.CHARACTER)

    private val NUMBER_TYPES: Set<Int> = setOf(
        CadlTokens.INTEGER, CadlTokens.REAL, CadlTokens.REAL_PERCENT, CadlTokens.SCI_INTEGER, CadlTokens.SCI_REAL,
        CadlTokens.ISO8601_DATE_AUGMENTED, CadlTokens.ISO8601_TIME_AUGMENTED, CadlTokens.ISO8601_DATE_TIME_AUGMENTED,
        CadlTokens.ISO8601_DURATION, CadlTokens.DATE_CONSTRAINT_PATTERN, CadlTokens.TIME_CONSTRAINT_PATTERN,
        CadlTokens.DATE_TIME_CONSTRAINT_PATTERN, CadlTokens.DURATION_CONSTRAINT_PATTERN, CadlTokens.GUID, CadlTokens.UUID,
        CadlTokens.VERSION_ID, CadlTokens.SYM_TRUE, CadlTokens.SYM_FALSE
    )

    private val PUNCTUATION_TYPES: Set<Int> = setOf(
        CadlTokens.SYM_SEMI_COLON, CadlTokens.SYM_COMMA, CadlTokens.SYM_DOT, CadlTokens.SYM_COLON, CadlTokens.SYM_SLASH,
        CadlTokens.SYM_NAMESPACE_SEP, CadlTokens.SYM_LPAREN, CadlTokens.SYM_RPAREN, CadlTokens.SYM_LBRACKET,
        CadlTokens.SYM_RBRACKET, CadlTokens.SYM_LCURLY, CadlTokens.SYM_RCURLY
    )
}
