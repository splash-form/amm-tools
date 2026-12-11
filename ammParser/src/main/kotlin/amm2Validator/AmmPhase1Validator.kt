package org.splashform.amm2Validator

import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CIterator
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.ammUtils.objectGraph.OgPath

/**
 * Phase 1 validation: validation of basic archetype structure and terminology, of the
 * differential archetype on its own (other than using the flat parent's terminology and paths
 * for specialised archetypes). Converted from the Eiffel `AOM_PHASE_1_VALIDATOR`.
 *
 * Stateless: all per-archetype state is in the [AmmValidationContext] passed to [validate].
 *
 * Differences from the Eiffel original:
 *  - The `AUTHORED_ARCHETYPE_VALIDATOR` call is replaced by [validateAuthoredArchetype], which
 *    does the checks still meaningful for a materialised archetype: original language (VOLT),
 *    metadata versions (VARAV/VARRV), translation languages present in the terminology (VOTM),
 *    and description details present for every declared language (VDLM, new). The remaining
 *    structural checks of that validator are subsumed by materialisation.
 *  - [validateDescriptiveTexts] (new) checks for empty descriptive texts (VTTE, VDTE, WDTE).
 *  - In [validateTerminologyBindings], the check of binding targets against a terminology
 *    service (VETDF/WETDF) is not converted, since no terminology service exists here.
 */
object AmmPhase1Validator {

    // ---------------- Validation ----------------

    fun validate(ctx: AmmValidationContext) {
        val diff = ctx.archDiffChild

        // basic validation
        validateBasics(ctx)
        validateLanguagesConsistency(ctx)
        if (ctx.passed && diff is AuthoredArchetype)
            validateAuthoredArchetype(ctx, diff)

        // definition and terminology validation
        if (ctx.passed) {
            validateDefinitionStructure(ctx)
            validateTerminology(ctx)
        }

        // rebuilding might not work earlier because there might be invalid node ids
        if (ctx.passed) {
            diff.rebuild()

            // validation requiring the archetype xref tables
            validateSlots(ctx)
            validateSuppliers(ctx)
        }

        // validation that assumes terminology is valid
        if (ctx.passed)
            validateDefinitionCodes(ctx)

        // annotations
        if (ctx.passed && diff is AuthoredArchetype)
            validateAnnotations(ctx, diff)

        if (ctx.passed)
            reportUnusedTerminologyCodes(ctx)

        // independent of all the above, so run regardless of whether they passed
        if (diff is AuthoredArchetype) {
            validateDescriptiveTexts(ctx, diff)
        }
    }

    // ---------------- Implementation ----------------

    private const val ROOT_ID_CODE_REGEX_PATTERN: String = "id1(.1)*"
    private const val ANY_CODE_REGEX_PATTERN: String = "(id|at|ac)(0|[1-9][0-9]*)(\\.(0|[1-9][0-9]*))*"
    private val STANDARD_VERSION_REGEX: Regex = Regex("""^[0-9]+\.[0-9]+\.[0-9]+$""")

    /** Major version of archetypes that are still in draft. */
    private const val DRAFT_MAJOR_VERSION: String = "0"

    /**
     * Check that each annotation path is valid: an archetype path (one containing at least one
     * node id) must exist in the archetype or its flat parent (VRANP1); any other path is a pure
     * reference model path, which must exist in the reference model from the root type (VRANP2).
     * Converted from the Eiffel `AUTHORED_ARCHETYPE_VALIDATOR.validate_annotations`, which also
     * notes (as a FIXME) the unimplemented check that annotations in different languages have the
     * same structure.
     */
    private fun validateAnnotations(ctx: AmmValidationContext, diff: AuthoredArchetype) {
        diff.annotations?.documentation?.forEach { (lang, pathTable) ->
            pathTable.keys.forEach { annPath ->
                if (ArchetypePathAnalyser.makeFromString(annPath).isArchetypePath) {
                    if (!(diff.hasPath(annPath) || ctx.archFlatParent?.hasPath(annPath) == true))
                        ctx.addError("VRANP1", lang, annPath)
                } else if (!ctx.refModel.hasPropertyPath(diff.definition.rmTypeName, annPath)) {
                    ctx.addError("VRANP2", lang, annPath)
                }
            }
        }
    }

