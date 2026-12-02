package org.splashform.adl14Coding

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.splashform.aom2.model.terminology.Adl2TermCodeTools

/**
 * Converts the codes of an archetype in ADL 2 syntax with ADL 1.4 legacy coding (e.g. a root node
 * `CLUSTER[at0000]`) to ADL 2 codes, while it is shredded (Task10):
 *
 *  - **node id codes**, i.e. the at-codes in brackets after a class name in the definition, and all
 *    codes in paths (which are always node ids, of this archetype or a parent), and in the
 *    `after`/`before` sibling order markers, are converted to id-codes by
 *    [Adl2TermCodeTools.adl14IdCodeToAdl2IdCode];
 *  - all other at-codes (value codes) and ac-codes (value set codes) are converted by
 *    [Adl2TermCodeTools.adl14ValueCodeToAdl2ValueCode];
 *  - the codes keying the term definitions and term bindings are converted according to their use:
 *    as node id codes if used as node ids in [definitionText], or in the specialisation parents
 *    ([lineageIdCodes]), directly or via the code they specialise (e.g. `at0004.1`, if a parent has
 *    the node `[at0004]`); else as value codes. A code used both ways is given an entry for each.
 *    Each term definition converted from an ADL 1.4 code is tagged with that code, as the item
 *    [ADL14_CODE_KEY] (e.g. `"id7": {"text": ..., "adl14_code": "at0006"}`), Task16.
 *
 * Code-like text in comments and strings isn't converted. Conversions that would map two codes to
 * the same new code are reported in [errors], and the duplicates are dropped.
 *
 * Every conversion made is recorded in [codeMap], from which the ADL 1.4 codes are restored in
 * generated outputs (Task10): they can't be computed from the ADL 2 codes, since e.g. both
 * `ac0002` and `ac2` convert to `ac2`.
 */
class Adl14CodeConverter(definitionText: String, lineageIdCodes: Set<String>) {

    companion object {
        /** True if [definitionText] is ADL 1.4-coded, i.e. its root node has an at-code. */
        fun isAdl14Coded(definitionText: String): Boolean =
            ROOT_CODE_TOKEN_REGEX.findAll(definitionText).firstOrNull { it -> it.groupValues[1].isNotEmpty() }
                ?.groupValues?.get(1)?.startsWith(Adl2TermCodeTools.VALUE_CODE_LEADER) == true

        /** The at-codes used as node ids (including in paths and order markers) in the cADL text [text]. */
        fun nodeIdCodes(text: String): Set<String> =
            codeTokens(text).filter { it -> it.kind == CodeTokenKind.NODE_ID || it.kind == CodeTokenKind.ORDER_MARKER }
                .map { it -> it.code }.toSet()

        /** The item of a converted term definition giving its ADL 1.4 code (Task16). */
        const val ADL14_CODE_KEY: String = "adl14_code"

        /** Convert the codes in the paths in [path], e.g. `/items[at0001]/value` -> `/items[id2]/value`. */
        fun convertPathCodes(path: String): String =
            PATH_CODE_REGEX.replace(path) { it -> "[" + Adl2TermCodeTools.adl14IdCodeToAdl2IdCode(it.groupValues[1]) + "]" }

        private const val CODE_PATTERN: String = """[0-9]+(?:\.[0-9]+)*"""

        /**
         * Matches, in order of the alternatives: a comment; the code of a coded term in a default
         * value (`"code_string": "at0054"`); a string; a node id after a class name (or a generic
         * type's `>`) or in a path; an `after`/`before` order marker; any other code.
         */
        private val TEXT_TOKEN_REGEX: Regex = Regex(
            """--[^\n]*""" +
            """|"code_string"\s*:\s*"((?:at|ac)$CODE_PATTERN)"""" +
            """|"(?:[^"\\]|\\.)*"""" +
            """|(?<=[A-Za-z0-9_>])\[(at$CODE_PATTERN)(?=[\],])""" +
            """|\b(?:after|before)\s*\[(at$CODE_PATTERN)\]""" +
            """|(?<![A-Za-z0-9_])((?:at|ac)$CODE_PATTERN)(?![A-Za-z0-9_])"""
        )

        /** Matches a comment, a string, or a node id code (at- or id-code) after a class name: the first is the root's. */
        private val ROOT_CODE_TOKEN_REGEX: Regex = Regex(
            """--[^\n]*""" +
            """|"(?:[^"\\]|\\.)*"""" +
            """|(?<=[A-Za-z0-9_>])\[((?:id|at)$CODE_PATTERN)(?=[\],])"""
        )

        private val PATH_CODE_REGEX: Regex = Regex("""\[(at$CODE_PATTERN)\]""")

        private const val TERM_DEFINITIONS_KEY: String = "term_definitions"
        private const val RM_VISIBILITY_KEY: String = "rm_visibility"
        private const val ALIAS_KEY: String = "alias"
        private val LOCAL_CODE_REGEX: Regex = Regex("""(local::)((?:at|ac)[0-9]+(?:\.[0-9]+)*)""")
        private const val TERM_BINDINGS_KEY: String = "term_bindings"
        private const val VALUE_SETS_KEY: String = "value_sets"
        private const val VALUE_SET_ID_KEY: String = "id"
        private const val VALUE_SET_MEMBERS_KEY: String = "members"
        private const val DOCUMENTATION_KEY: String = "documentation"
        private const val PATH_LEADER: String = "/"

        /** The code tokens in [text], in order, with comments and strings as [CodeTokenKind.OTHER]. */
        private fun codeTokens(text: String): Sequence<CodeToken> =
            TEXT_TOKEN_REGEX.findAll(text).map { m ->
                when {
                    m.groupValues[1].isNotEmpty() -> CodeToken(m, CodeTokenKind.DEFAULT_VALUE_CODE, m.groupValues[1])
                    m.groupValues[2].isNotEmpty() -> CodeToken(m, CodeTokenKind.NODE_ID, m.groupValues[2])
                    m.groupValues[3].isNotEmpty() -> CodeToken(m, CodeTokenKind.ORDER_MARKER, m.groupValues[3])
                    m.groupValues[4].isNotEmpty() -> CodeToken(m, CodeTokenKind.VALUE, m.groupValues[4])
                    else -> CodeToken(m, CodeTokenKind.OTHER, "")
                }
            }
    }

