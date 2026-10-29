package org.splashform.archetypeCompiler

import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.ammUtils.objectGraph.OgPath

/**
 * Analyser of archetype paths with respect to specialisation levels: computes the form of a path
 * as it would exist in an ancestor archetype at a given specialisation level, and whether it
 * could exist there at all. Converted from the Eiffel `ARCHETYPE_PATH_ANALYSER`.
 *
 * Instances are cheap, immutable wrappers around one path; create one per path analysed.
 */
class ArchetypePathAnalyser private constructor(target: OgPath) {

    companion object {
        fun make(path: OgPath): ArchetypePathAnalyser = ArchetypePathAnalyser(path)

        fun makeFromString(path: String): ArchetypePathAnalyser = ArchetypePathAnalyser(OgPath(path))
    }

    // ---------------- Access ----------------

    /** The path being analysed. */
    val target: OgPath = target

    /** The deepest specialisation level of this path, determined from the depth of its object codes. */
    val level: Int = target
        .filter { it -> Adl2TermCodeTools.isValidCode(it.objectId) }
        .maxOfOrNull { it -> Adl2TermCodeTools.specialisationDepthFromCode(it.objectId) } ?: 0

    // ---------------- Conversion ----------------

    /**
     * The form of this path at specialisation level [aLevel]; only applicable if the path can
     * actually exist at that level, which cannot be the case if there are any '0's in any path
     * node id at the requested level.
     */
    fun pathAtLevel(aLevel: Int): String {
        require(aLevel >= 0 && !isPhantomPathAtLevel(aLevel)) { "valid_level" }
        return if (aLevel >= level) {
            target.asString()
        } else {
            val result = OgPath(target)
            target.forEachIndexed { idx, item ->
                if (Adl2TermCodeTools.isValidCode(item.objectId) && Adl2TermCodeTools.specialisationDepthFromCode(item.objectId) > aLevel) {
                    result.itemAt(idx).objectId = Adl2TermCodeTools.codeAtLevel(item.objectId, aLevel)
                }
            }
            result.asString()
        }
    }

    // ---------------- Status Report ----------------

    /**
     * True if this path corresponds to a node that does not exist at level [aLevel], i.e. if it
     * contains any object id whose parent ends in a '0', e.g. `.../items[id0.0.9]` returns True
     * for [aLevel] = 1, because `id0.0.9` is a new node, only introduced at level 2.
     */
    fun isPhantomPathAtLevel(aLevel: Int): Boolean {
        require(aLevel >= 0) { "Level_valid" }
        // as in the Eiffel original, go backwards: only the last node should ever be phantom
        // (a phantom node's children are necessarily phantom too)
        return target.toList().asReversed().any { item ->
            Adl2TermCodeTools.isValidCode(item.objectId) &&
                aLevel <= Adl2TermCodeTools.specialisationDepthFromCode(item.objectId) &&
                !Adl2TermCodeTools.codeExistsAtLevel(item.objectId, aLevel)
        }
    }

    /**
     * True if this path is of the form for referencing an archetyped structure, i.e. contains at
     * least one archetype node code. If it has none, it is a pure RM path.
     */
    val isArchetypePath: Boolean
        get() = target.any { it -> it.isAddressable }
}