    /** Are basic features of the archetype structurally intact and correct? */
    private fun validateBasics(ctx: AmmValidationContext) {
        val diff = ctx.archDiffChild
        when {
            diff.definition.rmTypeName != diff.archetypeId.rmClass ->
                ctx.addError("VARDT", diff.archetypeId.rmClass, diff.definition.rmTypeName)

            !Adl2TermCodeTools.isValidRootIdCode(diff.conceptId) ->
                ctx.addError("VARCN", diff.conceptId, ROOT_ID_CODE_REGEX_PATTERN)

            // empty terminology
            diff.terminology.termDefinitions.isEmpty() ->
                ctx.addError("STCNT")

            // if specialised according to declaration of parent archetype id
            diff.isSpecialised -> {
                if (diff.specialisationDepth != ctx.flatParent.specialisationDepth + 1) {
                    ctx.addError("VACSD", Adl2TermCodeTools.specialisationDepthFromCode(diff.conceptId), diff.specialisationDepth)
                }
            }

            // not specialised
            else -> {
                if (Adl2TermCodeTools.specialisationDepthFromCode(diff.conceptId) != 0) {
                    ctx.addError("VACSDtop", Adl2TermCodeTools.specialisationDepthFromCode(diff.conceptId))
                }
            }
        }
    }

    /** Check that the languages in a specialised archetype are a subset of those in the flat parent. */
    private fun validateLanguagesConsistency(ctx: AmmValidationContext) {
        val diff = ctx.archDiffChild
        if (diff.isSpecialised && !ctx.flatParent.languagesAvailable.containsAll(diff.languagesAvailable))
            ctx.addError("VALC", diff.languagesAvailable.joinToString(), ctx.flatParent.languagesAvailable.joinToString())
    }

    /**
     * Check that all linguistic and metadata items of an authored archetype are coherent: the
     * original language and all translation languages (from `language.json`) are in the
     * terminology, and each has description details.
     */
    private fun validateAuthoredArchetype(ctx: AmmValidationContext, authArch: AuthoredArchetype) {
        val termLangs = authArch.terminology.languagesAvailable
        if (authArch.originalLanguage !in termLangs) {
            ctx.addError("VOLT", authArch.originalLanguage)
        }

        when {
            !STANDARD_VERSION_REGEX.matches(authArch.adlVersion) -> ctx.addError("VARAV", authArch.adlVersion)
            !STANDARD_VERSION_REGEX.matches(authArch.rmRelease) -> ctx.addError("VARRV", authArch.rmRelease)
        }

        // check that languages defined in translations section are in the archetype terminology
        val declaredLangs = listOf(authArch.originalLanguage) + authArch.translations.keys
        val missingInTerminology = declaredLangs.filter { it -> it !in termLangs }
        if (missingInTerminology.isNotEmpty()) {
            ctx.addError("VOTM", missingInTerminology.joinToString())
        }

        // check that every declared language has description details
        val missingDetails = declaredLangs.filter { it -> authArch.description.detailForLanguage(it) == null }
        if (missingDetails.isNotEmpty()) {
            ctx.addError("VDLM", missingDetails.joinToString())
        }
    }