    // ---------------- Access ----------------

    val definitionText: String = definitionText

    /** Node id codes of the specialisation parents. */
    val lineageIdCodes: Set<String> = lineageIdCodes

    /** At-codes used as node ids in [definitionText]. */
    val nodeIdCodes: Set<String> = nodeIdCodes(definitionText)

    /** At-codes used as values in [definitionText], or in value sets (once the terminology is converted). */
    val valueCodes: MutableSet<String> = codeTokens(definitionText)
        .filter { it -> (it.kind == CodeTokenKind.VALUE || it.kind == CodeTokenKind.DEFAULT_VALUE_CODE) && it.code.startsWith(Adl2TermCodeTools.VALUE_CODE_LEADER) }
        .map { it -> it.code }.toMutableSet()

    /**
     * The codes converted so far, from the ADL 2 code to the ADL 1.4 code it was converted from,
     * including those left unchanged, e.g. `{"id11": "at0010", "at10": "at0010", "ac2": "ac2"}`.
     */
    val codeMap: Map<String, String>
        get() = restoredCodes

    /** Errors found in conversion since the last [takeErrors]. */
    private val errors: MutableList<String> = mutableListOf()

    /** Errors found in conversion since the last call, which are then cleared. */
    fun takeErrors(): List<String> = errors.toList().also { it -> errors.clear() }

    // ---------------- Conversion ----------------

    /** Converted [definitionText]. */
    fun convertDefinition(): String = convertText(definitionText)

    /** Converted rules (EL) text: codes in paths are node ids. */
    fun convertRules(rulesText: String): String = convertText(rulesText)

    /**
     * Converted terminology section, in JSON form: the keys of the term definitions and term
     * bindings, the paths keying term bindings, and the value sets' codes.
     */
    fun convertTerminology(terminology: JsonElement): JsonElement {
        val obj = terminology as? JsonObject ?: return terminology

        // value set members are value codes
        (obj[VALUE_SETS_KEY] as? JsonObject)?.values?.forEach { vs ->
            ((vs as? JsonObject)?.get(VALUE_SET_MEMBERS_KEY) as? JsonArray)?.forEach { it ->
                (it as? JsonPrimitive)?.contentOrNull?.let { code -> valueCodes.add(code) }
            }
        }

        return JsonObject(obj.mapValues { (key, value) ->
            when (key) {
                TERM_DEFINITIONS_KEY -> mapEachGroup(value) { group -> convertTermKeys(group, "term definitions", true) }
                TERM_BINDINGS_KEY -> mapEachGroup(value) { group -> convertTermKeys(group, "term bindings") }
                VALUE_SETS_KEY -> convertValueSets(value)
                else -> value
            }
        })
    }

