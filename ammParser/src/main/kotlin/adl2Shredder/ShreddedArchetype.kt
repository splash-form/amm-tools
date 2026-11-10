package org.splashform.adl2Shredder

import kotlinx.serialization.json.JsonElement
import org.splashform.aom2.model.archetype.ArchetypeHrid

/**
 * In-memory holder for one archetype's (or template's, or template overlay's) content, built
 * incrementally by [Adl2ShredderListener] while walking the ADL2 parse tree, then written out by
 * [ShreddedArchetypeWriter]. A plain mutable class rather than a data class, since it's assembled
 * piece by piece rather than constructed in one go.
 *
 * [artefactType] is one of the `AmmDefinitions.ARTEFACT_TYPE_*` keywords.
 */
class ShreddedArchetype(artefactType: String) {
    val artefactType: String = artefactType

    var archetypeId: ArchetypeHrid? = null
    var specialise: String? = null

    /** Header metadata items, keyed by their ADL name (e.g. "adl_version", "uid"); a bare flag maps to `true`. */
    val metadata: MutableMap<String, JsonElement> = mutableMapOf()

    /** Raw cADL2 text of the `definition` section — kept as source text, not converted to JSON. */
    var definitionText: String = ""

    /** Raw EL/BEL text of the `rules` section, if present — also kept as source text. */
    var rulesText: String? = null

    var language: JsonElement? = null
    var description: JsonElement? = null
    var terminology: JsonElement? = null
    var annotations: JsonElement? = null
    var rmOverlay: JsonElement? = null
    var componentTerminologies: JsonElement? = null

    /**
     * For an ADL 1.4-coded artefact converted to ADL 2 coding, its codes, from the ADL 2 code to
     * the ADL 1.4 code (see [adl14Coding.Adl14CodeConverter.codeMap]); else null.
     */
    var adl14CodeMap: Map<String, String>? = null

    /** Overlays of a template, in source order; always empty for other artefact types. */
    val overlays: MutableList<ShreddedArchetype> = mutableListOf()

    /** True if this artefact and all its [overlays] have an archetype id. */
    val isValid: Boolean
        get() = archetypeId != null && overlays.all { it -> it.isValid }
}