    /**
     * Check for empty descriptive texts:
     *  - a term definition's text must never be empty (VTTE);
     *  - in a non-draft archetype (major version > 0), the `purpose` and `use` of the
     *    description details must not be empty
     *  - warning WDTE is generated for an empty term definition description in a non-v0 archetype.*
     *  - `keywords` and `misuse` are optional.
     */
    private fun validateDescriptiveTexts(ctx: AmmValidationContext, authArch: AuthoredArchetype) {
        val terminology = authArch.terminology
        terminology.termDefinitions.forEach { (lang, terms) ->
            terms.values.filter { it -> it.text.isEmpty() }.forEach { term -> ctx.addWarning("VTTE", term.code, lang) }
        }

        if (authArch.archetypeId.majorVersion == DRAFT_MAJOR_VERSION) return

        val originalLang = authArch.originalLanguage
        val version = authArch.archetypeId.releaseVersion

        // report an empty text in language [lang], given whether the same text is present in the original language
        fun reportEmpty(lang: String, item: String, originalHasText: Boolean) {
            when {
                lang == originalLang -> ctx.addError("VDTE", item, lang, version)
                originalHasText -> ctx.addWarning("WDTE", item, lang)
            }
        }

        val originalDetail = authArch.description.detailForLanguage(originalLang)
        authArch.description.details.forEach { (lang, detail) ->
            if (detail.purpose.isEmpty()) reportEmpty(lang, "purpose", originalDetail?.purpose?.isNotEmpty() == true)
            if (detail.use.isEmpty()) reportEmpty(lang, "use", originalDetail?.use?.isNotEmpty() == true)
        }

        val originalTerms = terminology.termDefinitions[originalLang].orEmpty()
        terminology.termDefinitions.forEach { (lang, terms) ->
            terms.values.filter { it -> it.description.isEmpty() }.forEach { term ->
                ctx.addWarning("WDTE", "description of term ${term.code}", lang)
            }
        }
    }

    /** Validate the definition structure of the archetype: legality of differential paths. */
    private fun validateDefinitionStructure(ctx: AmmValidationContext) {
        CIterator(ctx.archDiffChild.definition).doUntilSurface(
            { node, _ -> doValidateStructureNode(ctx, node) },
            { _ -> ctx.passed }
        )
    }

    private fun doValidateStructureNode(ctx: AmmValidationContext, node: ArchetypeConstraint) {
        if (node is CAttribute && node.hasDifferentialPath) {
            // a differential path in a non-specialised archetype is an error
            if (!ctx.isSpecialised) {
                ctx.addError("VDIFV", node.path)
            } else {
                // if path doesn't exist in flat parent, or path of immediate parent node doesn't
                // exist in flat parent either, it's an error
                val flatParent = ctx.flatParent
                val apa = ArchetypePathAnalyser.make(node.ogPath)
                if (!apa.isPhantomPathAtLevel(flatParent.specialisationDepth)) {
                    val flatAncPath = apa.pathAtLevel(flatParent.specialisationDepth)
                    if (!flatParent.hasPath(flatAncPath)) {
                        // allow for a terminal attribute under a parent object, but not if parent
                        // is the root, i.e. '/' (since parent archetype is guaranteed to have that)
                        val parentPath = OgPath(flatAncPath).parentPath()
                        if (parentPath.isRoot || !flatParent.hasPath(parentPath.asString())) {
                            ctx.addError("VDIFP1", node.path, flatAncPath)
                        }
                    }
                } else {
                    ctx.addError("VDIFP3", node.path)
                }
            }
        }
    }

    /**
     * Check that all slot definitions are valid, according to logic:
     *  - IF includes not empty and = 'any' THEN not (excludes empty or /= 'any') ==> Error
     *  - ELSEIF includes not empty and /= 'any' THEN not (excludes empty or = 'any') ==> Error
     */
    private fun validateSlots(ctx: AmmValidationContext) {
        ctx.archDiffChild.slotIndex.forEach { slot ->
            val includes = slot.includes
            val excludes = slot.excludes
            if (includes.isNotEmpty()) {
                if (includes.first().matchesAny) {
                    if (!(excludes.isEmpty() || !excludes.first().matchesAny)) {
                        ctx.addError("VDSEV1", slot.rmTypeName, slot.path)
                    }
                } else if (!(excludes.isEmpty() || excludes.first().matchesAny)) {
                    ctx.addError("VDSEV2", slot.rmTypeName, slot.path)
                }
            }
        }
    }

