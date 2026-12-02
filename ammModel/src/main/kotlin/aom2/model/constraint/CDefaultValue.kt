package org.splashform.aom2.model.constraint

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * A default value of an object constraint (AOM 2 `C_DEFINED_OBJECT.default_value`), in cADL:
 *
 *     DV_TEXT[id5] matches {
 *         _default = (json) {"value": "Snus"}
 *     }
 *
 * or pinned at an RM [path] below the object, e.g. `/value` in
 *
 *     ELEMENT[id3] matches {
 *         /value/_default = (json) {"_type": "DV_CODED_TEXT", "value": "x", "defining_code": {...}}
 *     }
 *
 * [value] is an instance of the RM type of the object (or of the property at [path]), or of the
 * descendant class named by its `_type`, as a JSON object of its RM properties; [format] is the
 * syntax it was written in (`json`, the only one so far). [path] is empty for the object itself.
 *
 * A pinned path must lead to something the archetype constrains (its flat form): in a flat form,
 * a default pinned at the path of an object is on that object ([placedAt]), and [sourcePath] is
 * the path it was written at.
 */
class CDefaultValue(format: String, path: String, value: JsonObject, sourcePath: String = path) {

    val format: String = format

    /** The RM path below the object of the value (e.g. `/value`); empty for the object itself. */
    val path: String = path

    val value: JsonObject = value

    /** The path it was written at, below the object it was written on; empty if on the object itself. */
    val sourcePath: String = sourcePath

    /** True if it was written pinned at a path below another object. */
    val wasPinned: Boolean
        get() = sourcePath.isNotEmpty()

    /** This value on the object at its path, i.e. at the empty path, keeping its [sourcePath]. */
    fun placedAt(): CDefaultValue = CDefaultValue(format, "", value, sourcePath)

    /** The class of the value given by its `_type` key, if it has one. */
    val typeName: String?
        get() = (value[TYPE_KEY] as? JsonPrimitive)?.contentOrNull

    /** A copy (the JSON is immutable, so shared). */
    fun deepCopy(): CDefaultValue = CDefaultValue(format, path, value, sourcePath)

    override fun equals(other: Any?): Boolean =
        other is CDefaultValue && other.format == format && other.path == path && other.value == value

    override fun hashCode(): Int = (31 * format.hashCode() + path.hashCode()) * 31 + value.hashCode()

    override fun toString(): String = "${if (path.isEmpty()) "" else "$path/"}$DEFAULT_KEYWORD = ($format) $value"

    /**
     * The cADL text of this default value: `[path/]_default = (json) {...}`, its JSON indented
     * by [indent] for each level of nesting, each line after the first preceded by [margin].
     */
    fun cadlText(margin: String, indent: String): String =
        "${if (path.isEmpty()) "" else "$path/"}$DEFAULT_KEYWORD = ($format) ${jsonText(value, margin, indent)}"

    companion object {
        /** The cADL keyword of a default value. */
        const val DEFAULT_KEYWORD: String = "_default"

        /** The syntax of the values supported so far. */
        const val JSON_FORMAT: String = "json"

        /** The key of the class of a JSON object value (dynamic typing). */
        const val TYPE_KEY: String = "_type"

        /** The properties of [value] (those other than `_type`). */
        fun properties(value: JsonObject): Map<String, JsonElement> = value.filterKeys { it -> it != TYPE_KEY }

        /**
         * [element] as JSON text: an object with each member on a line of its own, indented by
         * [indent] for each level of nesting, the lines after the first preceded by [margin]; an
         * empty object, and an array of primitive values, on one line.
         */
        fun jsonText(element: JsonElement, margin: String = "", indent: String = "    "): String = when (element) {
            is JsonObject -> when {
                element.isEmpty() -> "{}"
                else -> element.entries.joinToString(",\n", "{\n", "\n$margin}") { (key, it) ->
                    "$margin$indent${JsonPrimitive(key)}: ${jsonText(it, margin + indent, indent)}"
                }
            }
            is JsonArray -> when {
                element.all { it -> it is JsonPrimitive } -> element.joinToString(", ", "[", "]") { it -> it.toString() }
                else -> element.joinToString(",\n", "[\n", "\n$margin]") { it -> "$margin$indent${jsonText(it, margin + indent, indent)}" }
            }
            // strings quoted and escaped; numbers as written
            else -> element.toString()
        }
    }
}
