package org.splashform.adl14Coding

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.splashform.adl2Shredder.ShreddedArchetypeWriter
import org.splashform.aom2.common.AmmDefinitions
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.archetypeLibrary.ArchetypeLibrary
import java.io.File

/**
 * Restores, in generated outputs, the ADL 1.4 codes of archetypes that were ADL 1.4-coded in their
 * source and converted to ADL 2 coding when shredded (Task10).
 *
 * The ADL 1.4 codes can't be computed from the ADL 2 codes, so they are looked up in the code map
 * the shredder wrote with each converted archetype ([ShreddedArchetypeWriter.ADL14_CODES_FILE_PATH]),
 * then in those of its specialisation parents, since a flat archetype includes their codes. The
 * archetype being restored, and the overlays of a template, are those given; the others (parents,
 * and the archetypes included in an OPT) are found in [library]. Each code map is read once per
 * restorer.
 *
 * The restoration is done on the serialised output, the ADL 2 text ([restoreAdl]) or the JSON
 * form of `ArchetypeDtoSerialiser` ([restoreJson]), since the archetype model only allows
 * ADL 2 codes. The codes restored are:
 *
 *  - in the definition: all codes (node ids, codes in paths, sibling order markers, terminology
 *    constraint codes, assumed values and value set terms, constraint references), but not
 *    code-like text in strings and comments;
 *  - in the terminology: the concept code, the keys of the term definitions and term bindings
 *    (codes, and the codes in paths), and the value sets' keys, ids and members; an id code and a
 *    value code restored to the same ADL 1.4 code (Task10: a code used both ways) become one entry;
 *  - the codes in the paths keying the annotations;
 *  - the `adl14_code` items of the term definitions (Task16), which give the ADL 1.4 codes, are
 *    dropped, being redundant once the codes are restored;
 *  - in an operational template, the codes of each included archetype, below its root node
 *    (`C_ARCHETYPE_ROOT`) and in its component terminology, from that archetype's code map.
 *
 * An ADL 2 code with no ADL 1.4 code (e.g. one added by an ADL 2-coded specialised archetype) is
 * left as it is, and recorded in [unrestoredCodes]. In the ADL text, an archetype with unrestored
 * codes and no code map at all (an ADL 2-coded archetype in a library declared ADL 1.4-coded) is
 * reported with a single warning, rather than with all its codes.
 *
 * Without a [library] (e.g. in the ADL 1.4 converter, Task16), the code maps are given to
 * [restoreAdl] directly, and nothing is logged: the unrestored codes are only in [unrestoredCodes].
 */
class Adl14CodeRestorer(library: ArchetypeLibrary?, computeUnrecorded: Boolean = false) {

    val library: ArchetypeLibrary? = library

    /**
     * True to give a code with no ADL 1.4 code recorded (e.g. of an ADL 2-coded archetype, or new)
     * its computed ADL 1.4 form ([Adl2TermCodeTools.adl2CodeToAdl14Code], e.g. `at39`: `at0039`),
     * rather than leave it as it is: for showing an artefact in ADL 1.4 coding.
     */
    val computeUnrecorded: Boolean = computeUnrecorded

    /** ADL 2 codes that couldn't be restored, keyed by the id of the archetype they were in. */
    val unrestoredCodes: Map<String, Set<String>>
        get() = unrestored

    // ---------------- Restoration ----------------

    /**
     * [text], the archetype [ara] serialised by `ArchetypeAdl2Serialiser` (for a template, followed
     * by its overlays), with the ADL 1.4 codes restored.
     */
    fun restoreAdl(text: String, ara: ArchLibArchetype): String {
        register(ara)
        val state = AdlState()
        return text.split(LINE_SEPARATOR).mapNotNull { it -> restoreAdlLine(it, state) }.joinToString(LINE_SEPARATOR)
            .also { _ -> state.reportUnrestored() }
    }

