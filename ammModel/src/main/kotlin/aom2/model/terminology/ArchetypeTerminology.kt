package org.splashform.aom2.model.terminology

/**
 * ADL terminology: the per-archetype "ontology" of term/value/value-set definitions (keyed by
 * code, then by language), term bindings to external terminologies, and value sets.
 *
 * This is a substantially trimmed conversion of the Eiffel `ARCHETYPE_TERMINOLOGY` (1436
 * lines). Not converted: the `to_flat`/`to_differential`/`merge`/`replicate_bindings`/
 * `reduce_languages_to`/`remove_inherited_codes`/`merge_specialised_*`/`import_terms` family
 * (specialisation-lineage merging, squarely flattener/comparator territory — phase 3);
 * `terminology_extracts` and the ADL 1.4 term-code-tools integration (legacy); and the
 * `DT_CONVERTIBLE` persistence plumbing (`make_dt`/`finalise_dt`/`sync_stored_properties`/
 * `clear_cache` and friends — an artefact of the Eiffel attribute-caching idiom this Kotlin port
 * doesn't need). `new_id_code_agt` (a callback letting the owning archetype coordinate new id
 * codes across all of its terminologies) is also dropped; `createAddedIdDefinition` computes the
 * next id directly from this terminology's own [highestIdCode] instead.
 *
 * The Eiffel original's `original_language: TERMINOLOGY_CODE` is simplified to a plain language
 * code string here, since every real usage only ever reads its `code_string` (e.g. "en").
 */
