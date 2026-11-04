package org.splashform.aom2.serialiser

/**
 * Common features of serialisers, derived from the Eiffel `ANY_SERIALISER`, simplified: there are
 * no serialisation profiles, so each implementing serialiser supplies its own tables of
 * [symbols] and [formatItems] (in the Eiffel original, from the profile classes such as
 * `NATIVE_CADL_SERIALISATION_PROFILE` and `NATIVE_SERIALISATION_PROFILE`).
 *
 * [applyStyle] is a null operation for now; the style argument is retained so that the styles
 * of the Eiffel original are kept in the serialiser code, for later use (e.g. HTML output).
 */
interface AnySerialiser {

    companion object {
        // ---------------- Format items ----------------

        const val FMT_SPACE: Int = 100
        const val FMT_INDENT: Int = 101
        const val FMT_NEWLINE: Int = 102
        const val FMT_DOC_START: Int = 103
        const val FMT_DOC_END: Int = 104
        const val FMT_DOC_STYLES: Int = 105
        const val FMT_START_BODY: Int = 106
        const val FMT_END_BODY: Int = 107
        const val FMT_START_SPAN: Int = 108
        const val FMT_END_SPAN: Int = 109
        const val FMT_COMMENT: Int = 110
        const val FMT_START_TITLE: Int = 111
        const val FMT_END_TITLE: Int = 112
        const val FMT_META_ITEM: Int = 113
        const val FMT_LIST_ITEM_SEPARATOR: Int = 114
        const val FMT_ASSUMED_VALUE_SEPARATOR: Int = 115
        const val FMT_IDENTIFIER: Int = 116

        // ---------------- Styles ----------------

        const val STYLE_KEYWORD: Int = 200
        const val STYLE_IDENTIFIER: Int = 201
        const val STYLE_OPERATOR: Int = 202
        const val STYLE_TERM_REF: Int = 203
        const val STYLE_VALUE: Int = 204
        const val STYLE_COMMENT: Int = 205
        const val STYLE_INHERITED_IDENTIFIER: Int = 301
        const val STYLE_REDEFINED_IDENTIFIER: Int = 401

        /** Format items of native (i.e. plain text) output, from the Eiffel `NATIVE_SERIALISATION_PROFILE`. */
        val NATIVE_FORMAT_ITEMS: Map<Int, String> = mapOf(
            FMT_SPACE to " ",
            FMT_COMMENT to "-- ",
            FMT_NEWLINE to "\n",
            FMT_INDENT to "\t",
            FMT_DOC_START to "",
            FMT_DOC_END to "",
            FMT_DOC_STYLES to "",
            FMT_START_BODY to "",
            FMT_END_BODY to "\n",
            FMT_START_SPAN to "",
            FMT_END_SPAN to "",
            FMT_START_TITLE to "",
            FMT_END_TITLE to "",
            FMT_META_ITEM to "",
            FMT_LIST_ITEM_SEPARATOR to ", ",
            FMT_ASSUMED_VALUE_SEPARATOR to "; "
        )

        /** Characters needing quoting in native output, and their quoted forms. */
        val NATIVE_QUOTE_CHARACTERS: Map<Char, String> = mapOf(
            '\\' to "\\\\",
            '"' to "\\\""
        )
    }

    // ---------------- Tables ----------------

    /** Keywords and other symbols of the output syntax, keyed by `SYM_XXX` code. */
    val symbols: Map<Int, String>

    /** Formatting items of the output syntax, keyed by `FMT_XXX` code. */
    val formatItems: Map<Int, String>

    /** Characters needing quoting in the output syntax, and their quoted forms. */
    val quoteCharacters: Map<Char, String>
        get() = NATIVE_QUOTE_CHARACTERS

    // ---------------- Access ----------------

    /** Symbol string for [symId]. */
    fun symbol(symId: Int): String = requireNotNull(symbols[symId]) { "has_symbol($symId)" }

    /** Formatting string for [fmtId]. */
    fun formatItem(fmtId: Int): String = requireNotNull(formatItems[fmtId]) { "has_format_item($fmtId)" }

    // ---------------- Factory ----------------

    /** Apply [style] to [str]; a null operation for now. */
    @Suppress("UNUSED_PARAMETER")
    fun applyStyle(str: String, style: Int): String = str

    /** Indentation string for [indentLevel]. */
    fun createIndent(indentLevel: Int): String {
        require(indentLevel >= 0) { "indent_level >= 0" }
        return formatItem(FMT_INDENT).repeat(indentLevel)
    }

    /** Clean copy of [str] for the output syntax, i.e. with characters quoted per [quoteCharacters]. */
    fun clean(str: String): String = if (str.isEmpty()) str else quoteClean(str)

    /** If [str] contains characters needing quoting, a copy with those characters quoted; else [str]. */
    fun quoteClean(str: String): String =
        if (str.none { it -> quoteCharacters.containsKey(it) })
            str
        else
            buildString { str.forEach { it -> append(quoteCharacters[it] ?: it.toString()) } }

    /** [text] made safe for inclusion in a comment, by truncating it at its first newline. */
    fun safeComment(text: String): String = text.substringBefore('\n')
}
