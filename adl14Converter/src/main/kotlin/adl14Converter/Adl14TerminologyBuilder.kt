package org.splashform.adl14Converter

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.splashform.adl14Coding.Adl14CodeConverter
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.aom2.model.terminology.ArchetypeTerm
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.aom2.model.terminology.ValueSet
import org.splashform.terminology.TerminologyAccess

/**
 * Builds the ADL 2 terminology of an archetype from its ADL 1.4 `ontology` section (as JSON),
 * once its definition has been converted (so that the codes are known by their use), plus the
 * terms, bindings and value sets created by the conversion:
 *
 *  - the term definitions (`term_definitions` and `constraint_definitions`, whose `items` level
 *    is removed) are keyed by the ADL 2 codes of their ADL 1.4 codes: an at-code used both as a
 *    node id and as a value code has an entry for each; one not used at all is converted as a
 *    value code;
 *  - the term bindings (`term_binding(s)` and `constraint_binding(s)`) are keyed by the ADL 2
 *    terminology ids (see [Adl14TerminologyIds]), and the ADL 2 codes or paths; a term code
 *    binding (`[SNOMED-CT::123]`) becomes the URI of the code;
 *  - `terminologies_available` is dropped.
 */
class Adl14TerminologyBuilder(ontology: JsonObject, codes: Adl14Codes, terminologyAccess: TerminologyAccess?, messages: Adl14ConversionMessages) {

    private val ontology: JsonObject = ontology

    private val codes: Adl14Codes = codes

    private val terminologyAccess: TerminologyAccess? = terminologyAccess

    private val messages: Adl14ConversionMessages = messages

    private val terminologyIds: Adl14TerminologyIds = Adl14TerminologyIds(terminologyAccess, messages)

    /** The source terms, keyed by language and ADL 1.4 code: their items (text, description, comment...), in order. */
    val sourceTerms: Map<String, Map<String, Map<String, String>>> =
        mergeLanguages(termTable(TERM_DEFINITIONS_KEY), termTable(CONSTRAINT_DEFINITIONS_KEY))

    /** The languages of the terminology. */
    val languages: List<String> = sourceTerms.keys.toList()

    /** Terms created by the conversion, keyed by language and ADL 2 code. */
    val newTerms: MutableMap<String, MutableMap<String, ArchetypeTerm>> = linkedMapOf()

    /** Value sets created by the conversion, keyed by id. */
    val valueSets: MutableMap<String, ValueSet> = linkedMapOf()

    /** Term bindings created by the conversion, keyed by ADL 2 terminology id and code. */
    val termBindings: MutableMap<String, MutableMap<String, String>> = linkedMapOf()

    /** The code maps (ADL 2 to ADL 1.4) of the specialisation parents, if any, nearest first. */
    var parentCodeMaps: List<Map<String, String>> = emptyList()

    /** Value sets and bindings of the flat parent, if any, which are reused rather than created again. */
    var parentTerminology: ArchetypeTerminology? = null

    /** ADL 1.4 codes whose terms are given to other codes (see [moveTerms]), and are not converted themselves. */
    private val movedCodes: MutableSet<String> = mutableSetOf()

    /** Give the source terms of the ADL 1.4 code [legacyCode] to the ADL 2 code [newCode] instead. */
    fun moveTerms(legacyCode: String, newCode: String) {
        sourceTerms.forEach { (language, terms) ->
            terms[legacyCode]?.let { items ->
                newTerms.getOrPut(language) { linkedMapOf() }[newCode] = ArchetypeTerm.makeAll(newCode, items["text"] ?: "",
                    items["description"] ?: "", items.filterKeys { it -> it != "text" && it != "description" })
            }
        }
        movedCodes.add(legacyCode)
    }

    /** Rename the value set [oldId], created by the conversion, to [newId], with its terms. */
    fun renameValueSet(oldId: String, newId: String) {
        val valueSet = valueSets.remove(oldId) ?: return
        valueSets[newId] = ValueSet(newId, valueSet.members)
        newTerms.values.forEach { terms -> terms.remove(oldId)?.let { it -> terms[newId] = it.copyWithCode(newId) } }
        codes.codeMap.remove(oldId)
    }

