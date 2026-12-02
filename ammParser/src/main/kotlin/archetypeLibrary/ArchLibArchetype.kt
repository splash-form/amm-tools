package org.splashform.archetypeLibrary

import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.aom2.model.archetype.Archetype
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.constraint.CIterator
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.serialiser.ArchetypeAdl2Serialiser
import org.splashform.aom2.persistence.AomForm
import org.splashform.aom2.persistence.AomFormat
import org.splashform.aom2.persistence.ArchetypeDtoSerialiser
import org.splashform.aom2.persistence.SourceInfoDto
import org.splashform.amm2Validator.AmmPhase3Validator
import org.splashform.amm2Validator.AmmValidationContext
import org.splashform.aom2.common.AdlMessages
import org.splashform.amm2Validator.AmmPhase1Validator
import org.splashform.amm2Validator.AmmPhase2Validator
import org.splashform.amm2Flattener.ArchetypeFlattener
import org.splashform.amm2Flattener.DefaultValuePlacer
import org.splashform.amm2Flattener.RmFlattener
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeStatistics.ArchetypeStatisticalAnalyser
import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.bmmModel.definitions.BasicDefinitions
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.grammarUtils.LogLevel
import org.splashform.grammarUtils.Logger
import org.splashform.grammarUtils.logger.CompileStatusReporter
import java.time.Instant

/**
 * Descriptor of an archetype in a library of archetypes. The class provides the compiler
 * functionality on a per-artifact level, via a formal compilation state machine model (see
 * [compile] and [CompilationState]), so that any artifact is in a known state in the process.
 * Converted from the Eiffel `ARCH_LIB_ARCHETYPE`.
 *
 * The Eiffel `ADL_2_ENGINE` (holder of re-entrant parser and validator instances) has no
 * counterpart: parsing is done by the subclass's [parse] (materialisation from the shredded
 * form), and validation calls the stateless validators [AmmPhase1Validator]/[AmmPhase2Validator]
 * directly.
 *
 * Errors and warnings from every phase, from materialisation to final validation, accumulate in
 * this descriptor's own [errors] (the Eiffel original inherits `ANY_VALIDATOR` for this), so
 * they can be inspected at any time, and are logged by [logErrors].
 *
 * Flattening: in the Eiffel original, the flat form is generated lazily, on first access to
 * `flat_archetype` (from phase 3 validation in `validate_flat`); here it is an explicit step of
 * [validateFlat], so [flatArchetype] is available from [CompilationState.VALIDATED_SELF] on.
 *
 * Not converted, or not yet:
 *  - the differential-from-flat generation used by editing (`ARCHETYPE_COMPARATOR`).
 *  - the `rm_flattening_on` application option in [flatArchetypeProcessed] (a GUI setting);
 *    RM flattening is done only if requested by the caller.
 *  - Detection of source changes on disk (`signal_source_edited`, `old_semantic_parent_name`) —
 *    see [org.splashform.archetypeCompiler.ArchetypeLibraryCompiler]'s class doc.
 *  - Editing features (`flat_archetype_editable`, and the `editing_enabled` argument of the
 *    path features) — GUI concerns.
 *  - Of the serialisation features (`serialised_*`), only serialisation to ADL2 is provided
 *    ([serialiseDifferentialAdl2], [serialiseFlatAdl2]).
 *  - `group_name`'s compilation-state suffixes (UI icon keys); [groupName] is just [artefactType].
 *  - `status` (a running text log of the last operation) — subsumed by [errors].
 */
abstract class ArchLibArchetype(library: ArchetypeLibrary) : ArchLibItem(library) {

    // -------------------------------- Identification --------------------------------

    abstract val artefactType: String

    /** Archetype identifier; initially set from the shredded archetype's `id` file. */
    var id: ArchetypeHrid = ArchetypeHrid.makeDefault()

    /**
     * File system path of this artefact's shredded form, i.e. of its `<archetype id root>/vN`
     * directory (for a template overlay, the one inside its owning template's shredded form).
     */
    var sourcePath: String = ""
        protected set

    /**
     * Archetype id ref of the specialisation parent, from the archetype's metadata; this won't
     * usually include full version information on its own (it is resolved to an actual parent
     * archetype in [ArchetypeLibrary.populate]).
     */
    var parentRef: String? = null

    override val name: String
        get() = id.conceptIdVersion

    override val qualifiedName: String
        get() = id.physicalId

    override val groupName: String
        get() = artefactType

    override val hasArtefacts: Boolean = true

    /** Reference model of this archetype. */
    val refModel: BmmModel
        get() = ArchetypeEnv.modelForArchetypeId(id)

