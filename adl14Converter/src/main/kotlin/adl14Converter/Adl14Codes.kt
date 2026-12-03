package org.splashform.adl14Converter

import org.splashform.aom2.model.terminology.Adl2TermCodeTools

/**
 * The codes of an ADL 1.4 archetype being converted: the conversion of its codes to the ADL 2
 * codes of the model built (as the shredder's `Adl14CodeConverter` converts them in a legacy
 * ADL 2 file), the new codes created by the conversion, and the map from the ADL 2 codes to
 * the ADL 1.4 codes, from which the ADL 1.4 coding is restored in the legacy ADL 2 output.
 *
 * New codes are created as by the Archie converter: in the legacy (ADL 1.4) form, with a single
 * counter from 9000 for all kinds of code (node ids, value codes and value set codes), skipping
 * any code already in use, at the specialisation depth of the archetype (e.g. `at9000`,
 * `ac9001`, `at0.9002`). The counter ([counter]) may be shared by several artefacts, e.g. a
 * template and its overlays, so that their new codes are all different (an OPT then has no two
 * nodes with the same new code).
 */
class Adl14Codes(usedCodes: Set<String>, specialisationDepth: Int, counter: Adl14CodeCounter = Adl14CodeCounter()) {

    companion object {
        const val NEW_CODE_START: Int = 9000

        private val CODE_REGEX: Regex = Regex("""\b(?:at|ac)[0-9]+(?:\.[0-9]+)*\b""")

        /** The at- and ac-codes in [text]. */
        fun codesIn(text: String): Set<String> = CODE_REGEX.findAll(text).map { it -> it.value }.toSet()
    }

    /** The ADL 1.4 codes in use (in the source, and created). */
    private val usedCodes: MutableSet<String> = usedCodes.toMutableSet()

    private val specialisationDepth: Int = specialisationDepth

    private val counter: Adl14CodeCounter = counter

    /** The ADL 1.4 code of each ADL 2 code, created or converted. */
    val codeMap: MutableMap<String, String> = linkedMapOf()

    /** The ADL 2 node id code of the ADL 1.4 at-code [code]. */
    fun nodeId(code: String): String =
        Adl2TermCodeTools.adl14IdCodeToAdl2IdCode(code).also { it -> codeMap[it] = code }

    /** The ADL 2 value or value set code of the ADL 1.4 at- or ac-code [code]. */
    fun valueCode(code: String): String =
        Adl2TermCodeTools.adl14ValueCodeToAdl2ValueCode(code).also { it -> codeMap[it] = code }

    /** The node ids created for objects with none in the source (ADL 2 codes). */
    val createdNodeIds: MutableSet<String> = linkedSetOf()

    /** A new node id; its ADL 1.4 form is a new at-code. */
    fun newNodeId(): String = nodeId(newLegacyCode(Adl2TermCodeTools.VALUE_CODE_LEADER)).also { it -> createdNodeIds.add(it) }

    /** A new value code; its ADL 1.4 form is the same. */
    fun newValueCode(): String = valueCode(newLegacyCode(Adl2TermCodeTools.VALUE_CODE_LEADER))

    /** A new value set code; its ADL 1.4 form is the same. */
    fun newValueSetCode(): String = valueCode(newLegacyCode(Adl2TermCodeTools.VALUE_SET_CODE_LEADER))

    /**
     * A new node id specialising the ADL 1.4 code [parentCode] (of a parent) at the depth of the
     * archetype, e.g. `at0004` -> `at0004.1` (ADL 2 `id5.1`), `at0004` at depth 2 -> `at0004.0.1`.
     */
    fun newSpecialisedNodeId(parentCode: String): String = nodeId(newSpecialisedCode(parentCode))

    /** A new value set code specialising the ADL 1.4 ac-code [parentCode], as for [newSpecialisedNodeId]. */
    fun newSpecialisedValueSetCode(parentCode: String): String = valueCode(newSpecialisedCode(parentCode))

    private fun newSpecialisedCode(parentCode: String): String {
        val fill = ".0".repeat((specialisationDepth - 1 - parentCode.count { it -> it == '.' }).coerceAtLeast(0))
        var n = 1
        while ("$parentCode$fill.$n" in usedCodes)
            n++
        return "$parentCode$fill.$n".also { it -> usedCodes.add(it) }
    }

    /** Record that the ADL 2 code [adl2Code] (e.g. one of a parent) has the ADL 1.4 code [adl14Code]. */
    fun register(adl2Code: String, adl14Code: String) {
        codeMap[adl2Code] = adl14Code
        usedCodes.add(adl14Code)
    }

    /** A new ADL 1.4 code with [leader], whose number isn't used by a code of any kind. */
    private fun newLegacyCode(leader: String): String {
        val depthPrefix = "0.".repeat(specialisationDepth)
        while (LEADERS.any { it -> it + depthPrefix + counter.next in usedCodes })
            counter.next++
        val result = leader + depthPrefix + counter.next
        counter.next++
        usedCodes.add(result)
        return result
    }

    private val LEADERS: List<String> = listOf(Adl2TermCodeTools.VALUE_CODE_LEADER, Adl2TermCodeTools.VALUE_SET_CODE_LEADER)
}

/** The number of the next new code (see [Adl14Codes]), from [Adl14Codes.NEW_CODE_START]. */
class Adl14CodeCounter {
    var next: Int = Adl14Codes.NEW_CODE_START
}
