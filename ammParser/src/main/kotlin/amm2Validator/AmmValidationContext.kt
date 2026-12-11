package org.splashform.amm2Validator

import org.splashform.aom2.common.AdlMessages
import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.common.AmmDefinitions
import org.splashform.aom2.model.archetype.MultiplicityInterval
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.archetypeLibrary.ArchetypeLibrary
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.bmmModel.modelAccess.AmmProfile
import org.splashform.grammarUtils.logger.CompileStatusReporter
import org.splashform.grammarUtils.model.MultiplicityInterval as BmmMultiplicityInterval

/**
 * Per-call state of one AMM validation pass over one archetype: the archetype being validated,
 * its flat parent (if specialised), the reference model and AMM profile, the archetype library
 * (for supplier and slot-filler lookups), and the error accumulator of the archetype's library
 * descriptor. Converted from the Eiffel `AOM_VALIDATOR` (plus the reporting side of
 * `ANY_VALIDATOR`).
 *
 * The validators themselves ([AmmPhase1Validator], [AmmPhase2Validator]) are stateless objects
 * that take one of these per call — the Kotlin replacement for the Eiffel pattern of re-entrant
 * validator instances owned by the `once` `ADL_2_ENGINE` and re-`initialise`d per archetype.
 *
 * Errors go straight into [reporter] (never thrown — the accumulate-and-continue model of
 * `ANY_VALIDATOR`); [passed] is True if no errors were added since this context was created,
 * which is what each validator checks between its steps.
 */