    /** Archetype id of the specialisation parent matched in this repository. */
    val parentId: ArchetypeHrid
        get() {
            require(isSpecialised)
            return requireNotNull(specialisationParent).id
        }

    /**
     * Semantic key to find the parent node in the semantic id tree: [ArchetypeHrid.qualifiedRmClass]
     * (e.g. `openEHR-EHR-ENTRY`) for a non-specialised archetype — matching [ArchLibClass]'s
     * package-qualified [ArchLibItem.qualifiedName], so the same archetype attaches under a
     * different [ArchLibClass] node depending on which rm_package ([id]'s own) it declares —
     * or the specialisation parent's ref for a specialised one.
     */
    val semanticParentKey: String
        get() = if (isSpecialised) requireNotNull(parentRef) else id.qualifiedRmClass

    /** Semantic id of the parent node in the semantic id tree. */
    val semanticParentId: String
        get() = if (isSpecialised) requireNotNull(specialisationParent).id.asString() else id.qualifiedRmClass

    // -------------------------------- Relationships --------------------------------

    /**
     * Descriptors of slot fillers or other external references, keyed by archetype id; currently
     * generated only from the [org.splashform.aom2.model.constraint.CArchetypeRoot] index of
     * [differentialArchetype], in [evaluateSuppliers].
     */
    val suppliersIndex: MutableMap<String, ArchLibArchetype> = linkedMapOf()

    /** Ids of archetypes that reference this archetype. */
    val clientsIndex: MutableList<String> = mutableListOf()

    /** Ids of archetypes that have slots that could be filled by this archetype. */
    val slotOwnersIndex: MutableList<String> = mutableListOf()

    /**
     * Ids of archetypes matching the slot definitions of [differentialArchetype], keyed by slot
     * path; computing it also posts this archetype's id to each filler's [slotOwnersIndex].
     */
    val slotFillersIndex: Map<String, Set<String>>
        get() {
            require(compilationState.atLeast(CompilationState.VALIDATED_PHASE_1)) { "compilation_state >= Cs_validated_phase_1" }
            return slotFillersIndexCache ?: computeSlotFillersIndex(safeDifferentialArchetype).also { it -> slotFillersIndexCache = it }
        }

    /** Same as [slotFillersIndex] but for [flatArchetype]. */
    val flatSlotFillersIndex: Map<String, Set<String>>
        get() {
            require(compilationState.atLeast(CompilationState.VALIDATED_PHASE_1)) { "compilation_state >= Cs_validated_phase_1" }
            return flatSlotFillersIndexCache ?: computeSlotFillersIndex(safeFlatArchetype).also { it -> flatSlotFillersIndexCache = it }
        }

    /**
     * Specialisation parent, if this archetype is attached (in the item tree) as a child of its
     * parent archetype rather than a model/package/class node.
     */
    val specialisationParent: ArchLibArchetype?
        get() = parent as? ArchLibArchetype

    /** True if this archetype has [anAncestor] as an ancestor. */
    fun hasAncestorDescriptor(anAncestor: ArchLibArchetype): Boolean =
        specialisationParent?.let { it -> it === anAncestor || it.hasAncestorDescriptor(anAncestor) } == true

    /** True if this archetype has [anArchetypeId] among its ancestors. */
    fun hasAncestor(anArchetypeId: String): Boolean =
        specialisationParent?.let { it -> it.id.physicalId == anArchetypeId || it.hasAncestor(anArchetypeId) } == true

    /** Ids of specialisation parents, nearest first; empty if none. */
    val ancestorIds: List<String>
        get() = ancestors.map { it -> it.id.asString() }

    /** List of specialisation parents, nearest first; empty if none. */
    val ancestors: List<ArchLibArchetype>
        get() {
            val result = mutableListOf<ArchLibArchetype>()
            var csr = specialisationParent
            while (csr != null) {
                result.add(csr)
                csr = csr.specialisationParent
            }
            return result
        }

    /** True if this archetype is a specialisation of another archetype. */
    val isSpecialised: Boolean
        get() = parentRef != null

    /** Does this archetype have any slots? */
    val differentialHasSlots: Boolean
        get() = compilationState.atLeast(CompilationState.VALIDATED_PHASE_1) && safeDifferentialArchetype.slotIndex.isNotEmpty()

    /** Is this archetype used by any other archetypes (i.e. matches any of their slots)? */
    val isSupplier: Boolean
        get() = slotOwnersIndex.isNotEmpty()

    /** True if this archetype or any ancestor has [anArchetypeId] in its suppliers index. */
    fun hasFlatSupplier(anArchetypeId: String): Boolean =
        suppliersIndex.containsKey(anArchetypeId) || specialisationParent?.hasFlatSupplier(anArchetypeId) == true

