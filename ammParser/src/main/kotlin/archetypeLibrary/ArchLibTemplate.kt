package org.splashform.archetypeLibrary

import org.splashform.aom2.model.archetype.OptFilter
import org.splashform.amm2Flattener.OperationalTemplateBuilder
import org.splashform.amm2Validator.AmmPhase4Validator
import org.splashform.amm2Validator.AmmValidationContext
import org.splashform.aom2.common.Adl2SyntaxDefinitions
import org.splashform.aom2.common.AmmDefinitions
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.archetype.OperationalTemplate
import org.splashform.aom2.model.archetype.Template
import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.persistence.AomForm
import org.splashform.aom2.persistence.AomFormat
import org.splashform.aom2.persistence.ArchetypeDtoSerialiser
import org.splashform.aom2.serialiser.ArchetypeAdl2Serialiser
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.grammarUtils.logger.CompileStatusReporter

/**
 * Descriptor of a template in the archetype library: an authored archetype descriptor whose
 * differential and flat forms are [Template]s, which also has the descriptors of its overlays
 * ([overlays]), and from which an [OperationalTemplate] can be generated ([opt]). Converted from
 * the Eiffel `ARCH_LIB_TEMPLATE`.
 *
 * [path] is the path of the directory template_id/vN
 *
 * The overlays are found and added to the library when the library is populated from the
 * shredded file area (see [ArchetypeLibraryFileSource]), rather than when the template is parsed,
 * as in the Eiffel original (where the overlay texts are part of the template's source file).
 *
 * Not converted:
 *  - `clear_overlays` on `signal_from_scratch` (removal of the overlay descriptors from the
 *    library, since the Eiffel original re-creates them on each parse), and the resetting of the
 *    overlays in `validator_reset` — here the overlay descriptors have the same lifetime as the
 *    template's, and are recompiled like any other library archetype.
 *  - `select_archetype`/`select_flattened_archetype` (GUI), and the file-management features
 *    (`save_opt_as`); serialisation is to ADL2 only ([serialiseDifferentialAdl2],
 *    [serialiseOptAdl2]).
 */
