package org.splashform.ammModel.aom2.model.archetype

/**
 * Placeholder for an archetype assertion (used for archetype-level invariants in
 * [org.splashform.ammModel.aom2.model.archetype.Archetype.rules], and for slot include/exclude expressions in
 * [org.splashform.ammModel.aom2.model.constraint.ArchetypeSlot]).
 *
 * The real Eiffel `ASSERTION` wraps a parsed EL `EXPRESSION` tree (see the `assertion/` and EL
 * expression classes). That expression model is intentionally not converted in this pass — it
 * will be replaced by a proper EL-based implementation. Until then, this holds only the raw
 * assertion source text, which is enough to represent an already-parsed archetype in memory
 * without losing information, but does not support any expression evaluation.
 */
class Assertion(sourceText: String, tag: String? = null) {

    init {
        require(tag == null || tag.isNotEmpty()) { "Tag_valid" }
    }

    val sourceText: String = sourceText

    /** Tag name of this assertion, if any. */
    val tag: String? = tag

    fun asString(): String = sourceText

    override fun toString(): String = asString()
}