    private fun addSlotOwner(anArchetypeId: String) {
        slotOwnersIndex.add(anArchetypeId)
    }

    private fun addClient(anArchetypeId: String) {
        clientsIndex.add(anArchetypeId)
    }

    // -------------------------------- Artifacts --------------------------------

    /**
     * Archetype representing the differential structure with respect to the parent archetype;
     * for a non-specialised archetype, it is the same as the flat form, else it is just the
     * differences (like an object-oriented source file for a subclass).
     */
    var differentialArchetype: Archetype? = null
        protected set

    /** Attached form of [differentialArchetype], after parsing. */
    val safeDifferentialArchetype: Archetype
        get() = requireNotNull(differentialArchetype) { "differential archetype of ${id.physicalId} not available" }

    /**
     * Inheritance-flattened form of the archetype, generated by [validateFlat]: available from
     * [CompilationState.VALIDATED_SELF] on (and also if phase 3 validation failed).
     */
    var flatArchetype: AuthoredArchetype? = null
        protected set

    /** Attached form of [flatArchetype], once generated. */
    val safeFlatArchetype: AuthoredArchetype
        get() = requireNotNull(flatArchetype) { "flat archetype of ${id.physicalId} not available" }

    // -------------------------------- Compilation --------------------------------

    /** Current compilation state, obeying the state machine described in [compile]. */
    var compilationState: CompilationState = CompilationState.UNREAD
        protected set

    /** Errors and warnings accumulated from all phases of the last compilation. */
    var errors: CompileStatusReporter = CompileStatusReporter(id.physicalId)
        private set

    /** Time the last compile attempt was made. */
    var lastCompileAttemptTimestamp: Instant = Instant.EPOCH
        private set

    val readyToValidate: Boolean
        get() = compilationState == CompilationState.READY_TO_VALIDATE

    /** Has a compile been attempted in this session? */
    val compileAttempted: Boolean
        get() = lastCompileAttemptTimestamp != Instant.EPOCH

    /**
     * True if the archetype has been compiled and is available in memory. This is useful for
     * specialised archetypes, because the parent must be compiled (up the lineage) before the
     * current one can be.
     */
    val isValid: Boolean
        get() = compilationState == CompilationState.VALIDATED

    /** True if at least the state of the differential being validated was reached. */
    val isValidDifferential: Boolean
        get() = compilationState.atLeast(CompilationState.VALIDATED_PHASE_2)

    /** Is this archetype out of date with respect to parents or suppliers? */
    val isOutOfDate: Boolean
        get() = isSpecialised && specialisationParent?.let { it -> it.lastCompileAttemptTimestamp > lastCompileAttemptTimestamp } == true ||
            suppliersIndex.values.any { it -> it.lastCompileAttemptTimestamp > lastCompileAttemptTimestamp }

    val isInTerminalCompilationState: Boolean
        get() = compilationState.isTerminal

    /**
     * Perform as many steps of the compilation process as possible, by repeatedly executing the
     * action for the current [compilationState] (see [compileAction]) until there is none, or an
     * action ends the current compile phase. May be called repeatedly by
     * [org.splashform.archetypeCompiler.ArchetypeLibraryCompiler], as it does initial parsing
     * here, finds dependencies, compiles them, comes back here, etc.
     *
     * The state machine:
     *  - first phase, up to [CompilationState.VALIDATED_SELF]: [initialise] -> [evaluateLineage]
     *    (specialised only) -> [parse] -> [evaluateSuppliers] -> [validate] -> [validateFlat];
     *  - then wait for [signalSuppliersCompiled] to be called (by the library compiler, once all
     *    suppliers have been compiled);
     *  - second phase, from [CompilationState.VALIDATED_CLOSURE]: [validateComplete].
     *
     * Any exception thrown by an action is caught, recorded as an error, and puts the archetype
     * in the [CompilationState.INVALID] state (the Eiffel original's `rescue`/`retry`).
     */
    fun compile() {
        compileFinished = false
        try {
            while (!compileFinished) {
                val action = compileAction(compilationState)
                if (action != null) action() else compileFinished = true
            }
        } catch (e: Exception) {
            signalException()
            addError("compile_exception", id.physicalId, e.toString())
            Logger.debug { e.stackTraceToString() }
        }
        lastCompileAttemptTimestamp = Instant.now()
    }

    /** If the archetype has gone out of date due to parents or suppliers being recompiled more recently, set state accordingly. */
    fun checkCompilationCurrency() {
        if (isOutOfDate) {
            compilationState = CompilationState.UNREAD
            initialise()
        }
    }