class ArchLibTemplate(
    library: ArchetypeLibrary,
    path: String,
    id: ArchetypeHrid
) : ArchLibAuthoredArchetype(library, path, id) {

    override val artefactType: String
        get() = AmmDefinitions.ARTEFACT_TYPE_TEMPLATE

    // -------------------------------- Artefacts --------------------------------

    /** Descriptors of the overlays of this template. */
    val overlays: MutableList<ArchLibTemplateOverlay> = mutableListOf()

    /** Inheritance-flattened form of the template. */
    val flatTemplate: Template
        get() = checkNotNull(safeFlatArchetype as? Template) { "flat archetype of template ${id.physicalId} is not a template" }

    /** The operational template generated from [flatTemplate] (cached). */
    val opt: OperationalTemplate
        get() {
            require(compilationState == CompilationState.VALIDATED) { "compilation_state = Cs_validated" }
            return operationalTemplateCache ?: templateCompiled(false).also { it -> operationalTemplateCache = it }
        }

    /** As for [opt], with RM multiplicities included (not cached). */
    val optWithRm: OperationalTemplate
        get() {
            require(compilationState == CompilationState.VALIDATED) { "compilation_state = Cs_validated" }
            return templateCompiled(true)
        }

    /**
     * Original language of the template: from the differential template, if it has been parsed,
     * else from its shredded `language.json`; null if that can't be read. Used for the
     * terminologies of the overlays, which have no language of their own.
     */
    val originalLanguage: String?
        get() = differentialArchetyped?.terminology?.originalLanguage ?: materializer.readOriginalLanguage(CompileStatusReporter(id.physicalId))

    fun addOverlay(overlayDescriptor: ArchLibTemplateOverlay) {
        overlays.add(overlayDescriptor)
    }

    // -------------------------------- Compilation --------------------------------

    /**
     * Perform phase 4 validation of the flat template, i.e. with respect to its fillers.
     * Compilation state changes:
     *  - validation succeeded: [CompilationState.VALIDATED_CLOSURE] -> [CompilationState.VALIDATED]
     *  - validation failed: [CompilationState.VALIDATED_CLOSURE] -> [CompilationState.VALIDATE_FAILED]
     */
    override fun validateComplete() {
        require(compilationState == CompilationState.VALIDATED_CLOSURE) { "compilation_state = Cs_validated_closure" }
        val flatParent = specialisationParent?.safeFlatArchetype
        val phase4Ctx = AmmValidationContext(
            safeDifferentialArchetyped, flatParent, refModel, library,
            errors, artefactType, PHASE_4_CONTEXT
        )
        AmmPhase4Validator.validate(phase4Ctx, flatTemplate)
        compilationState = if (phase4Ctx.passed) CompilationState.VALIDATED else CompilationState.VALIDATE_FAILED
    }

    // -------------------------------- Flattening --------------------------------

    /** Expand the flat template, by substitution of all references with their structures. */
    private fun templateCompiled(includeRm: Boolean): OperationalTemplate {
        val flatTpl = checkNotNull(flatArchetypeProcessed(includeRm) as? Template) { "flat archetype of template ${id.physicalId} is not a template" }
        return OperationalTemplateBuilder.createOpt(flatTpl, includeRm, library)
    }

    private var operationalTemplateCache: OperationalTemplate? = null

    override fun clearCache() {
        super.clearCache()
        operationalTemplateCache = null
    }

    // -------------------------------- Paths --------------------------------

    /** The differential template if [differentialView], else the operational template. */
    override fun selectArchetype(differentialView: Boolean): Archetyped =
        if (differentialView) safeDifferentialArchetyped else opt

    // -------------------------------- Serialisation --------------------------------

    /**
     * The source form of the template, serialised to ADL2: the differential template, followed
     * by its overlays, each preceded by a divider line.
     */
    override fun serialiseDifferentialAdl2(lang: String?): String = buildString {
        append(super.serialiseDifferentialAdl2(lang))
        overlays.forEach { overlay ->
            append(Adl2SyntaxDefinitions.SOURCE_TEMPLATE_OVERLAY_DIVIDER)
            append(overlay.serialiseDifferentialAdl2(null))
        }
    }

    /**
     * The flat form of the template, serialised to ADL2: the flat template, followed by the flat
     * forms of its overlays, each preceded by a divider line and serialised as a template overlay
     * (see [ArchetypeAdl2Serialiser.serialiseAsOverlay]), as for [serialiseDifferentialAdl2]. RM
     * multiplicities are included in all of them if [includeRm].
     */
    override fun serialiseFlatAdl2(lang: String?, includeRm: Boolean): String = buildString {
        val flatTpl = flatArchetypeProcessed(includeRm)
        val tplLang = lang ?: flatTpl.originalLanguage
        val serialiser = ArchetypeAdl2Serialiser()
        append(serialiser.serialise(flatTpl, tplLang))
        overlays.forEach { overlay ->
            append(Adl2SyntaxDefinitions.SOURCE_TEMPLATE_OVERLAY_DIVIDER)
            append(serialiser.serialiseAsOverlay(overlay.flatArchetypeProcessed(includeRm), tplLang))
        }
    }

    /**
     * The operational template, with RM multiplicities included if [includeRm], reduced by
     * [filter] if given (a copy: [opt] and [optWithRm] are not changed).
     */
    fun optFiltered(includeRm: Boolean = false, filter: OptFilter? = null): OperationalTemplate {
        val optArch = if (includeRm) optWithRm else opt
        return filter?.let { it -> optArch.filtered(it) } ?: optArch
    }

    /**
     * The operational template, serialised to ADL2, with RM multiplicities included if
     * [includeRm], reduced by [filter] if given; [lang] is the language of any linguistic elements
     * in the output, if the OPT has it, else its default language.
     */
    fun serialiseOptAdl2(lang: String? = null, includeRm: Boolean = false, filter: OptFilter? = null): String {
        val optArch = optFiltered(includeRm, filter)
        return ArchetypeAdl2Serialiser().serialise(optArch, lang?.takeIf { it -> it in optArch.languagesAvailable } ?: optArch.defaultLanguage)
    }

    /** The operational template serialised to [format], as for [serialiseDto], reduced by [filter] if given. */
    fun serialiseOptDto(format: AomFormat, includeRm: Boolean = false, filter: OptFilter? = null): ByteArray {
        val optArch = optFiltered(includeRm, filter)
        return ArchetypeDtoSerialiser.serialise(
            optArch, AomForm.OPT, format, rmIncluded = includeRm, rmId = refModel.modelId, source = dtoSourceInfo(optArch)
        )
    }

    /**
     * As for [ArchLibArchetype.serialiseDto], plus the OPT form: the operational template, with
     * RM multiplicities included if [includeRm], since an OPT is an output artefact for external
     * users.
     */
    override fun serialiseDto(form: AomForm, format: AomFormat, includeRm: Boolean): ByteArray =
        if (form == AomForm.OPT)
            serialiseOptDto(format, includeRm)
        else
            super.serialiseDto(form, format, includeRm)

    /** The overlays of this template, in [form] (differential or flat). */
    override fun overlayArchetypes(form: AomForm): List<Archetyped> =
        overlays.map { it -> if (form == AomForm.SRC) it.safeDifferentialArchetyped else it.safeFlatArchetype }

}
