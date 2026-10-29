package org.splashform.adl2Shredder

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * JSON value types of the shredded form that can't be inferred from ODIN source alone.
 */
enum class ShreddedValueType {
    STRING,
    STRING_LIST
}

/**
 * Known value types of ODIN-sourced attributes in the shredded JSON, keyed by path from the
 * section root, e.g. `/description/other_contributors`. A `*` path segment matches any key of a
 * keyed ODIN object (a language in `details`, a value-set id in `value_sets`, etc.).
 *
 * This is needed because ODIN allows a single value where a list is expected (e.g.
 * `keywords = <"blood pressure">`), and [OdinJsonConverter] has no type information with which
 * to tell the two apart, so it writes a single value as a plain JSON scalar. [normalise] turns
 * any such scalar at a [ShreddedValueType.STRING_LIST] path into a one-element JSON array, so that
 * the shredded files always have the same shape for a given attribute. [ShreddedValueType.STRING]
 * paths are left as they are, and are recorded here for completeness of the shredded form's
 * typing.
 */
object ShreddedValueTypes {

    val VALUE_TYPES: Map<String, ShreddedValueType> = mapOf(
        "/language/original_language" to ShreddedValueType.STRING,
        "/language/translations/*/language" to ShreddedValueType.STRING,
        "/description/other_contributors" to ShreddedValueType.STRING_LIST,
        "/description/details/*/language" to ShreddedValueType.STRING,
        "/description/details/*/purpose" to ShreddedValueType.STRING,
        "/description/details/*/use" to ShreddedValueType.STRING,
        "/description/details/*/misuse" to ShreddedValueType.STRING,
        "/description/details/*/keywords" to ShreddedValueType.STRING_LIST,
        "/terminology/value_sets/*/members" to ShreddedValueType.STRING_LIST
    )

    private const val ANY_KEY: String = "*"

    private val pathTypes: List<Pair<List<String>, ShreddedValueType>> =
        VALUE_TYPES.map { (path, type) -> path.trim('/').split('/') to type }

    /** Normalise [sectionJson], the JSON form of the ODIN section [sectionName], according to [VALUE_TYPES]. */
    fun normalise(sectionName: String, sectionJson: JsonElement): JsonElement =
        normalise(sectionJson, listOf(sectionName))

    private fun normalise(element: JsonElement, path: List<String>): JsonElement =
        when (element) {
            is JsonObject -> JsonObject(element.mapValues { (key, value) -> normalise(value, path + key) })
            is JsonPrimitive -> if (typeAt(path) == ShreddedValueType.STRING_LIST) JsonArray(listOf(element)) else element
            else -> element
        }

    private fun typeAt(path: List<String>): ShreddedValueType? =
        pathTypes.firstOrNull { (pattern, _) ->
            pattern.size == path.size && pattern.zip(path).all { (patternSegment, segment) -> patternSegment == ANY_KEY || patternSegment == segment }
        }?.second
}