    /** Signal a rebuild from scratch; this rebuilds from the existing source. */
    fun signalFromScratch() {
        differentialArchetype = null
        clearCache()
        lastCompileAttemptTimestamp = Instant.EPOCH
        compilationState = CompilationState.UNREAD
        reset()
    }

    /**
     * Advance compilation state once all suppliers have been compiled:
     *  - all suppliers valid: -> [CompilationState.VALIDATED_CLOSURE]
     *  - any supplier failed: -> [CompilationState.SUPPLIERS_INVALID]
     */
    fun signalSuppliersCompiled() {
        require(compilationState.atLeast(CompilationState.VALIDATED_SELF)) { "compilation_state >= Cs_validated_self" }
        val failedSupplier = suppliersIndex.values.firstOrNull { it -> !it.compilationState.atLeast(CompilationState.VALIDATED_SELF) }
        if (failedSupplier == null)
            compilationState = CompilationState.VALIDATED_CLOSURE
        else {
            compilationState = CompilationState.SUPPLIERS_INVALID
            addError("compile_e2", failedSupplier.id.physicalId)
            errors.mergeFrom(failedSupplier.errors)
        }
    }

    /** Signal an exception caught during compilation; set the archetype to an invalid state. */
    fun signalException() {
        compilationState = CompilationState.INVALID
        differentialArchetype = null
        clearCache()
    }

    /**
     * Log the accumulated errors and warnings of [level] not logged yet, to the logger of the
     * library ([ArchetypeLibrary.logger]), headed by a line identifying this archetype. Does
     * nothing if there are none.
     */
    fun logErrors(level: LogLevel = library.reportingLevel) {
        val header = "========== ${id.physicalId}: ${compilationState.displayName} " +
            "(${errors.errorCount} error(s), ${errors.warningCount} warning(s)) =========="

        errors.logAll(level, header, library.logger)
    }

    // -------------------------------- Compilation (state machine actions) --------------------------------

    /**
     * Action to perform in [state], or null if no further progress can be made from it in this
     * compile phase. Converted from the Eiffel `compile_actions` table; subclasses may override.
     */
    protected open fun compileAction(state: CompilationState): (() -> Unit)? = when (state) {
        // first phase up till validated flat
        CompilationState.UNREAD             -> ::initialise
        CompilationState.LINEAGE_KNOWN      -> ::evaluateLineage
        CompilationState.READY_TO_PARSE     -> ::parse
        CompilationState.PARSED             -> ::evaluateSuppliers
        CompilationState.READY_TO_VALIDATE  -> ::validate
        CompilationState.VALIDATED_PHASE_2  -> ::validateFlat
        CompilationState.VALIDATED_SELF     -> ::endCompilePhase

        // wait for signalSuppliersCompiled to be called

        // second phase to completion
        CompilationState.VALIDATED_CLOSURE  -> ::validateComplete
        CompilationState.VALIDATED          -> ::endCompilePhase
        else -> null
    }

    /** True if this archetype has a source form, i.e. can be parsed (as opposed to having been created in memory). */
    protected abstract val hasSource: Boolean

    /** Set compilation state at creation, or if editing occurs. */
    protected fun initialise() {
        require(compilationState == CompilationState.UNREAD) { "compilation_state = Cs_unread" }

        reset()
        if (hasSource)
            compilationState = if (isSpecialised) CompilationState.LINEAGE_KNOWN else CompilationState.READY_TO_PARSE
        else if (differentialArchetype != null)
            // newly created in memory
            compilationState = CompilationState.VALIDATED
    }

    /**
     * Set compilation state according to inheritance lineage:
     *  - parent valid: [CompilationState.LINEAGE_KNOWN] -> [CompilationState.READY_TO_PARSE]
     *  - otherwise: [CompilationState.LINEAGE_KNOWN] -> [CompilationState.LINEAGE_INVALID]
     */
    protected fun evaluateLineage() {
        require(compilationState == CompilationState.LINEAGE_KNOWN && isSpecialised) { "Initial_state" }

        if (specialisationParent?.isValid == true) {
            compilationState = CompilationState.READY_TO_PARSE
        } else {
            compilationState = CompilationState.LINEAGE_INVALID
            addError("compile_e1", specialisationParent?.id?.physicalId ?: parentRef)
        }
    }

    /**
     * Parse the archetype, in differential form, into [differentialArchetype], including
     * post-parse processing. Compilation state changes:
     *  - parse succeeded: [CompilationState.READY_TO_PARSE] -> [CompilationState.PARSED]
     *  - parse failed: [CompilationState.READY_TO_PARSE] -> [CompilationState.PARSE_FAILED]
     */
    protected abstract fun parse()