    /** The value set with [members], of the parent, or created. */
    fun findValueSet(members: List<String>): ValueSet? =
        parentTerminology?.valueSets?.values?.firstOrNull { it -> it.members == members }
            ?: valueSets.values.firstOrNull { it -> it.members == members }

    /** The code bound to [uri] in [terminologyId], in the parent, or created. */
    fun findBinding(terminologyId: String, uri: String): String? =
        parentTerminology?.termBindings?.get(terminologyId)?.entries?.firstOrNull { it -> it.value == uri && !it.key.startsWith("/") }?.key
            ?: termBindings[terminologyId]?.entries?.firstOrNull { it -> it.value == uri }?.key

    /**
     * Create the term of [code] in each language, from that of the nearest node at or above
     * [owner] which has one, with " (synthesised)" added (as the Archie converter does).
     */
    fun synthesiseTerm(code: String, owner: CObject?) {
        languages.forEach { language ->
            val source = ownerTerm(owner, language) ?: return@forEach
            newTerms.getOrPut(language) { linkedMapOf() }[code] = ArchetypeTerm.makeAll(code,
                (source["text"] ?: "") + SYNTHESISED, (source["description"] ?: "") + SYNTHESISED)
        }
    }

    /** The source term of the nearest node at or above [owner] which has one in [language]. */
    private fun ownerTerm(owner: CObject?, language: String): Map<String, String>? {
        var obj: CObject? = owner
        while (obj != null) {
            codes.codeMap[obj.nodeId]?.let { it -> sourceTerms[language]?.get(it) }?.let { it -> return it }
            obj = obj.parent?.parent as? CObject
        }
        return null
    }

    /**
     * The terminology, with [conceptCode]; the terms of [droppedCodes] (ADL 2 codes) are left out
     * (e.g. the `@ internal @` terms of nodes needing none in ADL 2).
     */
    fun build(originalLanguage: String, conceptCode: String, droppedCodes: Set<String>): ArchetypeTerminology {
        val terminology = ArchetypeTerminology.makeDifferential(originalLanguage, conceptCode)
        val adl2Codes = adl2CodesByAdl14Code()
        sourceTerms.forEach { (language, terms) ->
            val result = terminology.termDefinitions.getOrPut(language) { linkedMapOf() }
            terms.filterKeys { it -> it !in movedCodes }.forEach { (code, items) ->
                codesOf(code, adl2Codes).filter { it -> it !in droppedCodes }.forEach { adl2Code ->
                    result[adl2Code] = ArchetypeTerm.makeAll(adl2Code, items["text"] ?: "", items["description"] ?: "",
                        items.filterKeys { it -> it != "text" && it != "description" })
                }
            }
            newTerms[language]?.forEach { (code, term) -> result[code] = term }
        }

        bindings().forEach { (terminologyId, bindings) ->
            val result = terminology.termBindings.getOrPut(terminologyIds.adl2Id(terminologyId)) { linkedMapOf() }
            bindings.forEach { (key, value) ->
                val keys = if (key.startsWith("/")) listOf(Adl14CodeConverter.convertPathCodes(key)) else codesOf(key, adl2Codes)
                keys.forEach { it -> result[it] = bindingUri(value) }
            }
        }
        termBindings.forEach { (terminologyId, bindings) -> terminology.termBindings.getOrPut(terminologyId) { linkedMapOf() }.putAll(bindings) }
        valueSets.forEach { (id, valueSet) -> terminology.valueSets[id] = valueSet }
        return terminology
    }

    // ---- Implementation ----

