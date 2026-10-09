package org.splashform.ammModel.aom2.model.archetype

/**
 * Basic archetype definitions: syntax element constants and a few small lookup tables used
 * across the AOM model classes.
 *
 * Trimmed from the Eiffel `ARCHETYPE_DEFINITIONS` (377 lines, itself inheriting
 * `BASIC_DEFINITIONS` and `RESOURCE_DEFINITIONS` from EOMF). Not converted:
 *  - File/syntax-type constants and `export_formats`/`report_formats`/CSV quoting — these
 *    depend on `ODIN_DEFINITIONS`, which this toolchain doesn't convert (serialisation/
 *    publishing concern, not core model).
 *  - ADL-version constants/regexes (`Adl_versions`, `Latest_adl_version`, etc.) — depend on
 *    `OPENEHR_VERSION`, and are about tooling compatibility, not archetype structure.
 *  - `artefact_types_table`/`artefact_types`/`artefact_type_from_class` — maps class names like
 *    `AUTHORED_ARCHETYPE` to artefact-type strings; meaningless without the template classes
 *    (`TEMPLATE`, `TEMPLATE_OVERLAY`, `OPERATIONAL_TEMPLATE`), which are out of scope (see the
 *    `Archetype`/`AuthoredArchetype` class docs).
 *  - `Adl_tag_remove_characters`/`Adl_tag_underscore_characters`/`Adl_tag_character_replacements`
 *    — used only by `Archetype`'s interface-tag generation, also not converted (UI/codegen
 *    reporting, not core structure).
 *  - `c_primitive_subtype_creator_agents` — a factory map from AOM class name to a "make a
 *    default instance" closure; this belongs with the (not yet converted) `C_PRIMITIVE_FACTORY`
 *    rather than here, to avoid a archetype→primitive package dependency for a single table.
 *    [PRIMITIVE_SUBTYPES] below (the plain name↔name mapping, with no such dependency) is kept.
 *
 * `Any_type_name`/`None_type_name` are, in the Eiffel original, inherited from EOMF's
 * `BASIC_DEFINITIONS` (not from `ARCHETYPE_DEFINITIONS` itself) via that inheritance chain; they
 * are included directly here since `BASIC_DEFINITIONS` itself isn't converted.
 */
object AmmDefinitions {

    // -------- Inherited from BASIC_DEFINITIONS --------

    /** Type name used when a constraint's type is unconstrained (any value of the declared RM type allowed). */
    const val ANY_TYPE_NAME: String = "Any"

    const val NONE_TYPE_NAME: String = "None"

    // -------- Syntax Elements --------

    /** The '*' marker for "any value allowed" in parsed ADL input. */
    const val ARCHETYPE_ANY_CONSTRAINT: String = "*"

    /** The 'closed' marker on an archetype slot. */
    const val ARCHETYPE_SLOT_CLOSED: String = "closed"

    /** Delimiter between a class name and a qualifying closure name, e.g. "EHR-ENTRY". */
    const val QUALIFIED_NAME_DELIMITER: Char = '-'

    const val GENERATED_FLAG_STRING: String = "generated"

    const val ADL_VERSION_STRING: String = "adl_version"

    const val UNKNOWN_VALUE: String = "(Unknown)"

    // -------- Primitive type mapping --------

    /**
     * AOM constraint class name (e.g. "C_INTEGER") keyed by the reference-model primitive type
     * name(s) it constrains (both the plain name, e.g. "DATE", and the ISO8601 qualified name,
     * e.g. "ISO8601_DATE", map to the same AOM class).
     */
    val PRIMITIVE_SUBTYPES: Map<String, String> = mapOf(
        "INTEGER" to "C_INTEGER",
        "REAL" to "C_REAL",
        "BOOLEAN" to "C_BOOLEAN",
        "STRING" to "C_STRING",
        "TERMINOLOGY_CODE" to "C_TERMINOLOGY_CODE",
        "DATE" to "C_DATE",
        "TIME" to "C_TIME",
        "DATE_TIME" to "C_DATE_TIME",
        "DURATION" to "C_DURATION",
        "ISO8601_DATE" to "C_DATE",
        "ISO8601_TIME" to "C_TIME",
        "ISO8601_DATE_TIME" to "C_DATE_TIME",
        "ISO8601_DURATION" to "C_DURATION"
    )

    // -------- Occurrences --------

    /** The full set of commonly-used occurrences values (0..0, 0..1, 1..1, 0..*, 1..*), keyed by their string form. */
    val OCCURRENCES_DEFAULTS: Map<String, MultiplicityInterval> = listOf(
        MultiplicityInterval.makeOptional(),
        MultiplicityInterval.makeMandatory(),
        MultiplicityInterval.makeProhibited(),
        MultiplicityInterval.makeUpperUnbounded(0),
        MultiplicityInterval.makeUpperUnbounded(1)
    ).associateBy { it.asString() }
}