    /**
     * Determine the suppliers of this archetype (archetypes it references via `use_archetype`
     * nodes), and check for supplier loops. Compilation state changes:
     *  - no supplier loop: [CompilationState.PARSED] -> [CompilationState.READY_TO_VALIDATE]
     *  - a supplier has the current archetype as an ancestor: [CompilationState.PARSED] -> [CompilationState.SUPPLIER_LOOP]
     */
    protected fun evaluateSuppliers() {
        require(compilationState == CompilationState.PARSED) { "Initial_state" }

        // determine the suppliers list for ongoing compilation; exclude the current archetype to
        // avoid an infinite recursion
        suppliersIndex.clear()
        safeDifferentialArchetype.suppliersIndex.keys.forEach { archetypeRef ->
            val suppArch = library.archetypeMatchingRef(archetypeRef)
            if (suppArch != null && !suppArch.id.physicalId.equals(id.physicalId, ignoreCase = true)) {
                suppliersIndex[suppArch.id.physicalId] = suppArch
                suppArch.addClient(id.physicalId)
            }
        }

        compilationState = CompilationState.READY_TO_VALIDATE

        // determine if any of the current archetype's suppliers has the current archetype as an ancestor
        suppliersIndex.values.forEach { suppArch ->
            if (suppArch.hasAncestorDescriptor(this)) {
                compilationState = CompilationState.SUPPLIER_LOOP
                addError("VINH", suppArch.id.physicalId)
            }
        }
    }

    /**
     * Perform phase 1 and phase 2 validation on [differentialArchetype]. Compilation state changes:
     *  - validation succeeded: [CompilationState.READY_TO_VALIDATE] -> [CompilationState.VALIDATED_PHASE_2]
     *  - validation failed: [CompilationState.READY_TO_VALIDATE] -> [CompilationState.VALIDATE_FAILED]
     *
     * A specialised archetype is validated against its parent's [flatArchetype], which exists,
     * since [evaluateLineage] only lets compilation proceed if the parent is valid.
     */
    protected fun validate() {
        val diffArch = safeDifferentialArchetype
        val flatParent = if (isSpecialised) requireNotNull(specialisationParent).safeFlatArchetype else null

        if (id.physicalId != diffArch.archetypeId.physicalId) {
            // this is a serious error, because it means that the archetype and its descriptor are
            // out of sync, due to some uncontrolled modification on the archetype
            addError("validate_e3", id.physicalId, diffArch.archetypeId.physicalId)
            compilationState = CompilationState.VALIDATE_FAILED

        } else {
            // phase 1: validate archetype stand-alone
            val phase1Ctx = AmmValidationContext(diffArch, flatParent, refModel, library, errors, artefactType, PHASE_1_CONTEXT)
            AmmPhase1Validator.validate(phase1Ctx)

            if (phase1Ctx.passed) {
                compilationState = CompilationState.VALIDATED_PHASE_1

                // phase 2: validate archetype against RM and flat parent
                val flatParentSlotFillersIndex = if (isSpecialised) requireNotNull(specialisationParent).flatSlotFillersIndex else emptyMap()
                val phase2Ctx = AmmValidationContext(diffArch, flatParent, refModel, library, errors, artefactType, PHASE_2_CONTEXT)
                AmmPhase2Validator.validate(phase2Ctx, flatParentSlotFillersIndex)

                if (phase2Ctx.passed) {
                    compilationState = CompilationState.VALIDATED_PHASE_2
                    diffArch.isValid = true
                } else
                    compilationState = CompilationState.VALIDATE_FAILED
            } else
                compilationState = CompilationState.VALIDATE_FAILED
        }
    }

    /**
     * Generate the flat form of the archetype ([flatten]), and perform phase 3 validation on it.
     * Compilation state changes:
     *  - validation succeeded: [CompilationState.VALIDATED_PHASE_2] -> [CompilationState.VALIDATED_SELF]
     *  - validation failed: [CompilationState.VALIDATED_PHASE_2] -> [CompilationState.VALIDATE_FAILED]
     */
    protected fun validateFlat() {
        require(compilationState == CompilationState.VALIDATED_PHASE_2) { "compilation_state = Cs_validated_phase_2" }
        flatten()

        // phase 3: validate flattened archetype
        val flatParent = if (isSpecialised) requireNotNull(specialisationParent).safeFlatArchetype else null
        val phase3Ctx = AmmValidationContext(
            safeDifferentialArchetype, flatParent,
            refModel, library, errors, artefactType,
            PHASE_3_CONTEXT
        )
        AmmPhase3Validator.validate(phase3Ctx, safeFlatArchetype)
        compilationState = if (phase3Ctx.passed) CompilationState.VALIDATED_SELF else CompilationState.VALIDATE_FAILED
    }

