package org.splashform.archetypeReporting

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Archetype report data object: an identified item of a report tree. Converted from the Eiffel
 * `REPORT_DATA`.
 */
open class ReportData(id: String = DEFAULT_ID) {

    companion object {
        const val DEFAULT_ID: String = "Unknown"
    }

    // ---------------- Access ----------------

    var id: String = id
        private set

    // ---------------- Status Report ----------------

    val isIdentified: Boolean
        get() = id != DEFAULT_ID

    // ---------------- Modification ----------------

    fun setId(anId: String) {
        require(anId.isNotEmpty()) { "an_id_valid" }
        id = anId
    }

    // ---------------- Conversion ----------------

    /** JSON form of this object, without type names, as produced by the Eiffel `output_to_json`. */
    open fun toJson(): JsonElement = buildJsonObject { put("id", JsonPrimitive(id)) }
}

/**
 * Report tree node with attributes: tables of string values, keyed by value key, keyed by
 * attribute name. Converted from the Eiffel `REPORT_DATA_NODE`.
 */
open class ReportDataNode(id: String = DEFAULT_ID) : ReportData(id) {

    companion object {
        const val DEFAULT_ATTR_NAME: String = "other"
    }

    // ---------------- Access ----------------

    val attributes: MutableMap<String, MutableMap<String, String>> = linkedMapOf()

    // ---------------- Modification ----------------

    /** Add [item] with [key] to the attribute [DEFAULT_ATTR_NAME]. */
    fun addAttribute(item: String, key: String) {
        addNamedAttribute(item, key, DEFAULT_ATTR_NAME)
    }

    /** Add [item] with [key] to the attribute [attrName]. */
    fun addNamedAttribute(item: String, key: String, attrName: String) {
        attributes.getOrPut(attrName) { linkedMapOf() }[key] = item
    }

    // ---------------- Conversion ----------------

    override fun toJson(): JsonElement = JsonObject(jsonFields())

    protected open fun jsonFields(): Map<String, JsonElement> = linkedMapOf<String, JsonElement>().also { result ->
        result["id"] = JsonPrimitive(id)
        if (attributes.isNotEmpty())
            result["attributes"] = JsonObject(attributes.mapValues { (_, values) -> JsonObject(values.mapValues { (_, v) -> JsonPrimitive(v) }) })
    }
}

/** Report tree node with child items, keyed by id. Converted from the Eiffel `REPORT_DATA_GROUP`. */
class ReportDataGroup(id: String = DEFAULT_ID) : ReportDataNode(id) {

    // ---------------- Access ----------------

    val items: MutableMap<String, ReportData> = linkedMapOf()

    // ---------------- Status Report ----------------

    val isEmpty: Boolean
        get() = attributes.isEmpty() && items.isEmpty()

    // ---------------- Modification ----------------

    fun addItem(item: ReportData) {
        items[item.id] = item
    }

    fun clear() {
        attributes.clear()
        items.clear()
    }

    // ---------------- Conversion ----------------

    override fun jsonFields(): Map<String, JsonElement> = super.jsonFields().toMutableMap().also { result ->
        if (items.isNotEmpty())
            result["items"] = JsonObject(items.mapValues { (_, item) -> item.toJson() })
    }
}
