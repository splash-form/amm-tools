package org.splashform.ammModel.aom2.model.archetype

import org.splashform.ammModel.aom2.model.primitive.CBoolean
import org.splashform.ammModel.aom2.model.primitive.CDate
import org.splashform.ammModel.aom2.model.primitive.CDateTime
import org.splashform.ammModel.aom2.model.primitive.CDuration
import org.splashform.ammModel.aom2.model.primitive.CInteger
import org.splashform.ammModel.aom2.model.primitive.CReal
import org.splashform.ammModel.aom2.model.primitive.CString
import org.splashform.ammModel.aom2.model.primitive.CTerminologyCode
import org.splashform.ammModel.aom2.model.primitive.CTime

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
