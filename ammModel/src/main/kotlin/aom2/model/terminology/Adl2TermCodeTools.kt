package org.splashform.aom2.model.terminology

import org.splashform.aom2.model.constraint.SpecialisationStatus

/**
 * Tools for manipulating ADL 2 archetype codes. There are 3 types of codes:
 *  - id codes, used to identify nodes - idN, idN.M etc, e.g. id1, id20, id2.0.7
 *  - at codes, used to identify value terms - atN, atN.N etc
 *  - ac codes, used to identify ref sets - acN, acN.N etc
 *
 * The 'dot' form (id1.0.4 etc) signifies specialisation levels. Intervening '0's are allowed,
 * indicating that the code is a child of a parent more than one level up, e.g. 'at21.0.3' is the
 * 3rd specialisation of the top-level code 'at21', in the 2nd specialisation level.
 *
 * New codes can also be introduced in specialised archetypes, which are not themselves
 * specialisations of any existing code. These have the form 'at0.0.N', e.g. 'at0.0.2'.
 *
 * ADL 1.4-specific conversion utilities from the Eiffel original are not converted here. The ADL
 * 1.4 legacy code conversion functions are for archetypes in ADL 2 syntax with ADL 1.4 codes, which
 * are converted when shredded.
 */
object Adl2TermCodeTools {

    const val SPECIALISATION_SEPARATOR: Char = '.'
    const val ID_CODE_LEADER: String = "id"
    const val VALUE_CODE_LEADER: String = "at"
    const val VALUE_SET_CODE_LEADER: String = "ac"
    private const val ZERO_FILLER: String = ".0"
    const val ANNOTATED_CODE_TEXT_DELIMITER: Char = '|'

    /** Special code that identifies all terminal primitive objects. */
    const val PRIMITIVE_NODE_ID: String = "${ID_CODE_LEADER}9999"
    private const val URI_CODE_EXTRACTOR_SEARCH_PATTERN: String = "/id/"

    private const val CODE_REGEX_PATTERN = """(0|[1-9][0-9]*)(\.(0|[1-9][0-9]*))*"""
    private const val QUALIFIED_CODE_STRING_REGEX_PATTERN = """[a-zA-Z0-9._\-()]+::[a-zA-Z0-9._\-|*^+?$]+"""

    private val rootIdCodeRegex = Regex("^${ID_CODE_LEADER}1(\\.1)*$")
    private val idCodeRegex = Regex("^$ID_CODE_LEADER$CODE_REGEX_PATTERN$")
    private val valueCodeRegex = Regex("^$VALUE_CODE_LEADER$CODE_REGEX_PATTERN$")
    private val valueSetCodeRegex = Regex("^$VALUE_SET_CODE_LEADER$CODE_REGEX_PATTERN$")
    private val anyCodeRegex = Regex("^($ID_CODE_LEADER|$VALUE_CODE_LEADER|$VALUE_SET_CODE_LEADER)$CODE_REGEX_PATTERN$")
    private val qualifiedCodeStringRegex = Regex("^$QUALIFIED_CODE_STRING_REGEX_PATTERN$")

    // -------------------------------- Comparison --------------------------------

    /** Is [code] any kind of ADL archetype local code? */
    fun isAdlCode(code: String): Boolean = isIdCode(code) || isValueCode(code) || isValueSetCode(code)

    fun isIdCode(code: String): Boolean = code.startsWith(ID_CODE_LEADER)

    fun isValueCode(code: String): Boolean = code.startsWith(VALUE_CODE_LEADER)

    fun isValueSetCode(code: String): Boolean = code.startsWith(VALUE_SET_CODE_LEADER)

    /** True if [code] is a valid root concept code of an archetype, e.g. id1, id1.1, id1.1.1. */
    fun isValidRootIdCode(code: String): Boolean = rootIdCodeRegex.matches(code)

    fun isValidIdCode(code: String): Boolean = idCodeRegex.matches(code)

    fun isValidValueCode(code: String): Boolean = valueCodeRegex.matches(code)

    fun isValidValueSetCode(code: String): Boolean = valueSetCodeRegex.matches(code)