    /**
     * Converted rm_overlay section, in JSON form: the paths keying the `rm_visibility` settings
     * (node ids), and their aliases (value codes, e.g. `[local::at0012]`).
     */
    fun convertRmOverlay(rmOverlay: JsonElement): JsonElement {
        val obj = rmOverlay as? JsonObject ?: return rmOverlay
        return JsonObject(obj.mapValues { (key, value) ->
            if (key == RM_VISIBILITY_KEY && value is JsonObject)
                JsonObject(value.entries.associate { (path, setting) ->
                    convertPaths(path) to ((setting as? JsonObject)?.let { it ->
                        JsonObject(it.mapValues { (k, v) -> if (k == ALIAS_KEY) convertAlias(v) else v })
                    } ?: setting)
                })
            else
                value
        })
    }

    /** An alias term code, e.g. `[local::at0012]`, with its code converted as a value code. */
    private fun convertAlias(alias: JsonElement): JsonElement {
        val text = (alias as? JsonPrimitive)?.contentOrNull ?: return alias
        return JsonPrimitive(LOCAL_CODE_REGEX.replace(text) { it -> it.groupValues[1] + convertValueCode(it.groupValues[2]) })
    }

    /** Converted annotations section, in JSON form: the paths keying the documentation. */
    fun convertAnnotations(annotations: JsonElement): JsonElement {
        val obj = annotations as? JsonObject ?: return annotations
        return JsonObject(obj.mapValues { (key, value) ->
            if (key == DOCUMENTATION_KEY)
                mapEachGroup(value) { group -> JsonObject(group.mapKeys { (path, _) -> convertPaths(path) }) }
            else
                value
        })
    }

    // ---------------- Implementation ----------------

    private enum class CodeTokenKind { NODE_ID, ORDER_MARKER, VALUE, DEFAULT_VALUE_CODE, OTHER }

    private class CodeToken(match: MatchResult, kind: CodeTokenKind, code: String) {
        val match: MatchResult = match
        val kind: CodeTokenKind = kind
        val code: String = code
    }

    /** [text] with its codes converted according to their syntactic position. */
    private fun convertText(text: String): String = buildString {
        var last = 0
        codeTokens(text).forEach { token ->
            val m = token.match
            append(text, last, m.range.first)
            append(when (token.kind) {
                CodeTokenKind.NODE_ID ->
                    "[" + convertIdCode(token.code)
                CodeTokenKind.ORDER_MARKER ->
                    m.value.replace(token.code, convertIdCode(token.code))
                CodeTokenKind.VALUE ->
                    convertValueCode(token.code)
                // the code in its string, in the JSON of a default value
                CodeTokenKind.DEFAULT_VALUE_CODE ->
                    m.value.substring(0, m.value.length - token.code.length - 1) + convertValueCode(token.code) + "\""
                CodeTokenKind.OTHER -> m.value
            })
            last = m.range.last + 1
        }
        append(text, last, text.length)
    }

    /** Apply [convert] to each object in the object [groups], e.g. each language of the term definitions. */
    private fun mapEachGroup(groups: JsonElement, convert: (JsonObject) -> JsonObject): JsonElement =
        (groups as? JsonObject)?.let { obj ->
            JsonObject(obj.mapValues { (_, group) -> (group as? JsonObject)?.let { it -> convert(it) } ?: group })
        } ?: groups