class AmmValidationContext(
    archDiffChild: Archetyped,
    archFlatParent: Archetyped?,
    refModel: BmmModel,
    library: ArchetypeLibrary,
    reporter: CompileStatusReporter,
    sourceArtefactMetatype: String,
    sourceContextPath: String
) {

    // ---------------- Access ----------------

    /** Differential archetype being validated. */
    val archDiffChild: Archetyped = archDiffChild

    /** Flat version of the parent archetype, if [archDiffChild] is specialised. */
    val archFlatParent: Archetyped? = archFlatParent

    val refModel: BmmModel = refModel

    val ammProfile: AmmProfile? = refModel.ammProfile

    val library: ArchetypeLibrary = library

    val reporter: CompileStatusReporter = reporter

    val sourceArtefactMetatype: String = sourceArtefactMetatype

    /** Label under which this pass's errors are grouped in [reporter]. */
    val sourceContextPath: String = sourceContextPath

    /** Flat parent; requires [archDiffChild] to be specialised, and the flat parent to have been supplied. */
    val flatParent: Archetyped
        get() = requireNotNull(archFlatParent) { "flat parent required for specialised archetype ${archDiffChild.archetypeId}" }

    val isSpecialised: Boolean
        get() = archDiffChild.isSpecialised

    // ---------------- Status Report ----------------

    private val initialErrorCount: Int = reporter.errorCount

    /** True if no errors have been reported since this context was created. */
    val passed: Boolean
        get() = reporter.errorCount == initialErrorCount

    // ---------------- Reporting ----------------

    // inline, so that the reporter records the validator routine as the call site, not this class
    @Suppress("NOTHING_TO_INLINE")
    inline fun addError(code: String, vararg args: Any?) {
        reporter.reportError(sourceArtefactMetatype, sourceContextPath, 0, AdlMessages.message(code, *args))
    }

    @Suppress("NOTHING_TO_INLINE")
    inline fun addWarning(code: String, vararg args: Any?) {
        reporter.reportWarning(sourceArtefactMetatype, sourceContextPath, 0, AdlMessages.message(code, *args))
    }

    // ---------------- AMM profile ----------------

    // The profile's substitution table is keyed by the Eiffel AOM type names (`DATE`, `DURATION`,
    // ...), whereas AMM primitive types here are named `Date`, `Duration`, ... (see
    // AmmDefinitions.PRIMITIVE_AOM_CONSTRAINED_TYPES), so both the name as given and its upper-case
    // form are tried.

    /** True if there is any type substitution for [anAmmType]. */
    fun hasAnyTypeSubstitution(anAmmType: String): Boolean =
        ammProfile?.let { it -> it.hasAnyTypeSubstitution(anAmmType) || it.hasAnyTypeSubstitution(anAmmType.uppercase()) } == true

    /** True if there is a type substitution of [anAmmType] for [anRmType]. */
    fun hasTypeSubstitution(anAmmType: String, anRmType: String): Boolean =
        ammProfile?.let { it -> it.hasTypeSubstitution(anAmmType, anRmType) || it.hasTypeSubstitution(anAmmType.uppercase(), anRmType) } == true

    /**
     * True if RM primitive type [anRmType] is constrained by AMM primitive constrainer [cpo]'s
     * class, according to the built-in mapping ([AmmDefinitions.PRIMITIVE_AOM_CONSTRAINER_TYPES])
     * as overridden by the profile's `rm_primitive_type_equivalences`. Stands in for the Eiffel
     * `AOM_PROFILE.has_rm_aom_primitive_type_mapping` (see [AmmProfile]'s class doc for why that
     * merged table doesn't live in the profile here).
     */
    fun hasRmAmmTypeMapping(anRmType: String, cpo: CPrimitiveObject): Boolean {
        // the profile's keys may differ in case from the RM's type names (e.g. `ISO8601_DATE` vs `Iso8601_date`)
        val equivalentType = ammProfile?.rmPrimitiveTypeEquivalences?.entries
            ?.firstOrNull { it -> it.key.equals(anRmType, ignoreCase = true) }?.value ?: anRmType
        val constrainerType = AmmDefinitions.PRIMITIVE_AOM_CONSTRAINER_TYPES[equivalentType]
            ?: RM_PRIMITIVE_ALIASES[equivalentType]
        return constrainerType == cpo::class.simpleName
    }

    /**
     * True if the profile's `aom_rm_type_mappings` maps AMM type [anRmType] (e.g. `Terminology_code`,
     * used as an RM property type) to [aNodeType] (e.g. `CODE_PHRASE`), i.e. a node of [aNodeType]
     * is the mapped form of a constraint on [anRmType] (see [AmmPostParseProcessor]).
     */
    fun isAmmMappedType(anRmType: String, aNodeType: String): Boolean =
        ammProfile?.aomRmTypeMappings?.entries?.any { it ->
            it.key.equals(anRmType, ignoreCase = true) && it.value.targetClassName == aNodeType
        } == true

    // ---------------- Slots ----------------

    /**
     * Test an archetype ref against a slot spec (it might pass, even if no archetypes matching
     * the slot were found).
     *
     * Note: in the Eiffel original, the excludes branch loops `until excludes.off or not Result`
     * with `Result` still at its initial False, so the loop body never runs and the branch always
     * returns False — i.e. no filler could ever match an excludes-only slot. This converts the
     * evidently-intended behaviour instead: the ref matches if it is recognised by none of the
     * excludes.
     */
    fun archetypeRefMatchesSlot(aRef: String, aSlot: ArchetypeSlot): Boolean {
        require(aRef.isNotEmpty()) { "Archetype_ref_valid" }
        val includes = aSlot.includes
        val excludes = aSlot.excludes
        return when {
            includes.isNotEmpty() && !includes.first().matchesAny && excludes.isNotEmpty() ->
                includes.any { it -> it.regexConstraint?.let { regex -> regexRecognises(regex, aRef) } == true }

            excludes.isNotEmpty() && !excludes.first().matchesAny && includes.isEmpty() ->
                excludes.all { it -> it.regexConstraint?.let { regex -> !regexRecognises(regex, aRef) } ?: true }

            else -> true
        }
    }

    // ---------------- Multiplicity ----------------

    /**
     * Object multiplicity of RM property [aPropPath] of [aTypeName], in the AMM interval type
     * that the constraint model's occurrences computations ([org.splashform.aom2.model.constraint.CObject.effectiveOccurrences]
     * etc.) take.
     */
    fun rmPropertyObjectMultiplicity(aTypeName: String, aPropPath: String): MultiplicityInterval =
        toAmmInterval(refModel.propertyObjectMultiplicity(aTypeName, aPropPath))

    companion object {
        /**
         * Validation strictness. In non-strict mode (the Eiffel default), some redundant
         * constraints (e.g. existence or cardinality identical to the RM) are warned about and
         * removed, rather than treated as errors.
         */
        const val VALIDATION_STRICT: Boolean = false

        /** RM primitive type names (after profile equivalences) used by openEHR but not by the built-in AMM mapping. */
        private val RM_PRIMITIVE_ALIASES: Map<String, String> = mapOf("Real" to "CReal")

        /** Full-string, case-insensitive regex recognition, as the Eiffel PCRE `recognizes`. */
        private fun regexRecognises(regex: String, value: String): Boolean =
            runCatching { Regex(regex, RegexOption.IGNORE_CASE).matches(value) }.getOrDefault(false)

        fun toAmmInterval(bmmInterval: BmmMultiplicityInterval): MultiplicityInterval =
            if (bmmInterval.upperUnbounded)
                MultiplicityInterval.makeUpperUnbounded(bmmInterval.lower ?: 0)
            else
                MultiplicityInterval(bmmInterval.lower ?: 0, bmmInterval.upper ?: 0)

        fun toBmmInterval(ammInterval: MultiplicityInterval): BmmMultiplicityInterval =
            if (ammInterval.upperUnbounded)
                BmmMultiplicityInterval.makeUpperUnbounded(ammInterval.lower)
            else
                BmmMultiplicityInterval.makeBounded(ammInterval.lower, ammInterval.upper)
    }
}
