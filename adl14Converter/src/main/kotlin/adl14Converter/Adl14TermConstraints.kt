package org.splashform.adl14Converter

import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.terminology.ArchetypeTerm
import org.splashform.aom2.model.terminology.ValueSet
import org.splashform.terminology.TerminologyAccess

/**
 * An ADL 1.4 term code constraint, e.g. `[local::at0001, at0002; at0001]` or `[openehr::253]`,
 * parsed from its text (comments within it are ignored).
 */
class Adl14TermCodeConstraint(terminologyId: String, codes: List<String>, assumedCode: String?) {

    companion object {
        const val LOCAL_TERMINOLOGY: String = "local"

        private val COMMENT_REGEX: Regex = Regex("--[^\n]*")

        /** Parse the text of a `TERM_CODE_CONSTRAINT` token. */
        fun parse(text: String): Adl14TermCodeConstraint {
            val inner = COMMENT_REGEX.replace(text, "").trim().removePrefix("[").removeSuffix("]")
            val terminologyId = inner.substringBefore("::").trim()
            val rest = inner.substringAfter("::")
            val codes = rest.substringBefore(";").split(",").map { it -> it.trim() }.filter { it -> it.isNotEmpty() }
            val assumed = rest.substringAfter(";", "").trim().takeIf { it -> it.isNotEmpty() }
            return Adl14TermCodeConstraint(terminologyId, codes, assumed)
        }
    }

    /** The terminology id, as in the source, e.g. `local`, `openehr`, `SNOMED-CT(2003)`. */
    val terminologyId: String = terminologyId

    val codes: List<String> = codes

    val assumedCode: String? = assumedCode

    val isLocal: Boolean
        get() = terminologyId.equals(LOCAL_TERMINOLOGY, ignoreCase = true)
}

/**
 * Converts the ADL 1.4 term code constraints of an archetype to ADL 2, as the Archie converter
 * (`ADL14TermConstraintConverter`) does, creating the codes, term bindings, value sets and
 * terms needed in [terminology]:
 *
 *  - a single local code becomes that code (`[local::at0003]` -> `[at3]`);
 *  - several local codes become a value set of them, found or created (a new ac-code, with a
 *    term made from that of the nearest node above the constraint, "(synthesised)");
 *  - an external code becomes a value code bound to the code's URI, found (by URI, in the
 *    archetype or its parent) or created, whose term is the code's rubric in the terminology;
 *    several external codes become a value set of such codes;
 *  - a local ac-code becomes the ADL 2 ac-code.
 *
 * Terminology ids are mapped to ADL 2 ids by [Adl14TerminologyIds].
 */
class Adl14TermConstraintConverter(
    codes: Adl14Codes,
    terminology: Adl14TerminologyBuilder,
    terminologyAccess: TerminologyAccess?,
    messages: Adl14ConversionMessages
) {

    private val codes: Adl14Codes = codes

    private val terminology: Adl14TerminologyBuilder = terminology

    private val terminologyIds: Adl14TerminologyIds = Adl14TerminologyIds(terminologyAccess, messages)

    private val terminologyAccess: TerminologyAccess? = terminologyAccess

    private val messages: Adl14ConversionMessages = messages

    /**
     * The ADL 2 constraint (a code, or a value set code) and assumed value of [constraint], the
     * constraint of a node of [owner] (for the term of a new value set); null if it has no codes.
     */
    fun convert(constraint: Adl14TermCodeConstraint, owner: CObject?): Pair<String, String?>? {
        if (constraint.codes.isEmpty()) {
            messages.warning("empty term constraint [${constraint.terminologyId}::] dropped")
            return null
        }
        val converted = when {
            constraint.isLocal && constraint.codes.size == 1 -> localCode(constraint.codes[0])
            constraint.isLocal -> valueSet(constraint.codes.map { it -> localCode(it) }, owner)
            constraint.codes.size == 1 -> externalCode(constraint.terminologyId, constraint.codes[0])
            else -> valueSet(constraint.codes.map { it -> externalCode(constraint.terminologyId, it) }, owner)
        }
        val assumed = constraint.assumedCode?.let { it ->
            if (constraint.isLocal) localCode(it) else externalCode(constraint.terminologyId, it)
        }
        return Pair(converted, assumed)
    }

    /** The value code of the ADL 1.4 local code [code] (an at-code, or an ac-code). */
    fun localCode(code: String): String = codes.valueCode(code)

    /** The value set with the [members] (in order), found or created, with a term from [owner]. */
    fun valueSet(members: List<String>, owner: CObject?): String {
        val distinctMembers = members.distinct()
        terminology.findValueSet(distinctMembers)?.let { it -> return it.id }
        val id = codes.newValueSetCode()
        terminology.valueSets[id] = ValueSet(id, distinctMembers)
        terminology.synthesiseTerm(id, owner)
        return id
    }

    /** The value code bound to the code [code] of the terminology [terminologyId], found or created. */
    fun externalCode(terminologyId: String, code: String): String {
        val adl2TerminologyId = terminologyIds.adl2Id(terminologyId)
        val uri = codeUri(terminologyId, code)
        terminology.findBinding(adl2TerminologyId, uri)?.let { it -> return it }
        val valueCode = codes.newValueCode()
        terminology.termBindings.getOrPut(adl2TerminologyId) { linkedMapOf() }[valueCode] = uri
        terminology.languages.forEach { language ->
            val rubric = terminologyAccess?.rubric(terminologyId, code, language)
            val text = rubric
                ?: terminologyAccess?.rubric(terminologyId, code, ENGLISH)?.let { it -> "* $it ($ENGLISH)" }
                ?: "Term binding for $terminologyId::$code, translation not known in ADL 1.4 -> ADL 2 converter"
            terminology.newTerms.getOrPut(language) { linkedMapOf() }[valueCode] = ArchetypeTerm.makeAll(valueCode, text, text)
        }
        return valueCode
    }

    /** The URI of [code] of [terminologyId], from the terminology repository, else as the Archie converter makes it. */
    private fun codeUri(terminologyId: String, code: String): String {
        terminologyAccess?.codeUri(terminologyId, code)?.let { it -> return it }
        val name = terminologyId.substringBefore("(").trim()
        val version = terminologyId.substringAfter("(", "").removeSuffix(")").trim()
        return if (version.isNotEmpty()) "http://$name.org/ver/$version/id/$code" else "http://$name.org/id/$code"
    }

    private companion object {
        const val ENGLISH: String = "en"
    }
}

/**
 * Maps ADL 1.4 terminology ids (e.g. `SNOMED-CT`, `openehr`, `LOINC(2.65)`) to the ADL 2 ids
 * `<issuer>.<code_namespace>` of the SPLASH terminology repository; where the namespace has the
 * same name as its issuer (an issuer with one product, e.g. `snomed`, `loinc`, `openehr`), the
 * id is just the issuer. An id the repository doesn't know is kept, and reported once.
 */
class Adl14TerminologyIds(terminologyAccess: TerminologyAccess?, messages: Adl14ConversionMessages) {

    private val terminologyAccess: TerminologyAccess? = terminologyAccess

    private val messages: Adl14ConversionMessages = messages

    private val reported: MutableSet<String> = mutableSetOf()

    fun adl2Id(terminologyId: String): String {
        val ref = terminologyAccess?.resolve(terminologyId)
        return when {
            ref == null -> terminologyId.also { it ->
                if (reported.add(it))
                    messages.warning("terminology id $it not known in the terminology repository; kept as it is")
            }
            ref.issuer.equals(ref.namespace, ignoreCase = true) -> ref.issuer
            else -> ref.qualifiedId
        }
    }
}
