package org.splashform.archetypeLibrary

import org.splashform.amm2Materializer.ArchetypeMaterializer
import org.splashform.amm2Validator.AmmPostParseProcessor
import org.splashform.aom2.common.AmmDefinitions
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.archetype.TemplateOverlay
import org.splashform.archetypeCompiler.CompilationState

/**
 * Descriptor of a template overlay in the archetype library: a specialised archetype defined
 * within, and owned by, a template ([template]). Its differential form is a [TemplateOverlay],
 * and its flat form an authored archetype, like that of its specialisation parent. Converted from
 * the Eiffel `ARCH_LIB_TEMPLATE_OVERLAY`.
 *
 * [path] is the path of the directory template_id/vN/overlays/overlay_id/vN
 *
 * Not converted: `make_new` and `commit` (editing), and the file-management features.
 */
class ArchLibTemplateOverlay(
    library: ArchetypeLibrary,
    path: String,
    id: ArchetypeHrid,
    template: ArchLibTemplate
) : ArchLibArchetype(library) {

    init {
        require(path.isNotEmpty())
        this.id = id
        this.sourcePath = path
        this.parentRef = ArchLibAuthoredArchetype.readParentRef(path)
    }

    override val artefactType: String
        get() = AmmDefinitions.ARTEFACT_TYPE_TEMPLATE_OVERLAY

    /** Owning template. */
    val template: ArchLibTemplate = template

    val materializer: ArchetypeMaterializer = ArchetypeMaterializer(artefactType, path)

    /** Original language, obtained from the owning template; null if it can't be determined. */
    val originalLanguage: String?
        get() = template.originalLanguage

    // ---------------- Compilation ----------------

    override val hasSource: Boolean = true

    /**
     * Materialise the overlay from its shredded form into [differentialArchetyped], then perform
     * post-parse processing on it. All errors go to [errors].
     */
    override fun parse() {
        require(compilationState == CompilationState.READY_TO_PARSE) { "Initial_state" }

        clearCache()
        val lang = originalLanguage
        val diffArch = if (lang != null)
            materializer.materializeOverlay(errors, lang)
        else {
            addError("materialise_e1", ArchetypeMaterializer.LANGUAGE_FILE, "no original language found in owning template ${template.id.physicalId}")
            null
        }

        if (diffArch != null) {
            differentialArchetyped = diffArch
            compilationState = CompilationState.PARSED

            // perform post-parse object structure finalisation
            AmmPostParseProcessor.execute(diffArch, refModel)
        } else
            compilationState = CompilationState.PARSE_FAILED
    }
}