    /** Is [code] a valid "at", "ac" or "id" code? */
    fun isValidCode(code: String): Boolean = anyCodeRegex.matches(code)

    /** True if [code] has been specialised, i.e. has a non-zero code index anywhere above the last index. */
    fun isRedefinedCode(code: String): Boolean {
        require(isValidCode(code)) { "Code_valid" }
        if (!code.contains(SPECIALISATION_SEPARATOR)) return false
        val lastDot = code.lastIndexOf(SPECIALISATION_SEPARATOR)
        val idxStr = code.substring(leaderLength(code), lastDot).replace(SPECIALISATION_SEPARATOR.toString(), "")
        return idxStr.toIntOrNull()?.let { it > 0 } ?: false
    }

    /** True if [code] is a redefined child of [otherCode]. */
    fun isRedefinedChildCode(code: String, otherCode: String): Boolean =
        isRedefinedCode(code) && code.startsWith(otherCode)

    /** True if [code] is of the form terminology_id::code. */
    fun isQualifiedCodestring(code: String): Boolean = qualifiedCodeStringRegex.matches(code)

    /** True if [childCode] conforms to [parentCode] in the sense of specialisation (same or more specialised). */
    fun codesConformant(childCode: String, parentCode: String): Boolean =
        isValidCode(childCode) && childCode.startsWith(parentCode) &&
            (childCode.length == parentCode.length || childCode[parentCode.length] == SPECIALISATION_SEPARATOR)

    /** True if [string] starts with "http://" and contains "/id/". */
    fun isTerminologyUri(string: String): Boolean =
        string.startsWith("http://") && string.contains(URI_CODE_EXTRACTOR_SEARCH_PATTERN)

    // -------------------------------- Access --------------------------------

    /** Infer the number of levels of specialisation from [code]. */
    fun specialisationDepthFromCode(code: String): Int {
        require(isValidCode(code)) { "code_valid" }
        return code.count { it == SPECIALISATION_SEPARATOR }
    }

    /**
     * Semantic parent code of this specialised code:
     *  id4.1   => id4
     *  id4.0.1 => id4
     *  id4.1.1 => id4.1
     */
    fun specialisedCodeParent(code: String): String {
        require(isRedefinedCode(code)) { "Code_valid" }
        var result = code.substring(0, code.lastIndexOf(SPECIALISATION_SEPARATOR))
        var sepLoc = result.lastIndexOf(SPECIALISATION_SEPARATOR)
        while (sepLoc >= 0 && result.substring(sepLoc + 1) == "0") {
            result = result.substring(0, result.length - 2)
            sepLoc = result.lastIndexOf(SPECIALISATION_SEPARATOR)
        }
        return result
    }

    /** All semantic parent codes of this specialised code, using [specialisedCodeParent]. */
    fun specialisedCodeParents(code: String): List<String> {
        require(isRedefinedCode(code)) { "Code_valid" }
        val result = mutableListOf<String>()
        var curCode = code
        while (isRedefinedCode(curCode)) {
            val parentCode = specialisedCodeParent(curCode)
            result.add(parentCode)
            curCode = parentCode
        }
        return result
    }

    /**
     * Immediate parent segment of this specialised code:
     *  id4.1   => id4
     *  id4.0.1 => id4.0
     */
    fun specialisedCodeBase(code: String): String {
        require(specialisationDepthFromCode(code) > 0) { "Code_valid" }
        return code.substring(0, code.lastIndexOf(SPECIALISATION_SEPARATOR))
    }

    /** Code tail from a specialised code, e.g. "at32.0.1" -> "1"; "at4.3" -> "3". */
    fun specialisedCodeTail(code: String): String {
        require(isValidCode(code)) { "code_valid" }
        require(isRedefinedCode(code)) { "not_root_code" }
        return code.substring(code.lastIndexOf(SPECIALISATION_SEPARATOR) + 1)
    }

