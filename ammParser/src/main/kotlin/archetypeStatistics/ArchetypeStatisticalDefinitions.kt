package org.splashform.archetypeStatistics

import org.splashform.bmmModel.metaModel.model.BmmModel

/**
 * Names of the statistical metrics of archetypes and archetype libraries. Converted from the
 * Eiffel `ARCHETYPE_STATISTICAL_DEFINITIONS`, with the names taken from the texts of the Eiffel
 * message database (`arch_stats_xxx_text`) rather than looked up at runtime.
 */
object ArchetypeStatisticalDefinitions {

    // ---------------- Archetype metrics ----------------

    const val OBJECT_NODE_COUNT: String = "Total nodes"

    const val ARCHETYPABLE_NODE_COUNT: String = "Archetypable nodes"

    const val ARCHETYPE_DATA_VALUE_NODE_COUNT: String = "Data value nodes"

    const val ID_CODE_COUNT: String = "Id-codes (semantic)"

    const val AT_CODE_COUNT: String = "At-codes (coded values)"

    const val AC_CODE_COUNT: String = "Ac-codes (value-sets)"

    const val ID_CODE_BINDINGS_COUNT: String = "Id-code bindings"

    const val AC_CODE_BINDINGS_COUNT: String = "Ac-code bindings"

    const val AT_CODE_BINDINGS_COUNT: String = "At-code bindings"

    /** Names of the metrics of each archetype, in reporting order. */
    val ARCHETYPE_METRIC_NAMES: List<String> = listOf(
        ARCHETYPABLE_NODE_COUNT,
        ARCHETYPE_DATA_VALUE_NODE_COUNT,
        ID_CODE_COUNT,
        AC_CODE_COUNT,
        AT_CODE_COUNT,
        ID_CODE_BINDINGS_COUNT,
        AC_CODE_BINDINGS_COUNT,
        AT_CODE_BINDINGS_COUNT,
        OBJECT_NODE_COUNT
    )

    // ---------------- Library metrics ----------------

    const val TOTAL_ARCHETYPE_COUNT: String = "Total archetypes"

    const val VALID_ARCHETYPE_COUNT: String = "Valid archetypes"

    /** Count of specialised archetypes. */
    const val SPECIALISED_ARCHETYPE_COUNT: String = "Specialised archetypes"

    /** Count of slot-containing archetypes. */
    const val CLIENT_ARCHETYPE_COUNT: String = "Client archetypes"

    /** Count of archetypes used in slots. */
    const val SUPPLIER_ARCHETYPE_COUNT: String = "Supplier archetypes"

    /** Names of the metrics of a library gathered per archetype (i.e. not including [TOTAL_ARCHETYPE_COUNT]). */
    val LIBRARY_METRIC_NAMES: List<String> = listOf(
        VALID_ARCHETYPE_COUNT,
        SPECIALISED_ARCHETYPE_COUNT,
        CLIENT_ARCHETYPE_COUNT,
        SUPPLIER_ARCHETYPE_COUNT
    )

    // ---------------- RM class groups ----------------

    /** Name of the group of RM class statistics of primitive (builtin) types. */
    const val RM_PRIMITIVE_GROUP_KEY: String = "Primitive"

    /** Name of the group of RM class statistics of non-primitive types. */
    const val RM_NON_PRIMITIVE_GROUP_KEY: String = "Non-primitive"

    // ---------------- RM helpers ----------------

    /** True if [typeName] is a (strict or non-strict) descendant of [ancestorName] in [model]. */
    fun conformsTo(model: BmmModel, typeName: String, ancestorName: String): Boolean =
        ancestorName.isNotEmpty() && runCatching { model.typeConformsTo(typeName, ancestorName) }.getOrDefault(false)

    /** True if [typeName] is a builtin (primitive) type in [model]. */
    fun isPrimitiveType(model: BmmModel, typeName: String): Boolean =
        model.hasClassDefinition(typeName) && model.isBuiltinType(typeName)
}