    /**
     * Perform validation with closure, i.e. with respect to suppliers. Compilation state changes:
     *  - validation succeeded: [CompilationState.VALIDATED_CLOSURE] -> [CompilationState.VALIDATED]
     *  - validation failed: [CompilationState.VALIDATED_CLOSURE] -> [CompilationState.VALIDATE_FAILED]
     *
     * Nothing to check for archetypes; templates add phase 4 validation (see [ArchLibTemplate]).
     */
    protected open fun validateComplete() {
        require(compilationState == CompilationState.VALIDATED_CLOSURE) { "compilation_state = Cs_validated_closure" }
        compilationState = CompilationState.VALIDATED
    }

    /**
     * Call this when a phase of compilation is completed, usually when some other external
     * action has to be done before the next phase can be entered.
     */
    protected fun endCompilePhase() {
        compileFinished = true
    }

    // -------------------------------- Flattening --------------------------------

    /**
     * (Re)generate [flatArchetype]: for a specialised archetype, by flattening
     * [differentialArchetype] onto the parent's flat form, else as a copy of
     * [differentialArchetype]; then expand proxy objects and value sets in it, and put the default
     * values pinned at paths on the objects there ([DefaultValuePlacer]).
     */
    private fun flatten() {
        require(compilationState.atLeast(CompilationState.VALIDATED_PHASE_2)) { "compilation_state >= Cs_validated_phase_2" }
        val diffArch = checkNotNull(differentialArchetype) { "differential archetype of ${id.physicalId} not available" }
        val flattenedArch = if (isSpecialised) {
            ArchetypeFlattener.flatten(requireNotNull(specialisationParent).safeFlatArchetype, diffArch, refModel)
        } else {
            // only an authored archetype can be non-specialised (template overlays never are)
            checkNotNull(diffArch as? AuthoredArchetype) { "non-specialised archetype ${id.physicalId} is not an authored archetype" }.deepCopy().also { it ->
                it.setGeneratedFlat()
                it.isValid = true
            }
        }

        expandCProxyObjects(flattenedArch)
        expandTerminologyConstraintValueSets(flattenedArch)
        DefaultValuePlacer.place(flattenedArch)

        flatArchetype = flattenedArch
        flatSlotFillersIndexCache = null
    }

    /**
     * A copy of [flatArchetype], post-processed as requested: if [includeRm], with RM
     * multiplicities overlaid on it (see [RmFlattener]).
     */
    fun flatArchetypeProcessed(includeRm: Boolean): AuthoredArchetype {
        require(compilationState.atLeast(CompilationState.VALIDATED_PHASE_2)) { "compilation_state >= Cs_validated_phase_2" }
        val result = safeFlatArchetype.deepCopy()
        if (includeRm)
            RmFlattener.flatten(result, refModel)
        return result
    }

    /**
     * Expand all proxy objects (`use_node` references) in [flatArch], replacing each with a copy
     * of its target object, carrying the proxy's node id if the target is a sibling, or its id is
     * already that of another object of the proxy's attribute, and the proxy's occurrences, if set.
     */
    private fun expandCProxyObjects(flatArch: Archetype) {
        flatArch.useNodeIndex.forEach { (targetPath, proxies) ->
            proxies.forEach { proxy ->
                val cObj = flatArch.objectAtPath(targetPath).deepCopy()

                // override the target object's node_id in the copy with the node id of the proxy
                // node, if the reference points to a sibling of the proxy object, or (not in the
                // Eiffel original) the proxy's attribute already has an object with the target's id
                val proxyAttr = requireNotNull(proxy.parent)
                if (proxy.hasSiblingTarget || proxyAttr.children.any { it -> it !== proxy && it.nodeId == cObj.nodeId }) {
                    cObj.setRootNodeId(proxy.nodeId)
                }

                // override occurrences of the ref target object with the proxy occurrences, if set
                proxy.occurrences?.let { it -> cObj.setOccurrences(it.deepCopy()) }
                proxyAttr.replaceChildById(cObj, proxy.nodeId)
            }
        }
        flatArch.rebuild()
    }