    /** Get the valid form of [code] at [level]. */
    fun codeAtLevel(code: String, level: Int): String {
        require(level >= 0) { "Level_valid" }
        require(codeExistsAtLevel(code, level)) { "Code_valid" }

        if (specialisationDepthFromCode(code) < level) return code

        var i = specialisationDepthFromCode(code)
        var idx = code.length
        while (i != level) {
            idx = code.lastIndexOf(SPECIALISATION_SEPARATOR, idx - 1)
            i--
        }

        // if there are trailing '.0's, get rid of them
        while (idx >= 2 && code.substring(idx - 2, idx) == ZERO_FILLER) {
            idx -= 2
        }
        return code.substring(0, idx)
    }

    /**
     * Determine the specialisation level at which [code] was originally defined, e.g.
     *  id22     => 0, id22.1 => 0, id22.0.1 => 0, id0.4 => 1, id0.4.1 => 1, id0.0.0.1 => 3
     */
    fun codeAncestorLevel(code: String): Int {
        require(isValidCode(code)) { "Code_valid" }
        var result = 0
        var i = leaderLength(code)
        while (i + 2 <= code.length && code.substring(i, i + 2) == "0.") {
            i += 2
            result++
        }
        return result
    }

    /** The specialisation status (added, inherited, redefined) of [code], at [depth]. */
    fun specialisationStatusFromCode(code: String, depth: Int): SpecialisationStatus {
        require(isValidCode(code)) { "Code_valid" }
        require(depth >= 0) { "Depth_valid" }
        if (depth > specialisationDepthFromCode(code)) return SpecialisationStatus.INHERITED

        val codeDefinedInThisLevel = codeIndexAtLevel(code, depth) > 0
        return when {
            codeDefinedInThisLevel && depth > 0 && codeExistsAtLevel(code, depth - 1) -> SpecialisationStatus.REDEFINED
            codeDefinedInThisLevel -> SpecialisationStatus.ADDED
            depth > 0 && codeExistsAtLevel(code, depth - 1) -> SpecialisationStatus.INHERITED
            else -> SpecialisationStatus.UNDEFINED
        }
    }

    /** The numeric part of [code] at [depth], e.g. "at1.4" at depth 1 -> 4. */
    fun codeIndexAtLevel(code: String, depth: Int): Int {
        require(isValidCode(code)) { "Valid_code_string" }
        require(depth in 0..specialisationDepthFromCode(code)) { "Depth_valid" }

        val codeNumPart = code.substring(leaderLength(code))

        var lpos = 0
        var depthCount = 0
        while (lpos < codeNumPart.length && depthCount != depth) {
            if (codeNumPart[lpos] == SPECIALISATION_SEPARATOR) depthCount++
            lpos++
        }
        var rpos = codeNumPart.indexOf(SPECIALISATION_SEPARATOR, lpos)
        rpos = if (rpos < 0) codeNumPart.length else rpos
        return codeNumPart.substring(lpos, rpos).toInt()
    }

    /** Is [code] valid at [level] or less, i.e. does it correspond to a real node from [level] or higher? */
    fun codeExistsAtLevel(code: String, level: Int): Boolean {
        require(isValidCode(code)) { "Code_valid" }
        require(level >= 0) { "Level_valid" }
        if (level >= specialisationDepthFromCode(code)) return true

        var i = specialisationDepthFromCode(code)
        var idx = code.length
        while (i != level) {
            idx = code.lastIndexOf(SPECIALISATION_SEPARATOR, idx - 1)
            i--
        }
        val s = code.substring(leaderLength(code), idx).replace(SPECIALISATION_SEPARATOR.toString(), "")
        return (s.toIntOrNull() ?: 0) > 0
    }

    // -------------------------------- Factory --------------------------------

    /** Make a new id code for use as the root concept code of an archetype, e.g. level 0 -> id1, level 1 -> id1.1. */
    fun newRootIdCodeAtLevel(atLevel: Int): String {
        require(atLevel >= 0) { "level_valid" }
        return buildString {
            append(ID_CODE_LEADER).append('1')
            repeat(atLevel) { append(SPECIALISATION_SEPARATOR).append('1') }
        }
    }

