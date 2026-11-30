package org.splashform.aom2.common

/**
 * Symbol codes and other definitions for serialisation to ADL2 syntax. The `SYM_XXX` codes are
 * the keys of the symbol tables of the ADL2 serialisers, which map them to their literal forms
 * ([CADL_SYMBOLS], [ADL_SYMBOLS]); they correspond to the token names of the Eiffel
 * `CADL_2_TOKENS` and `ADL_2_TOKENS`, and the tables to the Eiffel
 * `NATIVE_CADL_SERIALISATION_PROFILE` and `NATIVE_ADL_SERIALISATION_PROFILE`.
 */
object Adl2SyntaxDefinitions {

    // ---------------- cADL symbols ----------------

    const val SYM_MATCHES: Int = 1
    const val SYM_OCCURRENCES: Int = 2
    const val SYM_EXISTENCE: Int = 3
    const val SYM_CARDINALITY: Int = 4
    const val SYM_USE_NODE: Int = 5
    const val SYM_ALLOW_ARCHETYPE: Int = 6
    const val SYM_USE_ARCHETYPE: Int = 7
    const val SYM_CLOSED: Int = 8
    const val SYM_INCLUDE: Int = 9
    const val SYM_EXCLUDE: Int = 10
    const val SYM_BEFORE: Int = 11
    const val SYM_AFTER: Int = 12
    const val SYM_START_CBLOCK: Int = 13
    const val SYM_END_CBLOCK: Int = 14
    const val SYM_ANY: Int = 15

    // ---------------- ADL symbols ----------------

    const val SYM_ARCHETYPE: Int = 50
    const val SYM_TEMPLATE: Int = 51
    const val SYM_TEMPLATE_OVERLAY: Int = 52
    const val SYM_OPERATIONAL_TEMPLATE: Int = 53
    const val SYM_ADL_VERSION: Int = 54
    const val SYM_RM_RELEASE: Int = 55
    const val SYM_IS_CONTROLLED: Int = 56
    const val SYM_IS_GENERATED: Int = 57
    const val SYM_UID: Int = 58
    const val SYM_BUILD_UID: Int = 59
    const val SYM_SPECIALIZE: Int = 60
    const val SYM_CONCEPT: Int = 61
    const val SYM_LANGUAGE: Int = 62
    const val SYM_DESCRIPTION: Int = 63
    const val SYM_DEFINITION: Int = 64
    const val SYM_RULES: Int = 65
    const val SYM_TERMINOLOGY: Int = 66
    const val SYM_ANNOTATIONS: Int = 67
    const val SYM_COMPONENT_TERMINOLOGIES: Int = 68
    const val SYM_RM_OVERLAY: Int = 69

    /** Literal forms of the cADL symbols. */
    val CADL_SYMBOLS: Map<Int, String> = mapOf(
        SYM_MATCHES to "matches",
        SYM_OCCURRENCES to "occurrences",
        SYM_EXISTENCE to "existence",
        SYM_CARDINALITY to "cardinality",
        SYM_USE_NODE to "use_node",
        SYM_ALLOW_ARCHETYPE to "allow_archetype",
        SYM_USE_ARCHETYPE to "use_archetype",
        SYM_CLOSED to "closed",
        SYM_INCLUDE to "include",
        SYM_EXCLUDE to "exclude",
        SYM_BEFORE to "before",
        SYM_AFTER to "after",
        SYM_START_CBLOCK to "{",
        SYM_END_CBLOCK to "}",
        SYM_ANY to "*"
    )

    /** Literal forms of the ADL (i.e. outer, non-cADL) symbols. */
    val ADL_SYMBOLS: Map<Int, String> = mapOf(
        SYM_ARCHETYPE to "archetype",
        SYM_TEMPLATE to "template",
        SYM_TEMPLATE_OVERLAY to "template_overlay",
        SYM_OPERATIONAL_TEMPLATE to "operational_template",
        SYM_ADL_VERSION to "adl_version",
        SYM_RM_RELEASE to "rm_release",
        SYM_IS_CONTROLLED to "controlled",
        SYM_IS_GENERATED to "generated",
        SYM_UID to "uid",
        SYM_BUILD_UID to "build_uid",
        SYM_SPECIALIZE to "specialize",
        SYM_CONCEPT to "concept",
        SYM_LANGUAGE to "language",
        SYM_DESCRIPTION to "description",
        SYM_DEFINITION to "definition",
        SYM_RULES to "rules",
        SYM_TERMINOLOGY to "terminology",
        SYM_ANNOTATIONS to "annotations",
        SYM_COMPONENT_TERMINOLOGIES to "component_terminologies",
        SYM_RM_OVERLAY to "rm_overlay"
    )

    // ---------------- Other definitions ----------------

    /** ADL version output in generated (flat, operational) artefacts. */
    const val LATEST_ADL_VERSION: String = "2.3.0"

    /** Divider line output before each template overlay in the source form of a template. */
    const val SOURCE_TEMPLATE_OVERLAY_DIVIDER: String = "-------------------------------------------------------------\n"

    /** Left delimiter of a tuple of primitive constraints in an attribute tuple. */
    const val TUPLE_LEFT_DELIMITER: Char = '['

    /** Right delimiter of a tuple of primitive constraints in an attribute tuple. */
    const val TUPLE_RIGHT_DELIMITER: Char = ']'
}