    /**
     * [content], the archetype [ara] serialised in JSON by `ArchetypeDtoSerialiser`, with the ADL 1.4
     * codes of its archetype and any overlays restored; [content] itself if none of them were
     * ADL 1.4-coded.
     */
    fun restoreJson(content: ByteArray, ara: ArchLibArchetype): ByteArray {
        register(ara)
        val archive = Json.parseToJsonElement(content.toString(Charsets.UTF_8)).jsonObject
        val archetypes = listOfNotNull(archive[ARCHETYPE_KEY]) + ((archive[OVERLAYS_KEY] as? JsonArray) ?: emptyList())
        val isAdl14Coded = archetypes.any { it ->
            val obj = it.jsonObject
            !codeLookup(archetypeIdOf(obj)).isEmpty ||
                (obj[COMPONENT_TERMINOLOGIES_KEY] as? JsonObject)?.keys?.any { id -> !codeLookup(id).isEmpty } == true
        }
        return if (!isAdl14Coded && !computeUnrecorded) content
        else {
            val restored = mapEntries(archive) { key, value ->
                when (key) {
                    ARCHETYPE_KEY -> restoreArchetype(value.jsonObject)
                    OVERLAYS_KEY -> mapArray(value) { it -> restoreArchetype(it.jsonObject) }
                    else -> value
                }
            }
            OUTPUT_JSON.encodeToString(JsonElement.serializer(), restored).toByteArray(Charsets.UTF_8)
        }
    }

    /**
     * [path], a path in the archetype [ara] (e.g. `/data[id2]/events[id7]`), with the ADL 1.4
     * codes restored (e.g. `/data[at0001]/events[at0006]`), from the code maps of [ara] and its
     * parents; [path] itself if [ara] was not ADL 1.4-coded.
     */
    fun restorePath(path: String, ara: ArchLibArchetype): String {
        register(ara)
        val lookup = codeLookup(ara.id.physicalId)
        return if (lookup.isEmpty && !computeUnrecorded) path else restoreText(path, lookup)
    }

    /** The ADL 1.4 code of the ADL 2 code [code] of the archetype [ara] (see [restoreCode]). */
    fun adl14Code(code: String, ara: ArchLibArchetype): String {
        register(ara)
        return restoreCode(code, codeLookup(ara.id.physicalId))
    }

    /** The ADL 1.4 code of the ADL 2 code [code] of the archetype with id (or ref) [archetypeRef], found in the [library]. */
    fun adl14Code(code: String, archetypeRef: String): String = restoreCode(code, codeLookup(archetypeRef))

    /**
     * [text] (e.g. cADL, a path, or a constraint such as `[ac9002]`), of the archetype [ara], with
     * the codes in it, outside strings and comments, restored (see [restoreCode]).
     */
    fun restoreCodes(text: String, ara: ArchLibArchetype): String {
        register(ara)
        return restoreText(text, codeLookup(ara.id.physicalId))
    }

    /** As [restoreCodes], for the archetype with id (or ref) [archetypeRef], found in the [library]. */
    fun restoreCodes(text: String, archetypeRef: String): String = restoreText(text, codeLookup(archetypeRef))

    /**
     * [text], the archetype with id [archetypeId] serialised by `ArchetypeAdl2Serialiser`, with the
     * ADL 1.4 codes restored from [codeMaps] (ADL 2 to ADL 1.4 codes): its own, then those of its
     * parents, in order.
     */
    fun restoreAdl(text: String, archetypeId: String, codeMaps: List<Map<String, String>>): String =
        restoreAdl(text, mapOf(archetypeId to codeMaps))

    /**
     * [text], artefacts serialised by `ArchetypeAdl2Serialiser` (e.g. a template followed by its
     * overlays), with the ADL 1.4 codes of each restored from its code maps in [codeMapsById].
     */
    fun restoreAdl(text: String, codeMapsById: Map<String, List<Map<String, String>>>): String {
        codeMapsById.forEach { (id, maps) -> codeLookups[id] = CodeLookup(id, maps) }
        val state = AdlState()
        return text.split(LINE_SEPARATOR).mapNotNull { it -> restoreAdlLine(it, state) }.joinToString(LINE_SEPARATOR)
            .also { _ -> state.reportUnrestored() }
    }

    // ---------------- Implementation ----------------

    private val unrestored: MutableMap<String, MutableSet<String>> = linkedMapOf()

    /** Code maps of the archetypes, keyed by shredded directory (null if not ADL 1.4-coded). */
    private val codeMaps: MutableMap<String, Map<String, String>?> = mutableMapOf()

    /** Code lookups, keyed by archetype id or ref. */
    private val codeLookups: MutableMap<String, CodeLookup> = mutableMapOf()

    /**
     * Archetypes being restored, keyed by id: the library's index ignores case, so two archetypes
     * whose ids differ only in case can't both be found in it.
     */
    private val registered: MutableMap<String, ArchLibArchetype> = mutableMapOf()