    /** Generate a new code of the form 'idN', unique with respect to [highestCode] already in use. */
    fun newAddedIdCodeAtLevel(atLevel: Int, highestCode: Int): String =
        newAddedCodeAtLevel(ID_CODE_LEADER, atLevel, highestCode)

    fun newAddedValueCodeAtLevel(atLevel: Int, highestCode: Int): String =
        newAddedCodeAtLevel(VALUE_CODE_LEADER, atLevel, highestCode)

    fun newAddedValueSetCodeAtLevel(atLevel: Int, highestCode: Int): String =
        newAddedCodeAtLevel(VALUE_SET_CODE_LEADER, atLevel, highestCode)

    /** Create a new at|ac|id-code at specialisation depth [atLevel], based on [parentCode]. */
    fun newRefinedCodeAtLevel(parentCode: String, atLevel: Int, highestCode: Int): String {
        require(atLevel > 0) { "level_valid" }
        return buildString {
            append(parentCode)
            var i = specialisationDepthFromCode(parentCode) + 1
            while (i < atLevel) {
                append(ZERO_FILLER)
                i++
            }
            append(SPECIALISATION_SEPARATOR).append(highestCode + 1)
        }
    }

    /** Extract a terminology code from a URI of the IHTSDO form "http://domain/id/$code_string[/...]". */
    fun terminologyCodeFromUri(uri: String): String {
        val idPatIdx = uri.indexOf(URI_CODE_EXTRACTOR_SEARCH_PATTERN)
        if (idPatIdx < 0) return ""
        val startIdx = idPatIdx + URI_CODE_EXTRACTOR_SEARCH_PATTERN.length
        val slashIdx = uri.indexOf('/', startIdx)
        return if (slashIdx >= 0) uri.substring(startIdx, slashIdx) else uri.substring(startIdx)
    }

    // -------------------------------- Conversion --------------------------------

    /** Create an annotated term of the form 'code separator|term text|', as commonly used in SNOMED CT. */
    fun annotatedCode(code: String, text: String, separator: String): String =
        "$code$separator$ANNOTATED_CODE_TEXT_DELIMITER$text$ANNOTATED_CODE_TEXT_DELIMITER"


    // ------------------------ ADL 1.4 legacy code conversion ------------------------

    /**
     * Is [code] an ADL 1.4-style code used as a node identifier, i.e. an at-code, possibly with a
     * zero-padded top-level part, e.g. `at0000`, `at0004.1`, `at0.1`, `at9000`?
     */
    fun isAdl14IdCode(code: String): Boolean = adl14IdCodeRegex.matches(code)

    /** Is [code] an ADL 1.4-style value or value set code, e.g. `at0004`, `at0.1`, `ac0002`, `ac9000`? */
    fun isAdl14ValueCode(code: String): Boolean = adl14ValueCodeRegex.matches(code)

    /**
     * Convert the ADL 1.4 node id code [code] to an ADL 2 id code: a zero-padded top-level part
     * becomes its number + 1; otherwise only the leader changes. Specialisation parts are unchanged.
     *   at0000     -> id1
     *   at0000.1   -> id1.1
     *   at0039.0.4 -> id40.0.4
     *   at0.2.1    -> id0.2.1
     *   at9000     -> id9000
     */
    fun adl14IdCodeToAdl2IdCode(code: String): String {
        require(isAdl14IdCode(code)) { "Valid ADL 1.4 id code: $code" }
        val topLevel = adl14TopLevel(code)
        val newTopLevel = if (isZeroPadded(topLevel)) (topLevel.toInt() + 1).toString() else topLevel
        return ID_CODE_LEADER + newTopLevel + code.substring(VALUE_CODE_LEADER.length + topLevel.length)
    }

    /**
     * Convert the ADL 1.4 value or value set code [code] to an ADL 2 code: zero-padding is removed
     * from the top-level part; otherwise no change.
     *   at0004     -> at4
     *   at0034.4   -> at34.4
     *   ac0005.0.2 -> ac5.0.2
     *   at103      -> at103
     *   ac9002     -> ac9002
     */
    fun adl14ValueCodeToAdl2ValueCode(code: String): String {
        require(isAdl14ValueCode(code)) { "Valid ADL 1.4 value code: $code" }
        val leader = code.substring(0, VALUE_CODE_LEADER.length)
        val topLevel = adl14TopLevel(code)
        val newTopLevel = if (isZeroPadded(topLevel)) topLevel.toInt().toString() else topLevel
        return leader + newTopLevel + code.substring(leader.length + topLevel.length)
    }

