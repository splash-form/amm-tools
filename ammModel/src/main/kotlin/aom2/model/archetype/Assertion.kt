package org.splashform.aom2.model.archetype

/**
 * Placeholder for an archetype assertion (used for archetype-level invariants in
 * [org.splashform.aom2.model.archetype.Archetyped.rules], and for slot include/exclude expressions in
 * [org.splashform.aom2.model.constraint.ArchetypeSlot]).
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

    /**
     * The regex of an archetype-id constraint of the form `archetype_id/value matches {/regex/}`
     * (the only assertion form used in slot includes/excludes), without its delimiting slashes;
     * null if this assertion isn't of that form. Stands in for the Eiffel
     * `ASSERTION.regex_constraint`, pending the EL expression model.
     */
    val regexConstraint: String?
        get() = SLOT_REGEX_MATCHER.find(sourceText)?.groupValues?.get(1)

    /** True if this is a regex constraint that matches any value, i.e. [MATCH_ANY_REGEX]. */
    val matchesAny: Boolean
        get() = regexConstraint == MATCH_ANY_REGEX

    fun asString(): String = sourceText

    companion object {
        const val MATCH_ANY_REGEX: String = ".*"
        private val SLOT_REGEX_MATCHER = Regex("""matches\s*\{\s*/(.*)/\s*}""")
    }

    override fun toString(): String = asString()
}