    /** Register [ara], and the overlays of a template, as being restored. */
    private fun register(ara: ArchLibArchetype) {
        (listOf(ara) + ((ara as? ArchLibTemplate)?.overlays ?: emptyList())).forEach { it ->
            if (registered.put(it.id.physicalId, it) !== it)
                codeLookups.remove(it.id.physicalId)
        }
    }

    /** Code lookup for the archetype with id (or ref) [archetypeRef]: its own code map, then its parents'. */
    private fun codeLookup(archetypeRef: String): CodeLookup = codeLookups.getOrPut(archetypeRef) {
        val ara = registered[archetypeRef]
            ?: if (ArchetypeHrid.isValidAdl2Id(archetypeRef)) library?.archetypeMatchingRef(archetypeRef) else null
        CodeLookup(archetypeRef, ara?.let { it -> (listOf(it) + it.ancestors).mapNotNull { a -> codeMap(a) } } ?: emptyList())
    }

    /** The code map of [ara], if it was ADL 1.4-coded. */
    private fun codeMap(ara: ArchLibArchetype): Map<String, String>? = codeMaps.getOrPut(ara.sourcePath) {
        File(ara.sourcePath, ShreddedArchetypeWriter.ADL14_CODES_FILE_PATH).takeIf { it -> it.isFile }?.let { file ->
            Json.parseToJsonElement(file.readText()).jsonObject.mapValues { (_, code) -> code.jsonPrimitive.content }
        }
    }

    /** ADL 2 to ADL 1.4 code lookup for the archetype [archetypeId], through the code maps [maps], in order. */
    private class CodeLookup(archetypeId: String, maps: List<Map<String, String>>) {
        val archetypeId: String = archetypeId

        val maps: List<Map<String, String>> = maps

        val isEmpty: Boolean
            get() = maps.isEmpty()

        /** The ADL 1.4 code for [code], if any. */
        fun find(code: String): String? = maps.firstNotNullOfOrNull { it -> it[code] }
    }

    /**
     * The ADL 1.4 code of [code]; else its computed form, if [computeUnrecorded]; else [code]
     * (recorded in [unrestored] if it is an ADL 2 code).
     */
    private fun restoreCode(code: String, lookup: CodeLookup): String =
        lookup.find(code) ?: when {
            computeUnrecorded && isAdl2Code(code) -> Adl2TermCodeTools.adl2CodeToAdl14Code(code)
            else -> code.also { it ->
                if (isAdl2Code(it))
                    unrestored.getOrPut(lookup.archetypeId) { linkedSetOf() }.add(it)
            }
        }

    /** [text] (cADL, or a path) with the codes in it, outside strings and comments, restored. */
    private fun restoreText(text: String, lookup: CodeLookup): String =
        TEXT_TOKEN_REGEX.replace(text) { m ->
            m.groupValues[1].takeIf { it -> it.isNotEmpty() }?.let { it -> restoreCode(it, lookup) } ?: m.value
        }

    /** A term definitions or bindings key: a path or a code. */
    private fun restoreKey(key: String, lookup: CodeLookup): String =
        if (key.startsWith(PATH_LEADER)) restoreText(key, lookup) else restoreCode(key, lookup)

    private fun isAdl2Code(code: String): Boolean = ADL2_CODE_REGEX.matches(code)

    // -------- ADL text --------

    /** A part of the ADL text below which the codes are those of the archetype of [lookup], e.g. an archetype root. */
    private class Scope(indent: Int, lookup: CodeLookup) {
        val indent: Int = indent
        val lookup: CodeLookup = lookup
    }

    /** State of the restoration of an ADL text, line by line. */
    private inner class AdlState {
        /** Current section, i.e. the last line starting with a keyword. */
        var section: String = ""

        /** True if the next non-blank line is the id of an artefact. */
        var expectingId: Boolean = false

        /** Code lookup of the current artefact. */
        var artefactLookup: CodeLookup = CodeLookup("", emptyList())

        /** Scopes the current line is in, innermost last: each applies to the lines indented more than it. */
        val scopes: ArrayDeque<Scope> = ArrayDeque()

        /** Keys seen in each ODIN object being written, keyed by their indent. */
        val seenKeys: MutableMap<Int, MutableSet<String>> = mutableMapOf()

        /** True if the previous line ended within a string (of several lines). */
        var inString: Boolean = false

        /** Indent of the duplicate ODIN entry being dropped, if any. */
        var droppingIndent: Int? = null

        val lookup: CodeLookup
            get() = scopes.lastOrNull()?.lookup ?: artefactLookup

        fun startSection(name: String) {
            section = name
            scopes.clear()
            seenKeys.clear()
        }

        fun reportUnrestored() {
            val logger = library?.logger ?: return
            unrestored.forEach { (archetypeId, codes) ->
                if (reported.add(archetypeId))
                    when {
                        codeLookup(archetypeId).isEmpty ->
                            logger.warn { "ADL 1.4 codes not restored in $archetypeId: library is declared ADL 1.4-coded, but the archetype has no ADL 1.4 code map (ADL 2-coded source?)" }
                        else ->
                            logger.warn { "ADL 1.4 codes not restored in $archetypeId: ${codes.joinToString()}" }
                    }
            }
        }
    }

