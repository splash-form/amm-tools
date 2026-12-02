package org.splashform.amm2Materializer

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.splashform.aom2.common.AdlMessages
import org.splashform.aom2.model.constraint.CDefaultValue
import org.splashform.bmmModel.metaModel.feature.BmmProperty
import org.splashform.bmmModel.metaModel.metaClass.BmmClass
import org.splashform.bmmModel.metaModel.metaClass.BmmEnumeration
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.bmmModel.metaModel.type.BmmContainerType
import org.splashform.bmmModel.metaModel.type.BmmModelType
import org.splashform.bmmModel.metaModel.type.BmmParameterType
import org.splashform.bmmModel.metaModel.type.BmmType

/**
 * Checks the value of a [CDefaultValue] of an object node against the reference model [bmmModel],
 * as an instance of a type given by the caller: the RM type of the object it is on (or, for one
 * pinned at an attribute with several objects, that of the attribute). Errors are reported through
 * [report], by their `VDF` message ids of [AdlMessages] and arguments:
 *  - the `_type` of a JSON object must be a class of the model (VDFTU) conforming to the type
 *    expected (VDFTC), which is then the type of the object; without one, the type expected must
 *    not be abstract (VDFAB);
 *  - every key of a JSON object must be a property of its type (VDFAN), with a value of the
 *    property's type: an array for a container (of values of its item type), a string, number or
 *    boolean for a primitive type (strings in ISO 8601 form for the date and time types), one of
 *    the values for an enumeration, an object for another type (VDFVT), `null` only for an
 *    optional property (VDFNU); the `value` string of a class that is or inherits an ISO 8601 type
 *    (e.g. `DV_DURATION`, inheriting `Iso8601_duration`) in that ISO form;
 *  - its mandatory properties must be there (VDFMA), unless it is an empty object with a
 *    `_type`, which only forces an instance of that type.
 * The types are those of the properties of the generic types with their parameters substituted
 * (e.g. `lower` of `DV_INTERVAL<DV_DURATION>` is a `DV_DURATION`).
 */
class DefaultValueValidator(bmmModel: BmmModel, report: (String, List<String>) -> Unit) {

    private val bmmModel: BmmModel = bmmModel

    /** Reports an error: its message id (of [AdlMessages]) and arguments. */
    private val report: (String, List<String>) -> Unit = report

    /**
     * Check [value], a default value of the object node [nodeId], at [path] in it (e.g. `/` or
     * `/value`), as an instance of the RM type [typeName] (or of its `_type`), if a type of the model.
     */
    fun validate(value: JsonObject, typeName: String, nodeId: String, path: String) {
        if (bmmModel.hasTypeClassDefinition(typeName))
            checkObject(value, bmmModel.createBmmTypeFromName(typeName), Location(nodeId, path))
    }

    /** The RM type of the property [propertyName] of the RM type [typeName] (its item type, for a container); null if none. */
    fun propertyType(typeName: String, propertyName: String): String? =
        typeName.takeIf { it -> bmmModel.hasTypeClassDefinition(it) }
            ?.let { it -> effective(bmmModel.createBmmTypeFromName(it)).flatFeatures[propertyName] as? BmmProperty }
            ?.let { it -> effective(itemType(it.bmmType)).typeName }

    /** True if the RM type [typeName] conforms to [ancestorTypeName], or they are not types of the model. */
    fun conforms(typeName: String, ancestorTypeName: String): Boolean =
        !bmmModel.hasTypeClassDefinition(typeName) || !bmmModel.hasTypeClassDefinition(ancestorTypeName) ||
            bmmModel.typeConformsTo(typeName, ancestorTypeName)

    private fun reportError(message: Pair<String, List<String>>) {
        report(message.first, message.second)
    }

    // ---- Values ----

    private fun checkProperty(value: JsonElement, property: BmmProperty, type: BmmType, location: Location) {
        when {
            value is JsonNull -> if (property.isMandatory) reportError(location.message("VDFNU"))
            type is BmmContainerType -> when (value) {
                is JsonArray -> value.forEachIndexed { i, it -> checkValue(it, type.itemType, location.item(i + 1)) }
                else -> reportError(location.message("VDFVT", "an array", type.typeName, kind(value)))
            }
            else -> checkValue(value, type, location)
        }
    }

