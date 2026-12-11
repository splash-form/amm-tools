package org.splashform.aom2.model.archetype

import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.terminology.ArchetypeTerminology

/**
 * Source template overlay: a specialised archetype defined within a [Template], that has no
 * authoring parts (language, description) of its own; its original language is that of its
 * owning template. Converted from the Eiffel `TEMPLATE_OVERLAY`.
 */
class TemplateOverlay private constructor(
    archetypeId: ArchetypeHrid,
    definition: CComplexObject,
    terminology: ArchetypeTerminology
) : Archetyped(archetypeId, definition, terminology) {

    companion object {
        /** Make from all possible items, typically obtained by parsing. */
        fun makeAll(
            archetypeId: ArchetypeHrid,
            parentArchetypeId: String?,
            definition: CComplexObject,
            rules: List<Assertion>?,
            terminology: ArchetypeTerminology
        ): TemplateOverlay {
            require(rules == null || rules.isNotEmpty()) { "Invariants_valid" }
            return TemplateOverlay(archetypeId, definition, terminology).also { it ->
                it.parentArchetypeId = parentArchetypeId
                it.rules = rules?.toMutableList()
            }
        }
    }

    /** The original language of the overlay: that of its terminology, which is that of its owning template. */
    val originalLanguage: String
        get() = terminology.originalLanguage

    // ---------------- Duplication ----------------

    override fun deepCopy(): TemplateOverlay =
        TemplateOverlay(ArchetypeHrid.makeFromString(archetypeId.physicalId), definition.deepCopy(),
            terminology.deepCopy()).also { it -> copyStateTo(it) }
}