    /**
     * [group] (term definitions of a language, or term bindings of a terminology) with its keys
     * converted: paths by [convertPathCodes]; codes according to their use, an entry for each.
     */
    private fun convertTermKeys(group: JsonObject, groupName: String, tagCodes: Boolean = false): JsonObject {
        val result = linkedMapOf<String, JsonElement>()
        group.forEach { (key, value) ->
            val isAdl14Code = Adl2TermCodeTools.isAdl14IdCode(key) || Adl2TermCodeTools.isAdl14ValueCode(key)
            val newValue = if (tagCodes && isAdl14Code && value is JsonObject)
                JsonObject(value.filterKeys { it -> it != ADL14_CODE_KEY } + (ADL14_CODE_KEY to JsonPrimitive(key)))
            else
                value
            newKeys(key).forEach { newKey ->
                if (result.containsKey(newKey))
                    errors.add("$groupName: code $key converts to $newKey, which already exists")
                else
                    result[newKey] = newValue
            }
        }
        return JsonObject(result)
    }

    /** The converted key(s) for the term definitions or term bindings key [key]. */
    private fun newKeys(key: String): List<String> = when {
        key.startsWith(PATH_LEADER) -> listOf(convertPaths(key))

        Adl2TermCodeTools.isAdl14IdCode(key) -> buildList {
            val isIdCode = isUsedAsIdCode(key)
            if (isIdCode)
                add(convertIdCode(key))
            if (!isIdCode || key in valueCodes)
                add(convertValueCode(key))
        }

        Adl2TermCodeTools.isAdl14ValueCode(key) -> listOf(convertValueCode(key))

        else -> listOf(key)
    }

    /**
     * Is the at-code [code] used as a node id, in the definition or the specialisation parents,
     * directly or via a code it specialises (e.g. `at0004.1` via `at0004`)?
     */
    private fun isUsedAsIdCode(code: String): Boolean =
        generateSequence(code) { it -> it.substringBeforeLast(Adl2TermCodeTools.SPECIALISATION_SEPARATOR, "").ifEmpty { null } }
            .any { it -> it in nodeIdCodes || it in lineageIdCodes }

    /** Value sets with their keys, ids and members converted. */
    private fun convertValueSets(valueSets: JsonElement): JsonElement {
        val obj = valueSets as? JsonObject ?: return valueSets
        return JsonObject(obj.entries.associate { (key, vs) ->
            convertValueCode(key) to ((vs as? JsonObject)?.let { it -> convertValueSet(it) } ?: vs)
        })
    }

    private fun convertValueSet(valueSet: JsonObject): JsonObject = JsonObject(valueSet.mapValues { (key, value) ->
        when (key) {
            VALUE_SET_ID_KEY -> (value as? JsonPrimitive)?.contentOrNull?.let { it -> JsonPrimitive(convertValueCode(it)) }
                ?: value

            VALUE_SET_MEMBERS_KEY -> (value as? JsonArray)?.let { arr ->
                JsonArray(arr.map { it ->
                    (it as? JsonPrimitive)?.contentOrNull?.let { code ->
                        JsonPrimitive(
                            convertValueCode(code)
                        )
                    } ?: it
                })
            } ?: value

            else -> value
        }
    })

    /** [code] converted as a value or value set code, if it is one; recorded in [codeMap]. */
    private fun convertValueCode(code: String): String =
        if (Adl2TermCodeTools.isAdl14ValueCode(code)) recorded(code, Adl2TermCodeTools.adl14ValueCodeToAdl2ValueCode(code)) else code

    /** The at-code [code] converted as a node id; recorded in [codeMap]. */
    private fun convertIdCode(code: String): String = recorded(code, Adl2TermCodeTools.adl14IdCodeToAdl2IdCode(code))

    /** As for [convertPathCodes], with the conversions recorded in [codeMap]. */
    private fun convertPaths(path: String): String =
        PATH_CODE_REGEX.replace(path) { it -> "[" + convertIdCode(it.groupValues[1]) + "]" }

    private val restoredCodes: MutableMap<String, String> = linkedMapOf()

    /** New codes for which a collision has been reported. */
    private val reportedCollisions: MutableSet<String> = mutableSetOf()

    /**
     * Record the conversion of [code] to [newCode] in [codeMap], and return [newCode]; a new code
     * converted from two codes is an error, since the original code can't then be restored.
     */
    private fun recorded(code: String, newCode: String): String {
        val previous = restoredCodes.putIfAbsent(newCode, code)
        if (previous != null && previous != code && reportedCollisions.add(newCode))
            errors.add("codes $previous and $code both convert to $newCode")
        return newCode
    }
}