    private fun checkValue(value: JsonElement, type: BmmType, location: Location) {
        val effectiveType = effective(type)
        val className = effectiveType.typeBaseName
        val bmmClass = if (bmmModel.hasClassDefinition(className)) bmmModel.classDefinition(className) else null
        when {
            bmmClass is BmmEnumeration -> checkEnumeration(value, bmmClass, location)
            className in STRING_TYPES -> checkPrimitive(value, location, className, "a string") { it -> it.isString }
            className in INTEGER_TYPES -> checkPrimitive(value, location, className, "an integer") { it -> !it.isString && INTEGER.matches(it.content) }
            className in REAL_TYPES -> checkPrimitive(value, location, className, "a number") { it -> !it.isString && NUMBER.matches(it.content) }
            className in BOOLEAN_TYPES -> checkPrimitive(value, location, className, "a boolean") { it -> !it.isString && (it.content == "true" || it.content == "false") }
            className in ISO8601_TYPES -> checkPrimitive(value, location, className, "an ISO 8601 ${ISO8601_TYPES.getValue(className).first}") { it ->
                it.isString && ISO8601_TYPES.getValue(className).second.matches(it.content)
            }
            // a primitive type not known here: any primitive value
            bmmClass != null && isPrimitive(bmmClass) -> if (value !is JsonPrimitive) reportError(location.message("VDFVT", "a primitive value", className, kind(value)))
            value is JsonObject -> checkObject(value, effectiveType, location)
            else -> reportError(location.message("VDFVT", "an object", effectiveType.typeName, kind(value)))
        }
    }

    private fun checkObject(value: JsonObject, expected: BmmType, location: Location) {
        val typeName = (value[CDefaultValue.TYPE_KEY] as? JsonPrimitive)?.content
        val type: BmmType = when {
            typeName == null && isAbstract(expected) -> {
                reportError(location.message("VDFAB", expected.typeName))
                return
            }
            typeName == null -> expected
            !bmmModel.hasTypeClassDefinition(typeName) -> {
                reportError(location.message("VDFTU", typeName))
                return
            }
            !bmmModel.typeConformsTo(typeName, effective(expected).typeName) -> {
                reportError(location.message("VDFTC", typeName, expected.typeName))
                return
            }
            else -> bmmModel.createBmmTypeFromName(typeName)
        }
        val properties = effective(type).flatFeatures.filterValues { it -> it is BmmProperty }.mapValues { (_, it) -> it as BmmProperty }
        val values = CDefaultValue.properties(value)
        val isoType = isoAncestor(type)
        values.forEach { (key, it) ->
            val property = properties[key]
            when {
                property == null -> reportError(location.message("VDFAN", key, type.typeName))
                // the value of an ISO 8601 type (e.g. DV_DURATION, inheriting Iso8601_duration) is in its ISO form
                isoType != null && key == VALUE_PROPERTY && it is JsonPrimitive && it.isString ->
                    checkPrimitive(it, location.child(key), isoType, "an ISO 8601 ${ISO8601_TYPES.getValue(isoType).first}") { v ->
                        ISO8601_TYPES.getValue(isoType).second.matches(v.content)
                    }
                else -> checkProperty(it, property, property.bmmType, location.child(key))
            }
        }
        // an empty object with a _type only forces an instance of that type
        if (values.isNotEmpty() || typeName == null)
            properties.values.filter { it -> it.isMandatory && it.name !in values }.forEach { it ->
                reportError(location.message("VDFMA", it.name, type.typeName))
            }
    }

    private fun checkPrimitive(value: JsonElement, location: Location, className: String, expected: String, isValid: (JsonPrimitive) -> Boolean) {
        if (value !is JsonPrimitive || !isValid(value))
            reportError(location.message("VDFVT", expected, className, kind(value)))
    }

    private fun checkEnumeration(value: JsonElement, enumeration: BmmEnumeration, location: Location) {
        val literals = enumeration.primitiveValues.map { it -> it.valueLiteral.removeSurrounding("\"") } + enumeration.values.map { it -> it.name }
        if (value !is JsonPrimitive || value.content !in literals)
            reportError(location.message("VDFVT", "one of ${literals.joinToString(", ")}", enumeration.name, kind(value)))
    }