    /**
     * The ADL 2 codes of the ADL 1.4 code [code]: those it was converted to; else (not used in the
     * definition) those of the nearest parent using it; else its value code.
     */
    private fun codesOf(code: String, adl2Codes: Map<String, List<String>>): List<String> =
        adl2Codes[code] ?: parentCodeMaps.firstNotNullOfOrNull { map ->
            map.entries.filter { it -> it.value == code }.map { it -> it.key }.takeIf { it -> it.isNotEmpty() }
        }?.onEach { it -> codes.register(it, code) } ?: when {
            Adl2TermCodeTools.isAdl14ValueCode(code) -> listOf(codes.valueCode(code))
            else -> listOf(code).also { _ -> messages.warning("term code $code is not an ADL 1.4 code; kept as it is") }
        }

    private fun adl2CodesByAdl14Code(): Map<String, List<String>> =
        codes.codeMap.entries.groupBy({ it -> it.value }, { it -> it.key })

    /** The URI of a binding [value]: a term code `[id::code]` becomes the URI of the code; a URI is kept. */
    private fun bindingUri(value: String): String {
        val match = TERM_CODE_REGEX.matchEntire(value.trim()) ?: return value.trim().removePrefix("<").removeSuffix(">")
        val terminologyId = match.groupValues[1]
        val code = match.groupValues[2]
        return terminologyAccess?.codeUri(terminologyId, code)
            ?: "http://${terminologyId.substringBefore("(")}.org/id/$code"
    }

    /** The term table [key] of the ontology, by language and code (ADL 1.4 wraps the codes in `items`). */
    private fun termTable(key: String): Map<String, Map<String, Map<String, String>>> {
        val table = ontology[key] as? JsonObject ?: return emptyMap()
        return table.mapValues { (_, languageTable) ->
            val obj = languageTable as? JsonObject ?: JsonObject(emptyMap())
            val items = obj[ITEMS_KEY] as? JsonObject ?: obj
            items.mapValues { (_, term) -> stringItems(term) }
        }
    }

    /** The bindings (`term_binding(s)`, `constraint_binding(s)`), by terminology id and code or path. */
    private fun bindings(): Map<String, Map<String, String>> {
        val result = linkedMapOf<String, MutableMap<String, String>>()
        BINDINGS_KEYS.forEach { key ->
            (ontology[key] as? JsonObject)?.forEach { (terminologyId, table) ->
                val obj = table as? JsonObject ?: return@forEach
                val items = obj[ITEMS_KEY] as? JsonObject ?: obj
                items.forEach { (code, value) ->
                    stringValue(value)?.let { it -> result.getOrPut(terminologyId) { linkedMapOf() }[code] = it }
                }
            }
        }
        return result
    }

    private fun stringItems(term: JsonElement): Map<String, String> =
        (term as? JsonObject)?.entries?.mapNotNull { (key, value) -> stringValue(value)?.let { it -> key to it } }?.toMap() ?: emptyMap()

    private fun stringValue(value: JsonElement): String? = when (value) {
        is JsonPrimitive -> value.contentOrNull
        is JsonArray -> value.mapNotNull { it -> (it as? JsonPrimitive)?.contentOrNull }.joinToString(", ")
        else -> null
    }

    private fun mergeLanguages(vararg tables: Map<String, Map<String, Map<String, String>>>): Map<String, Map<String, Map<String, String>>> {
        val result = linkedMapOf<String, MutableMap<String, Map<String, String>>>()
        tables.forEach { table -> table.forEach { (language, terms) -> result.getOrPut(language) { linkedMapOf() }.putAll(terms) } }
        return result
    }

    private companion object {
        const val TERM_DEFINITIONS_KEY: String = "term_definitions"
        const val CONSTRAINT_DEFINITIONS_KEY: String = "constraint_definitions"
        const val ITEMS_KEY: String = "items"
        const val SYNTHESISED: String = " (synthesised)"
        val BINDINGS_KEYS: List<String> = listOf("term_binding", "term_bindings", "constraint_binding", "constraint_bindings")
        val TERM_CODE_REGEX: Regex = Regex("""\[([^:\]]+)::([^\]]+)\]""")
    }
}