    /**
     * Set the value set terms of each terminology constraint in [flatArch] that refers to a value
     * set (ac-code), from the terminology. The Eiffel original does this via
     * `term_constraints_index`, which holds only one constraint node per ac-code, missing any
     * other node with the same ac-code (as created e.g. by [expandCProxyObjects]); here every
     * such node is done.
     */
    private fun expandTerminologyConstraintValueSets(flatArch: Archetype) {
        CIterator(flatArch.definition).doAllOnEntry { node, _ ->
            if (node is CTerminologyCode && node.isConstraintValueSet) {
                flatArch.terminology.valueSets[node.constraint]?.let { vs -> node.setValueSetTerms(vs.members) }
            }
        }
    }

    // -------------------------------- Paths --------------------------------
    //
    // Each of these works on the differential archetype if differentialView, else on the flat
    // archetype (or for a template, the OPT; see selectArchetype). The Eiffel originals' editing_enabled
    // argument (selecting flat_archetype_editable) is not converted.

    /** All paths of the selected archetype, except those of primitive leaf nodes (see [Archetype.allPaths]). */
    fun allPaths(differentialView: Boolean): List<String> =
        selectArchetype(differentialView).allPaths

    /**
     * Paths of the objects of the selected archetype whose RM type conforms to the archetype
     * data value parent class of the RM (e.g. `DATA_VALUE`), or to `Any` if the RM has none.
     */
    fun dataValuePaths(differentialView: Boolean): List<String> =
        selectArchetype(differentialView).pathsMatchingRmType(rmTypeMatcher(refModel.ammProfile?.archetypeDataValueParentClass))

    /**
     * Paths of the objects of the selected archetype whose RM type conforms to the archetype
     * parent class of the RM (e.g. `LOCATABLE`), or to `Any` if the RM has none.
     */
    fun locatablePaths(differentialView: Boolean): List<String> =
        selectArchetype(differentialView).pathsMatchingRmType(locatableTypeMatcher())

    /** As [locatablePaths], but the path map, i.e. with the node at each path. */
    fun locatablePathMap(differentialView: Boolean): Map<String, ArchetypeConstraint> =
        selectArchetype(differentialView).pathMapMatchingRmType(locatableTypeMatcher())

    /** Paths of the selected archetype to primitive leaf values (see [Archetype.primitivePaths]). */
    fun primitivePaths(differentialView: Boolean): List<String> =
        selectArchetype(differentialView).primitivePaths

    /**
     * Interface tags in [language] of [allPaths], with the segments separated by [delimiter],
     * keyed by path (see [Archetype.interfaceTags]).
     */
    fun interfacePaths(differentialView: Boolean, language: String, delimiter: String): Map<String, String> =
        selectArchetype(differentialView).allInterfaceTags(language, delimiter)

    /**
     * Descriptions in [language] of the paths of [locatablePaths], with the segments separated
     * by [delimiter], keyed by path (see [Archetype.interfaceDescriptions]).
     */
    fun locatableDescriptions(differentialView: Boolean, language: String, delimiter: String): Map<String, String> =
        selectArchetype(differentialView).locatableDescriptions(language, delimiter, locatableTypeMatcher())

    /** The differential archetype if [differentialView], else the flat archetype. */
    protected open fun selectArchetype(differentialView: Boolean): Archetype =
        if (differentialView) safeDifferentialArchetype else safeFlatArchetype

    /** Matcher of RM types conforming to the archetype parent class of [refModel]. */
    private fun locatableTypeMatcher(): (String) -> Boolean =
        rmTypeMatcher(refModel.ammProfile?.archetypeParentClass)

    /** Matcher of RM types conforming to [className] in [refModel], or to `Any` if [className] is null or empty. */
    private fun rmTypeMatcher(className: String?): (String) -> Boolean {
        val model = refModel
        val conformanceClassName = className?.takeIf { it -> it.isNotEmpty() } ?: BasicDefinitions.ANY_TYPE_NAME
        return { rmTypeName -> model.typeConformsTo(rmTypeName, conformanceClassName) }
    }

    // -------------------------------- Statistics --------------------------------

    /**
     * Statistical analyser of the last call to [generateStatistics]; null if statistics have
     * not been generated.
     */
    var statisticalAnalyser: ArchetypeStatisticalAnalyser? = null
        private set

    /** Generate statistics of the differential (if [inDifferentialMode]) or flat archetype. */
    fun generateStatistics(inDifferentialMode: Boolean) {
        require(isValid) { "is_valid" }
        val tgtArch = selectArchetype(inDifferentialMode)
        val flatParent = specialisationParent?.safeFlatArchetype
        statisticalAnalyser = ArchetypeStatisticalAnalyser(tgtArch, flatParent, refModel).also { it -> it.analyse() }
    }

    // -------------------------------- Serialisation --------------------------------