    // ---- Types ----

    /** [type], or for a formal generic parameter, the type it conforms to. */
    private fun effective(type: BmmType): BmmType = when (type) {
        is BmmParameterType -> type.effectiveType
        else -> type
    }

    /** The ISO 8601 type (of [ISO8601_TYPES]) that the class of [type] is or inherits, if any. */
    private fun isoAncestor(type: BmmType): String? {
        val bmmClass = (effective(type) as? BmmModelType)?.definingClass ?: return null
        return ISO8601_TYPES.keys.firstOrNull { it -> it == bmmClass.name || bmmClass.hasAncestor(it) }
    }

    /** The item type of a container [type]; else [type]. */
    private fun itemType(type: BmmType): BmmType = (type as? BmmContainerType)?.itemType ?: type

    /** True if [bmmClass] is a primitive type: built in, with no properties (e.g. `Uri` in some models). */
    private fun isPrimitive(bmmClass: BmmClass): Boolean =
        bmmClass.isBuiltin && bmmClass.asFlat().features.values.none { it -> it is BmmProperty }

    private fun isAbstract(type: BmmType): Boolean = (effective(type) as? BmmModelType)?.definingClass?.isAbstract == true

    private fun kind(value: JsonElement): String = when (value) {
        is JsonObject -> "an object"
        is JsonArray -> "an array"
        is JsonNull -> "null"
        is JsonPrimitive -> when {
            value.isString -> "the string \"${value.content.take(MAX_SHOWN)}\""
            else -> value.content
        }
    }

    /** Where a value is: in the default value of the object node [nodeId], at [path] in it (e.g. `/value/defining_code`). */
    private class Location(nodeId: String, path: String) {

        val nodeId: String = nodeId

        val path: String = path

        fun child(key: String): Location = Location(nodeId, "${path.removeSuffix("/")}/$key")

        fun item(index: Int): Location = Location(nodeId, "$path[$index]")

        fun message(id: String, vararg args: String): Pair<String, List<String>> = id to listOf(nodeId, path, *args)
    }

    private companion object {
        const val MAX_SHOWN: Int = 40
        const val VALUE_PROPERTY: String = "value"
        val STRING_TYPES: Set<String> = setOf("String", "Character", "Uri", "Uuid")
        val INTEGER_TYPES: Set<String> = setOf("Integer", "Integer64", "Byte", "Octet")
        val REAL_TYPES: Set<String> = setOf("Real", "Double", "Decimal")
        val BOOLEAN_TYPES: Set<String> = setOf("Boolean")
        val INTEGER: Regex = Regex("-?[0-9]+")
        val NUMBER: Regex = Regex("""-?[0-9]+(\.[0-9]+)?([eE][+-]?[0-9]+)?""")
        private val DATE: String = """[0-9]{4}(-[0-9]{2}(-[0-9]{2})?)?"""
        private val TIME: String = """[0-9]{2}(:[0-9]{2}(:[0-9]{2}([.,][0-9]+)?)?)?(Z|[+-][0-9]{2}(:?[0-9]{2})?)?"""
        private val DURATION: String = """-?P(?=[0-9]|T[0-9])([0-9]+Y)?([0-9]+M)?([0-9]+W)?([0-9]+D)?(T([0-9]+H)?([0-9]+M)?([0-9]+([.,][0-9]+)?S)?)?"""
        val ISO8601_TYPES: Map<String, Pair<String, Regex>> = mapOf(
            "Date" to ("date" to Regex(DATE)), "Iso8601_date" to ("date" to Regex(DATE)),
            "Time" to ("time" to Regex(TIME)), "Iso8601_time" to ("time" to Regex(TIME)),
            "Date_time" to ("date/time" to Regex("${DATE}T$TIME")), "Iso8601_date_time" to ("date/time" to Regex("${DATE}T$TIME")),
            "Duration" to ("duration" to Regex(DURATION)), "Iso8601_duration" to ("duration" to Regex(DURATION))
        )
    }
}