    /**
     * Check that every [org.splashform.aom2.model.constraint.CArchetypeRoot] refers to a known
     * archetype whose RM type is compatible with the node.
     */
    private fun validateSuppliers(ctx: AmmValidationContext) {
        ctx.archDiffChild.suppliersIndex.forEach { (archetypeRef, carList) ->
            // check that supplier is known in archetype library
            if (!ctx.library.hasArchetypeMatchingRef(archetypeRef))
                ctx.addError("VARXRA", carList.first().path, archetypeRef)

            // check that the RM type in the archetype reference is compatible with the RM type of the C_ARCHETYPE_ROOT node
            carList.forEach { car ->
                val fillerId = ArchetypeHrid.makeRefFromString(car.archetypeRef)
                if (!(car.rmTypeName == fillerId.rmClass || ctx.refModel.typeConformsTo(fillerId.rmClass, car.rmTypeName)))
                    ctx.addError("VARXTV", car.path, car.archetypeRef, car.rmTypeName)
            }
        }
    }

    private fun validateTerminology(ctx: AmmValidationContext) {
        validateTerminologyCodeFormats(ctx)
        validateTerminologyLanguages(ctx)
        validateTerminologyBindings(ctx)
        validateTerminologyValueSets(ctx)
    }

    /** Check syntax of codes in terminology. */
    private fun validateTerminologyCodeFormats(ctx: AmmValidationContext) {
        val terminology = ctx.archDiffChild.terminology
        terminology.termDefinitions.values.forEach { termsForLang ->
            termsForLang.keys.forEach { code ->
                if (!Adl2TermCodeTools.isValidCode(code))
                    ctx.addError("VATCV", code, ANY_CODE_REGEX_PATTERN)
                else if (Adl2TermCodeTools.specialisationDepthFromCode(code) != terminology.specialisationDepth)
                    ctx.addError("VTSD", code)
            }
        }
    }

    /** Are all id-codes, value codes and value-set codes found in all languages? */
    private fun validateTerminologyLanguages(ctx: AmmValidationContext) {
        val terminology = ctx.archDiffChild.terminology
        terminology.languagesAvailable.forEach { lang ->
            (terminology.idCodes + terminology.valueCodes + terminology.valueSetCodes).forEach { code ->
                if (!terminology.hasTermDefinition(lang, code))
                    ctx.addError("VTLC", code, lang)
            }
        }
    }

    /**
     * Are all term bindings valid, i.e. for atomic bindings, is every term mentioned in the term
     * definitions; for path bindings, does every path mentioned exist in the archetype or at
     * least the RM of the archetyped class?
     */
    private fun validateTerminologyBindings(ctx: AmmValidationContext) {
        val diff = ctx.archDiffChild
        val terminology = diff.terminology
        terminology.termBindings.values.forEach { bindingsForTerminology ->
            bindingsForTerminology.keys.forEach { bindingKey ->
                val keyIsCode = Adl2TermCodeTools.isValidCode(bindingKey)

                // if it is not a code, it must be a path that is valid in archetype or at least RM for the archetyped class
                if (!keyIsCode && !(hasPathSafely(ctx, bindingKey) || ctx.refModel.hasPropertyPath(diff.definition.rmTypeName, bindingKey))) {
                    ctx.addError("VTTBK", bindingKey)

                // it must be code; check it exists
                } else if (keyIsCode && !(terminology.hasCode(bindingKey) || ctx.isSpecialised && ctx.flatParent.terminology.hasCode(bindingKey))) {
                    ctx.addError("VTTBK", bindingKey)
                }
                // key is valid; checking the binding target (VETDF/WETDF) needs a terminology service - not converted
            }
        }
    }

    /** [org.splashform.aom2.model.archetype.Archetyped.hasPath], treating a string that isn't a parseable path as absent. */
    private fun hasPathSafely(ctx: AmmValidationContext, path: String): Boolean =
        runCatching { ctx.archDiffChild.hasPath(path) }.getOrDefault(false)