class ArchetypeTerminology private constructor(
    originalLanguage: String,
    conceptCode: String,
    isDifferential: Boolean
) {
    companion object {
        /** Make an empty terminology at the given specialisation depth. */
        fun makeDifferentialEmpty(originalLanguage: String, atSpecialisationDepth: Int): ArchetypeTerminology {
            require(originalLanguage.isNotEmpty()) { "Original_language_string_valid" }
            require(atSpecialisationDepth >= 0) { "Valid_specialisation_depth" }
            val conceptCode = Adl2TermCodeTools.newRootIdCodeAtLevel(atSpecialisationDepth)
            return ArchetypeTerminology(originalLanguage, conceptCode, isDifferential = true).also {
                it.initialiseTermDefinitions(ArchetypeTerm.make(conceptCode))
            }
        }

        /** Make a terminology from a concept code and original language. */
        fun makeDifferential(originalLanguage: String, conceptCode: String): ArchetypeTerminology {
            require(originalLanguage.isNotEmpty()) { "Original_language_string_valid" }
            require(Adl2TermCodeTools.isValidRootIdCode(conceptCode)) { "root_code_valid" }
            return ArchetypeTerminology(originalLanguage, conceptCode, isDifferential = true)
        }

        fun makeDefault(defaultLanguage: String = "en"): ArchetypeTerminology = makeDifferentialEmpty(defaultLanguage, 0)
    }

    init {
        require(conceptCode.isNotEmpty())
    }

    /** Original language of the terminology, as set at archetype creation or parsing time. */
    var originalLanguage: String = originalLanguage
        private set

    fun setOriginalLanguage(language: String) {
        require(language.isNotEmpty()) { "Language_valid" }
        originalLanguage = language
    }

    /** Remove any languages not in [languages]. */
    fun reduceLanguagesTo(languages: Set<String>) {
        termDefinitions.keys.retainAll(languages)
    }

    /** Term code of the concept of the terminology as a whole. */
    val conceptCode: String = conceptCode

    /** Term definitions, keyed by code, keyed by language. */
    val termDefinitions: MutableMap<String, MutableMap<String, ArchetypeTerm>> = mutableMapOf()

    /** Bindings of external terms to internal codes/paths (as URI strings), keyed by terminology id, then by key. */
    val termBindings: MutableMap<String, MutableMap<String, String>> = mutableMapOf()

    /** Value sets, keyed by ac-code. */
    val valueSets: MutableMap<String, ValueSet> = mutableMapOf()

    var isDifferential: Boolean = isDifferential

    val isFlat: Boolean
        get() = !isDifferential

    val specialisationDepth: Int
        get() = Adl2TermCodeTools.specialisationDepthFromCode(conceptCode)

    val isSpecialised: Boolean
        get() = specialisationDepth > 0

    // -------- Access --------

    val languagesAvailable: Set<String>
        get() = termDefinitions.keys

    /** All term codes across every language. */
    val termCodes: Set<String>
        get() = indexTermDefinitions().keys

    val idCodes: Set<String>
        get() = termCodes.filter { Adl2TermCodeTools.isIdCode(it) }.toSet()

    val valueCodes: Set<String>
        get() = termCodes.filter { Adl2TermCodeTools.isValueCode(it) }.toSet()

    val valueSetCodes: Set<String>
        get() = termCodes.filter { Adl2TermCodeTools.isValueSetCode(it) }.toSet()

    fun termDefinition(language: String, code: String): ArchetypeTerm {
        require(hasTermDefinition(language, code)) { "Term_definition_exists" }
        return termDefinitions.getValue(language).getValue(code)
    }

    fun definitionForCode(language: String, code: String): ArchetypeTerm? =
        if (hasLanguage(language)) termDefinitions[language]?.get(code) else null

    /** The term definitions for [code] in all languages, keyed by language. */
    fun termDefinitionsForCode(code: String): Map<String, ArchetypeTerm> {
        require(hasCode(code)) { "Term_definition_exists" }
        return termDefinitions.mapNotNull { (lang, defs) -> defs[code]?.let { lang to it } }.toMap()
    }

    fun termDefinitionsForLanguage(language: String): Map<String, ArchetypeTerm> {
        require(hasLanguage(language)) { "has_language" }
        return termDefinitions.getValue(language)
    }

    fun termBinding(terminology: String, key: String): String {
        require(hasTermBinding(terminology, key)) { "Term_code_valid" }
        return termBindings.getValue(terminology).getValue(key)
    }

    fun termBindingsForTerminology(terminology: String): Map<String, String> = termBindings[terminology] ?: emptyMap()

    fun termBindingsForKey(key: String): Map<String, String> =
        termBindings.mapNotNull { (terminologyId, bindings) -> bindings[key]?.let { terminologyId to it } }.toMap()

    /** Any binding for the terminology concept code (root archetype code), for [terminology]. */
    fun termBindingForConceptCode(terminology: String): String =
        if (hasTermBinding(terminology, conceptCode)) termBinding(terminology, conceptCode) else ""

    var lastNewDefinitionCode: String = ""
        private set

    // -------- Status Report --------

    fun hasLanguage(language: String): Boolean = termDefinitions.containsKey(language)

    fun hasTerminology(terminology: String): Boolean = termBindings.containsKey(terminology)

    fun hasCode(code: String): Boolean = termDefinitions[originalLanguage]?.containsKey(code) == true

    fun hasIdCode(code: String): Boolean = Adl2TermCodeTools.isIdCode(code) && hasCode(code)

    fun hasValueCode(code: String): Boolean = Adl2TermCodeTools.isValueCode(code) && hasCode(code)

    fun hasValueSetCode(code: String): Boolean = Adl2TermCodeTools.isValueSetCode(code) && hasCode(code)

    fun hasTermDefinition(language: String, code: String): Boolean =
        termDefinitions[language]?.containsKey(code) == true

    fun hasAnyTermBinding(key: String): Boolean = termBindings.values.any { it.containsKey(key) }

    fun hasTermBinding(terminology: String, key: String): Boolean = termBindings[terminology]?.containsKey(key) == true

    fun hasTermBindings(terminology: String): Boolean = termBindings.containsKey(terminology)

    fun hasValueSet(code: String): Boolean = valueSets.containsKey(code)

    /** True if the at-code [valueCode] is found in any value set. */
    fun hasValueSetValueCode(valueCode: String): Boolean {
        require(Adl2TermCodeTools.isValidValueCode(valueCode)) { "Valid_code" }
        return valueSets.values.any { it.hasMemberCode(valueCode) }
    }

    /** Immediate (one specialisation level deeper) redefined child codes of [code]. */
    fun immediateRedefinedChildCodes(code: String): List<String> {
        val codeSpecLevel = Adl2TermCodeTools.specialisationDepthFromCode(code)
        return termCodes.filter {
            Adl2TermCodeTools.isRedefinedChildCode(it, code) &&
                Adl2TermCodeTools.specialisationDepthFromCode(it) - codeSpecLevel == 1
        }
    }

    // -------- Comparison --------

    /** True if this terminology conforms to [other] by having the same or a subset of its languages. */
    fun semanticallyConformsTo(other: ArchetypeTerminology): Boolean {
        require(isFlat && other.isDifferential) { "Conformance" }
        return other.languagesAvailable.containsAll(languagesAvailable)
    }

    // -------- Facility --------

    /** Substitute all occurrences of [idN]-style codes in [str] with their term texts, in [language]. */
    fun substituteIdCodes(str: String, language: String): String {
        require(str.isNotEmpty()) { "Str_valid" }
        require(hasLanguage(language)) { "Lang_valid" }
        var result = str
        val marker = "[${Adl2TermCodeTools.ID_CODE_LEADER}"
        var startPos = result.indexOf(marker)
        while (startPos >= 0) {
            val endPos = result.indexOf(']', startPos)
            if (endPos < 0) break
            val code = result.substring(startPos + 1, endPos)
            if (hasCode(code)) {
                result = result.replace(code, termDefinition(language, code).text)
            }
            startPos = result.indexOf(marker, endPos)
        }
        return result
    }

    // -------- Modification --------

    /** Add a new language to the set of languages available (no action if it already exists). */
    fun addLanguage(language: String) {
        if (termDefinitions.containsKey(language)) return
        val termsForLanguage = mutableMapOf<String, ArchetypeTerm>()
        termDefinitions[language] = termsForLanguage
        if (language != originalLanguage) {
            termDefinitions[originalLanguage]?.values?.forEach { term ->
                termsForLanguage[term.code] = term.createTranslatedTerm(originalLanguage)
            }
        }
    }

    /** Set the concept of the terminology from [term]. */
    fun initialiseTermDefinitions(term: ArchetypeTerm) {
        require(isDifferential) { "Valid_archetype" }
        require(Adl2TermCodeTools.isValidRootIdCode(term.code)) { "Valid_concept_term" }
        termDefinitions[originalLanguage] = mutableMapOf(term.code to term)
    }

    /** Add a new id-code term definition, assumed to be in the original language. */
    fun createAddedIdDefinition(text: String, description: String) {
        val newTerm = ArchetypeTerm.makeAll(Adl2TermCodeTools.newAddedIdCodeAtLevel(specialisationDepth, highestIdCode), text, description)
        putNewDefinition(newTerm)
        lastNewDefinitionCode = newTerm.code
    }

    /** Add a new value-code term definition, assumed to be in the original language. */
    fun createAddedValueDefinition(text: String, description: String) {
        val newTerm = ArchetypeTerm.makeAll(Adl2TermCodeTools.newAddedValueCodeAtLevel(specialisationDepth, highestValueCode), text, description)
        putNewDefinition(newTerm)
        lastNewDefinitionCode = newTerm.code
    }

    /** Add a new value-set-code (constraint) term definition, assumed to be in the original language. */
    fun createAddedConstraintDefinition(text: String, description: String) {
        val newTerm = ArchetypeTerm.makeAll(Adl2TermCodeTools.newAddedValueSetCodeAtLevel(specialisationDepth, highestValueSetCode), text, description)
        putNewDefinition(newTerm)
        lastNewDefinitionCode = newTerm.code
    }

    /** Add a new constraint definition as a child of [parentCode]. */
    fun createRefinedDefinition(parentCode: String, text: String, description: String) {
        require(Adl2TermCodeTools.specialisationDepthFromCode(parentCode) < specialisationDepth) { "Term_valid" }
        val highCode = highestRedefinedCodeIndex.getOrDefault(parentCode, 0)
        val newTerm = ArchetypeTerm.makeAll(Adl2TermCodeTools.newRefinedCodeAtLevel(parentCode, specialisationDepth, highCode), text, description)
        putNewDefinition(newTerm)
        lastNewDefinitionCode = newTerm.code
    }

    fun putTermBinding(binding: String, terminologyId: String, bindingKey: String) {
        require(!Adl2TermCodeTools.isValidCode(bindingKey) || hasCode(bindingKey)) { "Key_valid" }
        require(!hasTermBinding(terminologyId, bindingKey)) { "Not_already_added" }
        termBindings.getOrPut(terminologyId) { mutableMapOf() }[bindingKey] = binding
    }

    fun replaceTermDefinitionItem(language: String, code: String, key: String, value: String) {
        val term = termDefinitions[language]?.get(code)
        if (term != null && term.hasKey(key)) {
            term.setValue(value, key)
        }
    }

    fun replaceTermBinding(binding: String, terminologyId: String, bindingKey: String) {
        require(hasTermBinding(terminologyId, bindingKey)) { "Already_added" }
        termBindings.getValue(terminologyId)[bindingKey] = binding
    }

    /** Copy the term with [oldCode] in all languages, adding it as a new term with [newCode]. */
    fun replicateTermDefinition(oldCode: String, newCode: String) {
        require(hasCode(oldCode)) { "Old_code_valid" }
        require(!hasCode(newCode)) { "New_code_valid" }
        for (defsForLang in termDefinitions.values) {
            val term = defsForLang[oldCode] ?: continue
            val newTerm = ArchetypeTerm.makeAll(newCode, term.text, term.description)
            defsForLang[newCode] = newTerm
        }
        updateHighestCodes(newCode)
    }

    fun putValueSet(valueSet: ValueSet) {
        require(!hasValueSet(valueSet.id)) { "Not_already_present" }
        require(hasValueSetCode(valueSet.id)) { "Valid_id" }
        valueSets[valueSet.id] = valueSet
    }

    fun removeTermBinding(key: String, terminology: String) {
        require(hasTermBinding(terminology, key)) { "Has_binding" }
        val bindings = termBindings.getValue(terminology)
        bindings.remove(key)
        if (bindings.isEmpty()) termBindings.remove(terminology)
    }

    fun removeTermBindings(key: String) {
        val toRemove = mutableListOf<String>()
        for ((terminologyId, bindings) in termBindings) {
            if (bindings.remove(key) != null && bindings.isEmpty()) {
                toRemove.add(terminologyId)
            }
        }
        toRemove.forEach { termBindings.remove(it) }
    }

    /** Completely remove the term with [code] from the terminology. */
    internal fun removeDefinition(code: String) {
        require(hasCode(code)) { "Code_found" }
        val langsToRemove = mutableListOf<String>()
        for ((lang, defs) in termDefinitions) {
            defs.remove(code)
            if (defs.isEmpty()) langsToRemove.add(lang)
        }
        langsToRemove.forEach { termDefinitions.remove(it) }
        if (hasAnyTermBinding(code)) {
            termBindings.keys.toList().forEach { terminologyId ->
                if (termBindingsForTerminology(terminologyId).containsKey(code)) {
                    removeTermBinding(code, terminologyId)
                }
            }
        }
    }

    /** Add a new term definition for the original language, with translation placeholders in all other languages. */
    internal fun putNewDefinition(term: ArchetypeTerm) {
        require(!hasCode(term.code) && Adl2TermCodeTools.specialisationDepthFromCode(term.code) <= specialisationDepth) { "Term_valid" }
        require(!hasTermDefinition(originalLanguage, term.code)) { "Definition_is_new" }
        termDefinitions.getOrPut(originalLanguage) { mutableMapOf() }[term.code] = term

        val transTerm = term.createTranslatedTerm(originalLanguage)
        for (lang in termDefinitions.keys.toList()) {
            if (lang != originalLanguage) {
                termDefinitions.getValue(lang)[transTerm.code] = transTerm
            }
        }
        updateHighestCodes(term.code)
    }

    fun replaceDefinition(language: String, term: ArchetypeTerm, replaceTranslations: Boolean) {
        require(hasLanguage(language)) { "Language_valid" }
        require(hasCode(term.code)) { "Term_valid" }
        if (language == originalLanguage && replaceTranslations) {
            putNewDefinition(term)
        } else {
            termDefinitions.getValue(language)[term.code] = term
        }
    }

    /** Add or replace terms in [terms] (keyed by language) for [code]. */
    fun putDefinitionAndTranslations(terms: Map<String, ArchetypeTerm>, code: String) {
        require(!hasCode(code)) { "Code_new" }
        require(Adl2TermCodeTools.specialisationDepthFromCode(code) <= specialisationDepth) { "Code_depth_valid" }
        for ((lang, term) in terms) {
            termDefinitions.getOrPut(lang) { mutableMapOf() }[code] = term
        }
        updateHighestCodes(code)
    }

    // -------- Highest codes --------

    /** Highest current child code index, keyed by parent code, for specialised codes at this level. */
    val highestRedefinedCodeIndex: MutableMap<String, Int> = mutableMapOf()

    /** Highest added id code at this terminology's level; 0 if none so far. */
    var highestIdCode: Int = 0
        private set

    /** Highest added value code at this terminology's level; 0 if none so far. */
    var highestValueCode: Int = 0
        private set

    /** Highest added value-set code at this terminology's level; 0 if none so far. */
    var highestValueSetCode: Int = 0
        private set

    private fun updateHighestCodes(code: String) {
        require(Adl2TermCodeTools.isValidCode(code)) { "Code_valid" }
        if (Adl2TermCodeTools.isRedefinedCode(code)) {
            val parentCode = Adl2TermCodeTools.specialisedCodeBase(code)
            val idx = Adl2TermCodeTools.specialisedCodeTail(code).toInt()
            if (idx > highestRedefinedCodeIndex.getOrDefault(parentCode, 0)) {
                highestRedefinedCodeIndex[parentCode] = idx
            }
        } else if (Adl2TermCodeTools.specialisationDepthFromCode(code) == specialisationDepth) {
            val idx = Adl2TermCodeTools.codeIndexAtLevel(code, specialisationDepth)
            when {
                Adl2TermCodeTools.isIdCode(code) -> highestIdCode = maxOf(highestIdCode, idx)
                Adl2TermCodeTools.isValueCode(code) -> highestValueCode = maxOf(highestValueCode, idx)
                Adl2TermCodeTools.isValueSetCode(code) -> highestValueSetCode = maxOf(highestValueSetCode, idx)
            }
        }
    }

    private fun indexTermDefinitions(): Map<String, ArchetypeTerm> {
        val result = mutableMapOf<String, ArchetypeTerm>()
        for (defsForLang in termDefinitions.values) {
            for ((code, term) in defsForLang) {
                result.putIfAbsent(code, term)
            }
        }
        return result
    }
}
