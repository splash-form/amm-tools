package org.splashform.aom2.model.archetype

import org.splashform.aom2.common.AmmDefinitions
import java.text.Normalizer

/**
 * Conversion of the descriptions of paths (e.g. "data/Any event/Age ≥ 60 years") into interface
 * tags, i.e. identifiers usable in XSDs, generated APIs and programming languages, made only of
 * ASCII letters, digits, '_' and a chosen delimiter (e.g. "data_Any_event_Age_ge_60_years").
 */
object InterfaceTags {

    private const val PREFIX_FOR_DIGIT: String = "_"

    private const val LETTER_NAME_MARKER: String = " LETTER "
    private const val LETTER_NAME_QUALIFIER: String = " WITH "
    private const val CAPITAL_LETTER_NAME_MARKER: String = "CAPITAL"

    /**
     * [description] converted to a tag, with each character:
     *  - in [AmmDefinitions.ADL_TAG_CHARACTER_REPLACEMENTS]: replaced by its word, between delimiters;
     *  - in [AmmDefinitions.ADL_TAG_DELIMITER_CHARACTERS], or whitespace: replaced by [delimiter];
     *  - an ASCII letter or digit, or '_': kept;
     *  - in [AmmDefinitions.ADL_TAG_LETTER_REPLACEMENTS]: replaced by its ASCII letters;
     *  - with a compatibility decomposition containing ASCII letters or digits: replaced by them,
     *    e.g. 'ä' by 'a', '₂' by '2';
     *  - another letter: replaced by the base letter of its Unicode name, e.g. 'β' by "beta",
     *    'Ø' by 'O';
     *  - otherwise removed, e.g. '"', '’', '?', '*'.
     *
     * Then, if [delimiter] is not empty, repeated delimiters are reduced to one, and those at the
     * start and end removed; a tag starting with a digit is prefixed with '_'.
     */
    fun fromDescription(description: String, delimiter: String): String {
        val raw = buildString {
            description.forEach { it ->
                val replacement = AmmDefinitions.ADL_TAG_CHARACTER_REPLACEMENTS[it]
                when {
                    replacement != null -> append(delimiter).append(replacement).append(delimiter)
                    it in AmmDefinitions.ADL_TAG_DELIMITER_CHARACTERS || it.isWhitespace() -> append(delimiter)
                    isTagCharacter(it) -> append(it)
                    else -> append(transliteration(it))
                }
            }
        }
        val tag = if (delimiter.isEmpty()) raw else normalisedDelimiters(raw, delimiter)
        return if (tag.firstOrNull()?.isDigit() == true) PREFIX_FOR_DIGIT + tag else tag
    }

    /** True if [c] may appear in a tag as is: an ASCII letter or digit, or '_'. */
    fun isTagCharacter(c: Char): Boolean = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '_'

    // -------- Implementation --------

    /** ASCII letters or digits standing for [c], a character other than a tag character; empty if none. */
    private fun transliteration(c: Char): String {
        val decomposed = Normalizer.normalize(c.toString(), Normalizer.Form.NFKD).filter { it -> isTagCharacter(it) }
        return when {
            c in AmmDefinitions.ADL_TAG_LETTER_REPLACEMENTS -> AmmDefinitions.ADL_TAG_LETTER_REPLACEMENTS.getValue(c)
            decomposed.isNotEmpty() -> decomposed
            c.isLetter() -> letterName(c)
            else -> ""
        }
    }

    /**
     * The base letter of the Unicode name of the letter [c], e.g. "beta" for 'β' (GREEK SMALL
     * LETTER BETA), 'O' for 'Ø' (LATIN CAPITAL LETTER O WITH STROKE), capitalised if [c] is a
     * capital; empty if the name is not of that form, or is not ASCII.
     */
    private fun letterName(c: Char): String {
        val name = Character.getName(c.code) ?: return ""
        val start = name.indexOf(LETTER_NAME_MARKER)
        val base = if (start < 0) "" else name.substring(start + LETTER_NAME_MARKER.length).substringBefore(LETTER_NAME_QUALIFIER).substringAfterLast(' ')
        return when {
            base.isEmpty() || !base.all { it -> it in 'A'..'Z' } -> ""
            CAPITAL_LETTER_NAME_MARKER in name -> base.lowercase().replaceFirstChar { it -> it.uppercaseChar() }
            else -> base.lowercase()
        }
    }

    /** [tag] with repeated [delimiter]s reduced to one, and those at the start and end removed. */
    private fun normalisedDelimiters(tag: String, delimiter: String): String {
        val reduced = tag.replace(Regex("(?:${Regex.escape(delimiter)})+"), Regex.escapeReplacement(delimiter))
        return reduced.removePrefix(delimiter).removeSuffix(delimiter)
    }
}