    /**
     * Check if all id-, at- and ac-codes found in the definition node tree are in the terminology
     * (including inherited items).
     */
    private fun validateDefinitionCodes(ctx: AmmValidationContext) {
        val diff = ctx.archDiffChild
        val terminology = diff.terminology
        val archDepth = diff.specialisationDepth

        diff.idCodesIndex.forEach { (code, nodes) ->
            val codeSpecDepth = Adl2TermCodeTools.specialisationDepthFromCode(code)
            // since id-codes are only required to be defined in the terminology if they identify
            // nodes under multiply-valued C_ATTRIBUTEs, we have to check their parent C_ATTRIBUTE
            // type to decide. There can be more than one C_OBJECT with the same id-code.
            nodes.forEach { node ->
                if (codeSpecDepth > archDepth) {
                    ctx.addError("VTSD", code)
                } else if (node is CObject) {
                    val parentCa = node.parent
                    // for root node, and all multiple attribute children, id-code has to be in terminology
                    if (node.isRoot || parentCa != null && parentCa.isMultiple) {
                        if (codeSpecDepth < archDepth && !ctx.flatParent.terminology.hasIdCode(code) ||
                            codeSpecDepth == archDepth && !terminology.hasIdCode(code)
                        )
                            ctx.addError("VATID", code, node.path)
                    } else if (parentCa != null && !parentCa.isMultiple) {
                        if (codeSpecDepth < archDepth && !ctx.flatParent.idCodesIndex.containsKey(code))
                            ctx.addError("VTSD", code)
                    }
                }
            }
        }

        // Are all C_TERMINOLOGY_CODE constraints in definition valid? A C_TERMINOLOGY_CODE can only be:
        //  * a single at-code => check if at-code in term definitions
        //  * a single ac-code => check if ac-code in term definitions
        //  * a single ac-code and at-code assumed value pair => both checks above
        diff.valueCodesIndex.forEach { (code, nodes) ->
            // validate local codes for depth & presence in terminology
            val codeSpecDepth = Adl2TermCodeTools.specialisationDepthFromCode(code)
            if (codeSpecDepth > archDepth) {
                ctx.addError("VATCD", code, archDepth)
            } else if (codeSpecDepth < archDepth && !ctx.flatParent.terminology.hasCode(code) ||
                codeSpecDepth == archDepth && !terminology.hasCode(code)
            ) {
                ctx.addError("VATDF", code, nodes.first().path)
            }
        }

        diff.termConstraintsIndex.forEach { (code, ctc) ->
            val codeSpecDepth = Adl2TermCodeTools.specialisationDepthFromCode(code)
            val assumedValue = ctc.assumedValue
            if (codeSpecDepth > archDepth) {
                ctx.addError("VATCD", code, archDepth)
            } else if (codeSpecDepth < archDepth && !ctx.flatParent.terminology.hasValueSetCode(code) ||
                codeSpecDepth == archDepth && !terminology.hasValueSetCode(code)
            ) {
                ctx.addError("VACDF", code, ctc.path)
            } else if (assumedValue != null) {
                val vset = terminology.valueSets[code]
                if (vset != null && !vset.hasMemberCode(assumedValue)) {
                    ctx.addError("VATDA", assumedValue, code, ctc.path)
                }
            }
        }
    }

    /** See if every code in terminology value set definitions is in the terminology. */
    private fun validateTerminologyValueSets(ctx: AmmValidationContext) {
        val terminology = ctx.archDiffChild.terminology
        terminology.valueSets.values.forEach { vset ->
            if (!terminology.hasValueSetCode(vset.id)) {
                ctx.addError("VTVSID", vset.id)
            }
            vset.members.forEach { memberCode ->
                // check if at-code exists
                if (!(terminology.hasValueCode(memberCode) || ctx.isSpecialised && ctx.flatParent.terminology.hasCode(memberCode))) {
                    ctx.addError("VTVSMD", memberCode)

                // check if at-code duplicated
                } else if (vset.members.count { it -> it == memberCode } > 1) {
                    ctx.addError("VTVSUQ", memberCode, vset.id)
                }
            }
        }
    }

    /** Warn about codes found in the terminology that are not referenced anywhere in the archetype definition. */
    private fun reportUnusedTerminologyCodes(ctx: AmmValidationContext) {
        ctx.archDiffChild.terminologyUnusedTermCodes.forEach { code ->
            ctx.addWarning("WOUC", code)
        }
    }
}