    /** Archetypes whose unrestored codes have been logged. */
    private val reported: MutableSet<String> = mutableSetOf()

    /** [line] with its codes restored; null if it is dropped (part of a duplicate ODIN entry). */
    private fun restoreAdlLine(line: String, state: AdlState): String? {
        val isCadl = state.section == DEFINITION_SECTION || state.section == RULES_SECTION
        // a line within a string of several lines (e.g. a description) is a text, as it is
        if (state.inString) {
            state.inString = endsInString(line, true, isCadl)
            return if (state.droppingIndent != null) null else line
        }
        val indent = line.length - line.trimStart().length
        val trimmed = line.trim()
        val dropping = state.droppingIndent

        return restoreAdlLine(line, indent, trimmed, dropping, state).also { _ -> state.inString = endsInString(line, false, isCadl) }
    }

    /**
     * True if [line] ends within a string, [inString] if it starts within one; in cADL ([isCadl]),
     * a comment (`--`) outside a string ends the line.
     */
    private fun endsInString(line: String, inString: Boolean, isCadl: Boolean): Boolean {
        var within = inString
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                within && c == '\\' -> i++
                c == '"' -> within = !within
                !within && isCadl && c == '-' && line.startsWith(CADL_COMMENT_LEADER, i) -> return false
            }
            i++
        }
        return within
    }

    private fun restoreAdlLine(line: String, indent: Int, trimmed: String, dropping: Int?, state: AdlState): String? {
        return when {
            // within a duplicate ODIN entry: dropped up to its closing line
            dropping != null -> {
                if (indent == dropping && trimmed == ODIN_BLOCK_END)
                    state.droppingIndent = null
                null
            }

            trimmed.isEmpty() -> line

            // an artefact header, or a section header
            indent == 0 -> {
                val keyword = KEYWORD_REGEX.find(line)?.value ?: ""
                when (keyword) {
                    in ARTEFACT_KEYWORDS -> {
                        state.startSection(keyword)
                        state.expectingId = true
                    }
                    in SECTION_KEYWORDS -> state.startSection(keyword)
                }
                line
            }

            state.expectingId -> {
                state.expectingId = false
                state.artefactLookup = codeLookup(trimmed)
                line
            }

            else -> {
                // a line indented no more than the start of a scope ends it (a blank line does not)
                while (trimmed.isNotEmpty() && state.scopes.isNotEmpty() && indent <= state.scopes.last().indent)
                    state.scopes.removeLast()
                when (state.section) {
                    DEFINITION_SECTION, RULES_SECTION -> restoreCadlLine(line, indent, state)
                    TERMINOLOGY_SECTION, ANNOTATIONS_SECTION, COMPONENT_TERMINOLOGIES_SECTION -> restoreOdinLine(line, indent, state)
                    RM_OVERLAY_SECTION -> restoreRmOverlayLine(line, state)
                    else -> line
                }
            }
        }
    }

    /**
     * A cADL [line]: its codes are restored; an archetype root whose content follows (in an OPT)
     * starts a scope with the codes of its archetype (its own node id is that of its parent).
     */
    private fun restoreCadlLine(line: String, indent: Int, state: AdlState): String {
        val result = restoreText(line, state.lookup)
        ARCHETYPE_ROOT_REGEX.find(line)?.let { m ->
            if (line.trimEnd().endsWith(CADL_BLOCK_START))
                state.scopes.addLast(Scope(indent, codeLookup(m.groupValues[1])))
        }
        return result
    }

    /**
     * An ODIN [line]: the strings that are a code or a path have their codes restored; a key that is
     * an archetype id (in the component terminologies) starts a scope with the codes of that
     * archetype; an entry whose restored key has already been seen in the same object is dropped.
     * In the terminologies (the component terminologies too), the `adl14_code` items of terms are
     * dropped, and their texts left as they are.
     */
    private fun restoreOdinLine(line: String, indent: Int, state: AdlState): String? {
        val isTerminology = state.section == TERMINOLOGY_SECTION || state.section == COMPONENT_TERMINOLOGIES_SECTION
        if (isTerminology && ADL14_CODE_ITEM_REGEX.containsMatchIn(line))
            return null
        state.seenKeys.keys.removeAll { it -> it > indent }
        // the texts of terms are texts, even if they look like codes
        if (isTerminology && TERM_TEXT_ITEM_REGEX.containsMatchIn(line))
            return line
        val keyMatch = ODIN_KEY_REGEX.find(line)
        val key = keyMatch?.groupValues?.get(1)
        if (key != null && ArchetypeHrid.isValidAdl2Id(key)) {
            state.scopes.addLast(Scope(indent, codeLookup(key)))
            return line
        }

        val result = ODIN_STRING_REGEX.replace(line) { m ->
            val content = m.groupValues[1]
            when {
                isAdl2Code(content) -> "\"" + restoreCode(content, state.lookup) + "\""
                content.startsWith(PATH_LEADER) && content.none { it -> it.isWhitespace() } -> "\"" + restoreText(content, state.lookup) + "\""
                else -> m.value
            }
        }

        val restoredKey = keyMatch?.let { _ -> ODIN_KEY_REGEX.find(result)?.groupValues?.get(1) }
        return when {
            restoredKey == null || state.seenKeys.getOrPut(indent) { mutableSetOf() }.add(restoredKey) -> result

            // a duplicate entry: dropped, with the rest of its block if it isn't on one line
            else -> {
                if (!result.trimEnd().endsWith(ODIN_BLOCK_END))
                    state.droppingIndent = indent
                null
            }
        }
    }

    /**
     * An rm_overlay [line]: the node ids of the path keying a setting, and an alias code, are
     * restored. A path of a template runs through the archetype roots it includes, into the codes
     * of those archetypes, which may not be in the template's code maps: a node id not found is
     * restored by the inverse of the conversion of ADL 1.4 node ids (`id5` -> `at0004`, `id9001`
     * -> `at9001`), which is the same for all archetypes.
     */
    private fun restoreRmOverlayLine(line: String, state: AdlState): String {
        val withPaths = ODIN_KEY_REGEX.find(line)?.let { m ->
            val path = m.groupValues[1]
            val restored = PATH_ID_CODE_REGEX.replace(path) { it -> "[" + (state.lookup.find(it.groupValues[1]) ?: inverseIdCode(it.groupValues[1])) + "]" }
            line.replaceFirst("[\"$path\"]", "[\"$restored\"]")
        } ?: line
        return LOCAL_TERM_CODE_REGEX.replace(withPaths) { it -> "[local::" + restoreCode(it.groupValues[1], state.lookup) + "]" }
    }

    /** The ADL 1.4 code converted to the ADL 2 node id [code] by `Adl2TermCodeTools.adl14IdCodeToAdl2IdCode`. */
    private fun inverseIdCode(code: String): String {
        val topLevel = code.removePrefix(ID_CODE_LEADER).substringBefore(".")
        val rest = code.removePrefix(ID_CODE_LEADER).substring(topLevel.length)
        val n = topLevel.toIntOrNull() ?: return code
        val legacyTop = if (n in 1..ZERO_PADDED_LIMIT) "%04d".format(n - 1) else topLevel
        return "at$legacyTop$rest"
    }

    // -------- JSON --------

    private fun archetypeIdOf(obj: JsonObject): String = (obj[ARCHETYPE_ID_KEY] as? JsonPrimitive)?.contentOrNull ?: ""

    private fun restoreArchetype(obj: JsonObject): JsonObject {
        val lookup = codeLookup(archetypeIdOf(obj))
        return mapEntries(obj) { key, value ->
            when (key) {
                DEFINITION_KEY -> restoreCObject(value.jsonObject, lookup)
                RULES_KEY -> mapArray(value) { it -> mapField(it.jsonObject, SOURCE_TEXT_KEY) { text -> restoreText(text, lookup) } }
                TERMINOLOGY_KEY -> restoreTerminology(value.jsonObject, lookup)
                ANNOTATIONS_KEY -> mapEachGroup(value) { group -> mapKeys(group) { path -> restoreText(path, lookup) } }
                COMPONENT_TERMINOLOGIES_KEY -> JsonObject(value.jsonObject.mapValues { (archetypeId, terminology) ->
                    restoreTerminology(terminology.jsonObject, codeLookup(archetypeId))
                })
                else -> value
            }
        }
    }

    /**
     * [obj], an object constraint node, with its codes restored; below an archetype root (in an
     * OPT), the codes are those of the archetype it refers to.
     */
    private fun restoreCObject(obj: JsonObject, lookup: CodeLookup): JsonObject {
        val type = (obj[TYPE_KEY] as? JsonPrimitive)?.contentOrNull
        val childLookup = when (type) {
            C_ARCHETYPE_ROOT_TYPE -> (obj[ARCHETYPE_REF_KEY] as? JsonPrimitive)?.contentOrNull?.let { it -> codeLookup(it) } ?: lookup
            else -> lookup
        }
        return mapEntries(obj) { key, value ->
            when (key) {
                NODE_ID_KEY -> restoreCodeValue(value, lookup)
                SIBLING_ORDER_KEY -> mapField(value.jsonObject, SIBLING_NODE_ID_KEY) { it -> restoreCode(it, lookup) }
                ATTRIBUTES_KEY -> mapArray(value) { it -> restoreCAttribute(it.jsonObject, childLookup) }
                TARGET_PATH_KEY -> mapString(value) { it -> restoreText(it, lookup) }
                CONSTRAINT_KEY, ASSUMED_VALUE_KEY, DEFAULT_VALUE_KEY, VALUE_SET_TERMS_KEY ->
                    if (type == C_TERMINOLOGY_CODE_TYPE) restoreCodeValues(value, lookup) else value
                // the default value of an object, a tree of single-valued constraints
                DEFAULT_OBJECT_KEY -> restoreCObject(value.jsonObject, lookup)
                TARGET_KEY -> if (type == CONSTRAINT_REF_TYPE) restoreCodeValue(value, lookup) else value
                else -> value
            }
        }
    }

    private fun restoreCAttribute(obj: JsonObject, lookup: CodeLookup): JsonObject =
        mapEntries(obj) { key, value ->
            when (key) {
                DIFFERENTIAL_PATH_KEY -> mapString(value) { it -> restoreText(it, lookup) }
                CHILDREN_KEY -> mapArray(value) { it -> restoreCObject(it.jsonObject, lookup) }
                else -> value
            }
        }

    private fun restoreTerminology(obj: JsonObject, lookup: CodeLookup): JsonObject =
        mapEntries(obj) { key, value ->
            when (key) {
                CONCEPT_CODE_KEY, LAST_NEW_DEFINITION_CODE_KEY -> restoreCodeValue(value, lookup)
                TERM_DEFINITIONS_KEY -> mapEachGroup(value) { group ->
                    JsonObject(mapKeys(group) { it -> restoreCode(it, lookup) }.mapValues { (_, term) -> withoutAdl14Code(term) })
                }
                TERM_BINDINGS_KEY -> mapEachGroup(value) { group -> mapKeys(group) { it -> restoreKey(it, lookup) } }
                HIGHEST_REDEFINED_CODE_INDEX_KEY -> (value as? JsonObject)?.let { it -> mapKeys(it) { code -> restoreCode(code, lookup) } } ?: value
                VALUE_SETS_KEY -> (value as? JsonObject)?.let { valueSets ->
                    JsonObject(mapKeys(valueSets) { it -> restoreCode(it, lookup) }.mapValues { (_, vs) ->
                        mapEntries(vs.jsonObject) { vsKey, vsValue ->
                            when (vsKey) {
                                VALUE_SET_ID_KEY, VALUE_SET_MEMBERS_KEY -> restoreCodeValues(vsValue, lookup)
                                else -> vsValue
                            }
                        }
                    })
                } ?: value
                else -> value
            }
        }

    /** The JSON term [term] without its `adl14_code` other item, if any. */
    private fun withoutAdl14Code(term: JsonElement): JsonElement {
        val obj = term as? JsonObject ?: return term
        val otherItems = obj[OTHER_ITEMS_KEY] as? JsonObject ?: return term
        if (!otherItems.containsKey(Adl14CodeConverter.ADL14_CODE_KEY)) return term
        val remaining = JsonObject(otherItems.filterKeys { it -> it != Adl14CodeConverter.ADL14_CODE_KEY })
        return JsonObject(obj.mapValues { (key, value) -> if (key == OTHER_ITEMS_KEY) remaining else value })
    }

    private fun restoreCodeValue(value: JsonElement, lookup: CodeLookup): JsonElement =
        mapString(value) { it -> restoreCode(it, lookup) }

    /** A code, or an array of codes. */
    private fun restoreCodeValues(value: JsonElement, lookup: CodeLookup): JsonElement =
        if (value is JsonArray) mapArray(value) { it -> restoreCodeValue(it, lookup) } else restoreCodeValue(value, lookup)

    private fun mapEntries(obj: JsonObject, transform: (String, JsonElement) -> JsonElement): JsonObject =
        JsonObject(obj.mapValues { (key, value) -> transform(key, value) })

    /** [obj] with its keys mapped by [transform]; of keys mapped to the same key, the first is kept. */
    private fun mapKeys(obj: JsonObject, transform: (String) -> String): JsonObject {
        val result = linkedMapOf<String, JsonElement>()
        obj.forEach { (key, value) -> result.putIfAbsent(transform(key), value) }
        return JsonObject(result)
    }

    /** Apply [transform] to each object in the object [groups], e.g. each language of the term definitions. */
    private fun mapEachGroup(groups: JsonElement, transform: (JsonObject) -> JsonObject): JsonElement =
        (groups as? JsonObject)?.let { obj ->
            JsonObject(obj.mapValues { (_, group) -> (group as? JsonObject)?.let { it -> transform(it) } ?: group })
        } ?: groups

    private fun mapArray(value: JsonElement, transform: (JsonElement) -> JsonElement): JsonElement =
        (value as? JsonArray)?.let { arr -> JsonArray(arr.map { it -> transform(it) }) } ?: value

    private fun mapString(value: JsonElement, transform: (String) -> String): JsonElement =
        (value as? JsonPrimitive)?.takeIf { it -> it.isString }?.let { it -> JsonPrimitive(transform(it.content)) } ?: value

    private fun mapField(obj: JsonObject, field: String, transform: (String) -> String): JsonObject =
        mapEntries(obj) { key, value -> if (key == field) mapString(value, transform) else value }

    private companion object {
        /** As for the output of `ArchetypeDtoSerialiser`. */
        val OUTPUT_JSON: Json = Json { prettyPrint = true }

        const val LINE_SEPARATOR: String = "\n"
        const val PATH_LEADER: String = "/"
        const val CODE_PATTERN: String = """[0-9]+(?:\.[0-9]+)*"""

        val ADL2_CODE_REGEX: Regex = Regex("""^(?:id|at|ac)$CODE_PATTERN$""")

        /** Matches a comment, a string, or (group 1) a code, as for the conversion by the shredder. */
        val TEXT_TOKEN_REGEX: Regex = Regex(
            """--[^\n]*""" +
            """|"(?:[^"\\]|\\.)*"""" +
            """|(?<![A-Za-z0-9_])((?:id|at|ac)$CODE_PATTERN)(?![A-Za-z0-9_])"""
        )

        // -------- ADL text --------

        val KEYWORD_REGEX: Regex = Regex("""^[a-z_]+""")

        val ARTEFACT_KEYWORDS: Set<String> = setOf(
            AmmDefinitions.ARTEFACT_TYPE_ARCHETYPE, AmmDefinitions.ARTEFACT_TYPE_TEMPLATE,
            AmmDefinitions.ARTEFACT_TYPE_TEMPLATE_OVERLAY, AmmDefinitions.ARTEFACT_TYPE_OPERATIONAL_TEMPLATE
        )

        const val DEFINITION_SECTION: String = "definition"
        const val RULES_SECTION: String = "rules"
        const val TERMINOLOGY_SECTION: String = "terminology"
        const val ANNOTATIONS_SECTION: String = "annotations"
        const val RM_OVERLAY_SECTION: String = "rm_overlay"
        const val ID_CODE_LEADER: String = "id"

        /** The largest ADL 2 node id converted from a zero-padded ADL 1.4 code (`at0999` -> `id1000`). */
        const val ZERO_PADDED_LIMIT: Int = 1000

        /** A local term code, e.g. the alias `[local::at12]` of an rm_overlay setting. */
        val LOCAL_TERM_CODE_REGEX: Regex = Regex("""\[local::((?:at|ac)[0-9]+(?:\.[0-9]+)*)\]""")

        /** A node id code in a path. */
        val PATH_ID_CODE_REGEX: Regex = Regex("""\[(id[0-9]+(?:\.[0-9]+)*)\]""")
        const val COMPONENT_TERMINOLOGIES_SECTION: String = "component_terminologies"

        val SECTION_KEYWORDS: Set<String> = setOf(
            "specialize", "specialise", "language", "description", DEFINITION_SECTION, RULES_SECTION,
            RM_OVERLAY_SECTION, TERMINOLOGY_SECTION, ANNOTATIONS_SECTION, COMPONENT_TERMINOLOGIES_SECTION
        )

        /** An archetype root node, e.g. `[id5, openEHR-EHR-CLUSTER.device.v1.0.0]` (group 1: the archetype id). */
        val ARCHETYPE_ROOT_REGEX: Regex = Regex("""\[(?:id|at)$CODE_PATTERN,\s*([A-Za-z][^\],\s]*)\]""")

        const val CADL_BLOCK_START: String = "{"
        const val CADL_COMMENT_LEADER: String = "--"
        const val ODIN_BLOCK_END: String = ">"

        /** The key of an ODIN entry, e.g. `["id11"] = <` (group 1: the key). */
        /** A text item of a term definition, in ODIN. */
        val TERM_TEXT_ITEM_REGEX: Regex = Regex("""^\s*(?:text|description|comment)\s*=""")

        /** The `adl14_code` item of a term definition, in ODIN. */
        val ADL14_CODE_ITEM_REGEX: Regex = Regex("""^\s*${Adl14CodeConverter.ADL14_CODE_KEY}\s*=""")

        const val OTHER_ITEMS_KEY: String = "other_items"

        val ODIN_KEY_REGEX: Regex = Regex("""^\s*\["((?:[^"\\]|\\.)*)"\]\s*=""")

        /** An ODIN string (group 1: its content). */
        val ODIN_STRING_REGEX: Regex = Regex(""""((?:[^"\\]|\\.)*)"""")

        // -------- JSON --------

        const val ARCHETYPE_KEY: String = "archetype"
        const val OVERLAYS_KEY: String = "overlays"
        const val ARCHETYPE_ID_KEY: String = "archetype_id"

        const val TYPE_KEY: String = "_type"
        const val C_ARCHETYPE_ROOT_TYPE: String = "C_archetype_root"
        const val C_TERMINOLOGY_CODE_TYPE: String = "C_terminology_code"
        const val CONSTRAINT_REF_TYPE: String = "Constraint_ref"

        const val DEFINITION_KEY: String = "definition"
        const val RULES_KEY: String = "rules"
        const val SOURCE_TEXT_KEY: String = "source_text"
        const val TERMINOLOGY_KEY: String = "terminology"
        const val ANNOTATIONS_KEY: String = "annotations"
        const val COMPONENT_TERMINOLOGIES_KEY: String = "component_terminologies"

        const val NODE_ID_KEY: String = "node_id"
        const val SIBLING_ORDER_KEY: String = "sibling_order"
        const val SIBLING_NODE_ID_KEY: String = "sibling_node_id"
        const val ATTRIBUTES_KEY: String = "attributes"
        const val ARCHETYPE_REF_KEY: String = "archetype_ref"
        const val TARGET_PATH_KEY: String = "target_path"
        const val CONSTRAINT_KEY: String = "constraint"
        const val ASSUMED_VALUE_KEY: String = "assumed_value"
        const val VALUE_SET_TERMS_KEY: String = "value_set_terms"
        const val TARGET_KEY: String = "target"
        const val DEFAULT_VALUE_KEY: String = "default_value"
        const val DEFAULT_OBJECT_KEY: String = "default_object"
        const val DIFFERENTIAL_PATH_KEY: String = "differential_path"
        const val CHILDREN_KEY: String = "children"

        const val CONCEPT_CODE_KEY: String = "concept_code"
        const val LAST_NEW_DEFINITION_CODE_KEY: String = "last_new_definition_code"
        const val TERM_DEFINITIONS_KEY: String = "term_definitions"
        const val TERM_BINDINGS_KEY: String = "term_bindings"
        const val HIGHEST_REDEFINED_CODE_INDEX_KEY: String = "highest_redefined_code_index"
        const val VALUE_SETS_KEY: String = "value_sets"
        const val VALUE_SET_ID_KEY: String = "id"
        const val VALUE_SET_MEMBERS_KEY: String = "members"
    }
}