    /**
     * The differential (i.e. source) form of the archetype, serialised to ADL2; [lang] is the
     * language of any linguistic elements in the output, by default the original language.
     */
    open fun serialiseDifferentialAdl2(lang: String? = null): String {
        val diffArch = safeDifferentialArchetype
        return ArchetypeAdl2Serialiser().serialise(diffArch, lang ?: diffArch.originalLanguage)
    }

    /**
     * The flat form of the archetype, serialised to ADL2, with RM multiplicities included if
     * [includeRm]; [lang] as for [serialiseDifferentialAdl2].
     */
    open fun serialiseFlatAdl2(lang: String? = null, includeRm: Boolean = false): String {
        val flatArch = flatArchetypeProcessed(includeRm)
        return ArchetypeAdl2Serialiser().serialise(flatArch, lang ?: flatArch.originalLanguage)
    }

    /**
     * The archetype in [form], serialised in [format] by [ArchetypeDtoSerialiser], for fast
     * materialisation: the source form is the differential archetype, the flat form the flat
     * archetype, in each case with the overlays of a template in the same form. The OPT form is
     * only available for templates (see [ArchLibTemplate]), and only it can include RM
     * multiplicities ([includeRm]); in the other forms, RM overlaying is done after
     * materialisation if needed.
     */
    open fun serialiseDto(form: AomForm, format: AomFormat, includeRm: Boolean = false): ByteArray {
        require(!includeRm) { "RM multiplicities can only be included in the OPT form" }
        val archetype = when (form) {
            AomForm.SRC -> safeDifferentialArchetype
            AomForm.FLAT -> safeFlatArchetype
            AomForm.OPT -> throw IllegalArgumentException("OPT form not available for ${id.physicalId}, which is not a template")
        }
        return ArchetypeDtoSerialiser.serialise(
            archetype, form, format, overlayArchetypes(form), rmId = refModel.modelId, source = dtoSourceInfo(archetype)
        )
    }

    /** The overlays to be serialised with this archetype in [form]: none, except for a template. */
    protected open fun overlayArchetypes(form: AomForm): List<Archetype> = emptyList()

    /** Source information for the serialised form of [archetype]. */
    protected fun dtoSourceInfo(archetype: Archetype): SourceInfoDto? =
        (archetype as? AuthoredArchetype)?.buildUid?.let { it -> SourceInfoDto(buildUid = it) }

    // -------------------------------- Implementation --------------------------------

    private var compileFinished: Boolean = false

    private var slotFillersIndexCache: Map<String, Set<String>>? = null

    private var flatSlotFillersIndexCache: Map<String, Set<String>>? = null

    @Suppress("NOTHING_TO_INLINE")
    protected inline fun addError(code: String, vararg args: Any?) {
        errors.reportError(artefactType, COMPILE_CONTEXT, 0, AdlMessages.message(code, *args))
    }

    @Suppress("NOTHING_TO_INLINE")
    protected inline fun addWarning(code: String, vararg args: Any?) {
        errors.reportWarning(artefactType, COMPILE_CONTEXT, 0, AdlMessages.message(code, *args))
    }

    /** Reset errors before a new compilation. */
    private fun reset() {
        errors = CompileStatusReporter(id.physicalId)
    }

    protected open fun clearCache() {
        flatArchetype = null
        slotFillersIndexCache = null
        flatSlotFillersIndexCache = null
    }

    /**
     * Generate a table of slot fillers for [anArchetype]; if it is the differential, also post
     * this archetype's id to each filler's [slotOwnersIndex].
     */
    private fun computeSlotFillersIndex(anArchetype: Archetype): Map<String, Set<String>> {
        val result = linkedMapOf<String, MutableSet<String>>()
        anArchetype.slotIndex.forEach { slot ->
            val slotFillerIds = library.slotFillers(slot, id)
            result.getOrPut(slot.path) { linkedSetOf() }.addAll(slotFillerIds)

            // if it's the differential, post the results in the reverse indexes
            if (anArchetype.isDifferential) {
                slotFillerIds.forEach { fillerId ->
                    val filler = library.archetypeWithId(fillerId)
                    if (id.physicalId !in filler.slotOwnersIndex) {
                        filler.addSlotOwner(id.physicalId)
                    }
                }
            }
        }
        return result
    }

    companion object {
        /** Labels under which errors are grouped in [errors], for the compiler itself and each validation phase. */
        const val COMPILE_CONTEXT: String = "compile"
        const val PHASE_1_CONTEXT: String = "validation phase 1"
        const val PHASE_2_CONTEXT: String = "validation phase 2"
        const val PHASE_3_CONTEXT: String = "validation phase 3"
        const val PHASE_4_CONTEXT: String = "validation phase 4"
    }
}