    /**
     * The ADL 1.4 form of the ADL 2 code [code], computed: the inverse of
     * [adl14IdCodeToAdl2IdCode] and [adl14ValueCodeToAdl2ValueCode] (for a code with no ADL 1.4
     * code recorded).
     *   id5     -> at0004
     *   id5.1   -> at0004.1
     *   at39    -> at0039
     *   ac5     -> ac0005
     *   id0.36  -> at0.36
     *   at9000  -> at9000
     *   id1234  -> at1234
     * Anything else is returned as it is.
     */
    fun adl2CodeToAdl14Code(code: String): String {
        if (!isValidCode(code)) return code
        val leader = code.substring(0, leaderLength(code))
        val rest = code.substring(leader.length)
        val topLevel = rest.substringBefore(SPECIALISATION_SEPARATOR)
        val tail = rest.substring(topLevel.length)
        val n = topLevel.toIntOrNull() ?: return code
        return when {
            // a code new at a specialisation level (at0.36), not padded; a bare at0 is at0000
            n == 0 && tail.isNotEmpty() -> (if (leader == ID_CODE_LEADER) VALUE_CODE_LEADER else leader) + topLevel + tail
            // zero-padded ADL 1.4 codes (at0000..at0999) were shifted by one as node ids, and unpadded
            leader == ID_CODE_LEADER && n <= ADL14_PADDED_LIMIT + 1 -> VALUE_CODE_LEADER + "%04d".format(n - 1) + tail
            leader == ID_CODE_LEADER -> VALUE_CODE_LEADER + topLevel + tail
            n <= ADL14_PADDED_LIMIT -> leader + "%04d".format(n) + tail
            else -> leader + topLevel + tail
        }
    }

    /** The largest top-level number of a zero-padded ADL 1.4 code (`at0999`); `at1000` and above are not padded, so unchanged. */
    private const val ADL14_PADDED_LIMIT = 999

    /** Number of digits of the zero-padded top-level part of an ADL 1.4 code, e.g. `at0004`. */
    private const val ADL14_PADDED_CODE_DIGITS = 4

    private const val ADL14_CODE_DIGITS_PATTERN = """[0-9]+(\.[0-9]+)*"""
    private val adl14IdCodeRegex = Regex("^$VALUE_CODE_LEADER$ADL14_CODE_DIGITS_PATTERN$")
    private val adl14ValueCodeRegex = Regex("^($VALUE_CODE_LEADER|$VALUE_SET_CODE_LEADER)$ADL14_CODE_DIGITS_PATTERN$")

    /** The top-level part of the ADL 1.4 code [code], without its leader, e.g. `at0004.1` -> `0004`. */
    private fun adl14TopLevel(code: String): String =
        code.substring(VALUE_CODE_LEADER.length).substringBefore(SPECIALISATION_SEPARATOR)

    /** Is the top-level part of a code zero-padded, e.g. `0004` (but not `0`, `9000` or `103`)? */
    private fun isZeroPadded(topLevel: String): Boolean =
        topLevel.length == ADL14_PADDED_CODE_DIGITS && topLevel[0] == '0'

    // -------------------------------- Implementation --------------------------------

    private fun leaderLength(code: String): Int = when {
        isIdCode(code) -> ID_CODE_LEADER.length
        isValueCode(code) -> VALUE_CODE_LEADER.length
        isValueSetCode(code) -> VALUE_SET_CODE_LEADER.length
        else -> 0
    }

    private fun newAddedCodeAtLevel(codeLeader: String, atLevel: Int, highestCode: Int): String = buildString {
        append(codeLeader)
        repeat(atLevel) { append("0").append(SPECIALISATION_SEPARATOR) }
        append(highestCode + 1)
    }
}
