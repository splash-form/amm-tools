package org.splashform.archetypeCompiler

/**
 * States of the compilation state machine of a single compilable artifact (see
 * [org.splashform.archetypeLibrary.ArchLibArchetype.compile]). Converted from the Eiffel
 * `COMPILATION_STATES`; the ADL 1.4 legacy states (`Cs_ready_to_parse_legacy`,
 * `Cs_convert_legacy_failed`) are not converted.
 *
 * [code] keeps the Eiffel numeric values, which are meaningful: all non-negative codes are
 * success/in-progress states, ordered by progress, and comparisons like
 * `state >= VALIDATED_PHASE_1` are used to express "has got at least as far as".
 */
enum class CompilationState(val code: Int, val displayName: String) {

    // ---------------- Non-terminal states ----------------

    UNREAD(0, "Unread"),
    LINEAGE_KNOWN(10, "Lineage known"),
    READY_TO_PARSE(20, "Ready to parse"),
    PARSED(22, "Parsed"),
    READY_TO_VALIDATE(40, "Ready to validate"),
    VALIDATED_PHASE_1(51, "Validated phase 1"),
    VALIDATED_PHASE_2(52, "Validated phase 2"),

    // ---------------- Non-terminal success states ----------------

    VALIDATED_SELF(53, "Validated (self)"),
    VALIDATED_CLOSURE(54, "Validated (closure)"),

    // ---------------- Terminal success states ----------------

    VALIDATED(60, "Validated"),

    // ---------------- Terminal fail states ----------------

    INVALID(-1, "Invalid"),
    LINEAGE_INVALID(-10, "Lineage invalid"),
    SUPPLIER_LOOP(-15, "Supplier loop"),
    PARSE_FAILED(-20, "Parse failed"),
    SUPPLIERS_INVALID(-30, "Suppliers invalid"),
    VALIDATE_FAILED(-40, "Validate failed");

    // ---------------- Status Report ----------------

    /**
     * True if nothing more can be done in the current compilation run (external events, e.g.
     * editing the source, can revert the artifact to another state).
     */
    val isTerminal: Boolean
        get() = this == VALIDATED || code < 0

    val isFailed: Boolean
        get() = code < 0

    /** True if this state has got at least as far as [other] (only meaningful between non-failed states). */
    fun atLeast(other: CompilationState): Boolean = code >= other.code

    companion object {
        /** States in which an artifact descriptor can be post-creation or editing. */
        val INITIAL_STATES: Set<CompilationState> = setOf(LINEAGE_KNOWN, READY_TO_PARSE, READY_TO_VALIDATE, VALIDATED)
    }
}
