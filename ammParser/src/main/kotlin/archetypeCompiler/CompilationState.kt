package org.splashform.archetypeCompiler

/**
 * Compilation state of a single compilable artefact. Converted from the Eiffel
 * `COMPILATION_STATES`. Not yet referenced by anything in [ArchLibArchetype][org.splashform.archetypeLibrary.ArchLibArchetype]
 * — it has no `compilationState` field, since the ADL2 parser/compiler it would need doesn't
 * exist yet (see that class's own doc comment). Converted ahead of time so [ArchetypeLibraryCompiler]'s
 * state-machine shape (which does reference these names, in comments) has something concrete to
 * refer to once that integration happens.
 */
enum class CompilationState(val code: Int, val displayName: String, val isTerminal: Boolean) {
    // Non-terminal states
    UNREAD(0, "Unread", isTerminal = false),
    LINEAGE_KNOWN(10, "Lineage known", isTerminal = false),
    READY_TO_PARSE(20, "Ready to parse", isTerminal = false),
    READY_TO_PARSE_LEGACY(21, "Ready to parse (legacy .adl archetype)", isTerminal = false),
    PARSED(22, "Parsed", isTerminal = false),
    READY_TO_VALIDATE(40, "Ready to validate", isTerminal = false),
    VALIDATED_PHASE_1(51, "Validated phase 1", isTerminal = false),
    VALIDATED_PHASE_2(52, "Validated phase 2", isTerminal = false),

    // Non-terminal success states
    VALIDATED_SELF(53, "Validated (self)", isTerminal = false),
    VALIDATED_CLOSURE(54, "Validated (closure)", isTerminal = false),

    // Terminal success state
    VALIDATED(60, "Validated", isTerminal = true),

    // Terminal fail states
    INVALID(-1, "Invalid", isTerminal = true),
    LINEAGE_INVALID(-10, "Lineage invalid", isTerminal = true),
    SUPPLIER_LOOP(-15, "Supplier loop", isTerminal = true),
    PARSE_FAILED(-20, "Parse failed", isTerminal = true),
    CONVERT_LEGACY_FAILED(-21, "Convert legacy .adl failed", isTerminal = true),
    SUPPLIERS_INVALID(-30, "Suppliers invalid", isTerminal = true),
    VALIDATE_FAILED(-40, "Validate failed", isTerminal = true);

    companion object {
        /** States in which an archetype descriptor can be post-creation or editing. */
        val INITIAL_STATES: Set<CompilationState> = setOf(
            LINEAGE_KNOWN, READY_TO_PARSE, READY_TO_PARSE_LEGACY, READY_TO_VALIDATE, VALIDATED
        )
    }
}
