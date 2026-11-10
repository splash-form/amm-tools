package org.splashform.aom2.common

import org.splashform.aom2.model.archetype.MultiplicityInterval
import org.splashform.aom2.model.primitive.CBoolean
import org.splashform.aom2.model.primitive.CDate
import org.splashform.aom2.model.primitive.CDateTime
import org.splashform.aom2.model.primitive.CDuration
import org.splashform.aom2.model.primitive.CInteger
import org.splashform.aom2.model.primitive.CReal
import org.splashform.aom2.model.primitive.CString
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.model.primitive.CTime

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
 *  - `artefact_types_table`/`artefact_type_from_class` — maps formal AOM class names like
 *    `AUTHORED_ARCHETYPE` to the [ARTEFACT_TYPES] strings via reflection; not needed since this
 *    toolchain's own classes just state their artefact type directly rather than inferring it
 *    from a class name.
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

    // -------- Syntax Elements --------

    const val ADL_COMMENT_MARKER: String = "--"

    /** The '*' marker for "any value allowed" in parsed ADL input. */
    const val ARCHETYPE_ANY_CONSTRAINT: String = "*"

    /** The 'closed' marker on an archetype slot. */
    const val ARCHETYPE_SLOT_CLOSED: String = "closed"

    /** Delimiter between a class name and a qualifying closure name, e.g. "EHR-ENTRY". */
    const val QUALIFIED_NAME_DELIMITER: Char = '-'

    const val GENERATED_FLAG_STRING: String = "generated"

    const val ADL_VERSION_STRING: String = "adl_version"

    const val UNKNOWN_VALUE: String = "(Unknown)"

    // -------- Interface tags (generated from paths) --------

    /**
     * Characters replaced by a delimiter (e.g. '_') in the strings used to generate API tags from
     * paths; so are all whitespace characters.
     */
    const val ADL_TAG_DELIMITER_CHARACTERS: String = "-:;,.()[]{}/\\|\u2013\u2014"

    /**
     * Characters replaced by the given words, between delimiters, in the strings used to generate
     * API tags from paths, e.g. "Age ≥ 60" becomes "Age_ge_60".
     */
    val ADL_TAG_CHARACTER_REPLACEMENTS: Map<Char, String> = mapOf(
        '%' to "percent",
        '=' to "equals",
        '+' to "plus",
        '<' to "lt",
        '>' to "gt",
        '\u2264' to "le",          // ≤
        '\u2265' to "ge",          // ≥
        '\u2260' to "ne",          // ≠
        '\u00B1' to "plusminus",   // ±
        '\u00D7' to "times",       // ×
        '&' to "and",
        '@' to "at",
        '\u00B0' to "deg",         // °
        '\u00BA' to "deg",         // º, usually used for °
        '\u00B5' to "micro"        // µ
    )

    /**
     * Letters replaced by the given ASCII letters in the strings used to generate API tags from
     * paths, where neither Unicode decomposition (e.g. 'ä' to 'a') nor the letter's Unicode name
     * (e.g. 'β' to "beta") gives a good result.
     */
    val ADL_TAG_LETTER_REPLACEMENTS: Map<Char, String> = mapOf(
        '\u00DF' to "ss"           // ß
    )

    /** File extension of an ADL2 differential (source) archetype file. */
    const val FILE_EXTENSION_ARCHETYPE_SOURCE: String = ".adls"

    /** File extension of an ADL2 flat archetype file. */
    const val FILE_EXTENSION_ARCHETYPE_FLAT: String = ".adl"

    /** File extension of an ADL2 operational template file. */
    const val FILE_EXTENSION_OPERATIONAL_TEMPLATE: String = ".opt2"

    /** Separator between node id and archetype id in OPTs */
    const val OPT_ID_SEPARATOR: Char = ':'


    // -------- Primitive type mapping --------

    /**
     * Internal AOM constraint class name (e.g. "CInteger") keyed by the reference-model primitive type
     * name(s) it constrains (both the plain name, e.g. "DATE", and the ISO8601 qualified name,
     * e.g. "ISO8601_DATE", map to the same AOM class).
     */
    val PRIMITIVE_AOM_CONSTRAINER_TYPES: Map<String, String> = mapOf(
        "Integer"   to CInteger::class.simpleName!!,
        "Decimal"   to CReal::class.simpleName!!,  // note this difference
        "Boolean"   to CBoolean::class.simpleName!!,
        "String"    to CString::class.simpleName!!,
        "Terminology_code" to CTerminologyCode::class.simpleName!!,
        "Date"      to CDate::class.simpleName!!,
        "Time"      to CTime::class.simpleName!!,
        "Date_time" to CDateTime::class.simpleName!!,
        "Duration"  to CDuration::class.simpleName!!
    )

    /**
     * SPLASH RM type constrained by AOM2 primitive constrainer type.
     */
    val PRIMITIVE_AOM_CONSTRAINED_TYPES: Map<String, String> = mapOf(
        CInteger::class.simpleName!!    to "Integer",
        CReal::class.simpleName!!       to "Decimal",  // note this difference
        CBoolean::class.simpleName!!    to "Boolean",
        CString::class.simpleName!!     to "String",
        CTerminologyCode::class.simpleName!! to "Terminology_code",
        CDate::class.simpleName!!       to "Date",
        CTime::class.simpleName!!       to "Time",
        CDateTime::class.simpleName!!   to "Date_time",
        CDuration::class.simpleName!!   to "Duration"
    )

    // -------- Artefact Types --------

    /** Artefact-type keyword for a top-level ADL2 archetype. */
    const val ARTEFACT_TYPE_ARCHETYPE: String = "archetype"

    /** Artefact-type keyword for a source template. */
    const val ARTEFACT_TYPE_TEMPLATE: String = "template"

    /** Artefact-type keyword for a template overlay. */
    const val ARTEFACT_TYPE_TEMPLATE_OVERLAY: String = "template_overlay"

    /** Artefact-type keyword for a compiled operational template. */
    const val ARTEFACT_TYPE_OPERATIONAL_TEMPLATE: String = "operational_template"

    /** All recognised artefact-type keywords. */
    val ARTEFACT_TYPES: List<String> = listOf(
        ARTEFACT_TYPE_ARCHETYPE,
        ARTEFACT_TYPE_TEMPLATE,
        ARTEFACT_TYPE_TEMPLATE_OVERLAY,
        ARTEFACT_TYPE_OPERATIONAL_TEMPLATE
    )

    /** True if [artefactType] is one of [ARTEFACT_TYPES]. */
    fun validArtefactType(artefactType: String): Boolean = artefactType in ARTEFACT_TYPES

    // -------- Templates --------

    /** Maximum depth of nested template fillers expanded when generating an operational template. */
    const val MAX_TEMPLATE_OVERLAY_DEPTH: Int = 8

    // -------- Occurrences --------

    /** The full set of commonly-used occurrences values (0..0, 0..1, 1..1, 0..*, 1..*), keyed by their string form. */
    val OCCURRENCES_DEFAULTS: Map<String, MultiplicityInterval> = listOf(
        MultiplicityInterval.Companion.makeOptional(),
        MultiplicityInterval.Companion.makeMandatory(),
        MultiplicityInterval.Companion.makeProhibited(),
        MultiplicityInterval.Companion.makeUpperUnbounded(0),
        MultiplicityInterval.Companion.makeUpperUnbounded(1)
    ).associateBy { it.asString() }
}