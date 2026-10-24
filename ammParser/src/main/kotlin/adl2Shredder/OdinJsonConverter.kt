package org.splashform.adl2Shredder

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import org.splashform.ammParser.generated.OdinParser

/**
 * Converts a parsed ODIN parse tree into an in-memory JSON tree, for the ADL2 shredder. A plain
 * recursive-descent walk over the already-built parse tree, rather than a stateful ANTLR
 * listener/visitor — ANTLR builds the whole tree before any walk begins, so there's no streaming
 * constraint forcing an enter/exit accumulator; a function per production that directly returns
 * its own [JsonElement] is simpler to follow.
 *
 * `rmTypeSpec` (a legacy explicit RM-type tag on an ODIN value block, e.g. `(DV_TEXT) <...>`) is
 * not represented in the output — it doesn't appear in any archetype in this project's test
 * corpus, and the archetype's own cADL definition is authoritative for RM typing anyway.
 */
object OdinJsonConverter {

    fun toJson(ctx: OdinParser.OdinObjectContext): JsonElement =
        ctx.odinObjectValueBlock()?.let { it -> valueBlockToJson(it) } ?: attrValsToJson(ctx.odinAttrVal())

    private fun attrValsToJson(attrVals: List<OdinParser.OdinAttrValContext>): JsonObject =
        buildJsonObject { attrVals.forEach { attrVal -> put(attrVal.odinAttrName().text, blockToJson(attrVal.odinObjectBlock())) } }

    private fun blockToJson(ctx: OdinParser.OdinObjectBlockContext): JsonElement =
        ctx.odinObjectValueBlock()?.let { it -> valueBlockToJson(it) }
            ?: referenceBlockToJson(requireNotNull(ctx.odinObjectReferenceBlock()))

    private fun valueBlockToJson(ctx: OdinParser.OdinObjectValueBlockContext): JsonElement {
        ctx.primitiveObject()?.let { it -> return primitiveObjectToJson(it) }
        ctx.odinAttrVal().takeIf { it -> it.isNotEmpty() }?.let { it -> return attrValsToJson(it) }
        ctx.odinKeyedObject().takeIf { it -> it.isNotEmpty() }?.let { it -> return keyedObjectsToJson(it) }
        ctx.ODIN_URI()?.let { it -> return JsonPrimitive(it.text) }
        return JsonNull
    }

    private fun keyedObjectsToJson(entries: List<OdinParser.OdinKeyedObjectContext>): JsonObject =
        buildJsonObject { entries.forEach { entry -> put(keySpecToJsonKey(entry.odinKeySpec()), blockToJson(entry.odinObjectBlock())) } }

    private fun keySpecToJsonKey(ctx: OdinParser.OdinKeySpecContext): String {
        val value = primitiveValueToJson(ctx.primitiveValue())
        return if (value is JsonPrimitive) value.content else ctx.primitiveValue().text
    }

    private fun referenceBlockToJson(ctx: OdinParser.OdinObjectReferenceBlockContext): JsonElement =
        buildJsonArray { ctx.odinPathList().odinPath().forEach { path -> add(JsonPrimitive(path.text)) } }

    private fun primitiveObjectToJson(ctx: OdinParser.PrimitiveObjectContext): JsonElement {
        ctx.primitiveValues()?.let { it -> return primitiveValuesToJson(it) }
        return JsonPrimitive(requireNotNull(ctx.primitiveInterval()).text)
    }

    private fun primitiveValuesToJson(ctx: OdinParser.PrimitiveValuesContext): JsonElement {
        val elements: List<JsonElement> = when {
            ctx.stringValues() != null -> requireNotNull(ctx.stringValues()).stringValue().map { it -> stringValueToJson(it) }
            ctx.integerValues() != null -> requireNotNull(ctx.integerValues()).integerValue().map { it -> numberOrString(it.text) }
            ctx.realValues() != null -> requireNotNull(ctx.realValues()).realValue().map { it -> numberOrString(it.text) }
            ctx.booleanValues() != null -> requireNotNull(ctx.booleanValues()).booleanValue().map { it -> JsonPrimitive(it.SYM_TRUE() != null) }
            ctx.characterValues() != null -> requireNotNull(ctx.characterValues()).characterValue().map { it -> JsonPrimitive(unquote(it.text, 1)) }
            ctx.termCodeValues() != null -> requireNotNull(ctx.termCodeValues()).termCodeValue().map { it -> JsonPrimitive(it.text) }
            ctx.dateValues() != null -> requireNotNull(ctx.dateValues()).dateValue().map { it -> JsonPrimitive(it.text) }
            ctx.timeValues() != null -> requireNotNull(ctx.timeValues()).timeValue().map { it -> JsonPrimitive(it.text) }
            ctx.dateTimeValues() != null -> requireNotNull(ctx.dateTimeValues()).dateTimeValue().map { it -> JsonPrimitive(it.text) }
            else -> requireNotNull(ctx.durationValues()).durationValue().map { it -> JsonPrimitive(it.text) }
        }
        return if (elements.size == 1) elements[0] else JsonArray(elements)
    }

    private fun primitiveValueToJson(ctx: OdinParser.PrimitiveValueContext): JsonElement {
        ctx.stringValue()?.let { it -> return stringValueToJson(it) }
        ctx.integerValue()?.let { it -> return numberOrString(it.text) }
        ctx.realValue()?.let { it -> return numberOrString(it.text) }
        ctx.booleanValue()?.let { it -> return JsonPrimitive(it.SYM_TRUE() != null) }
        ctx.characterValue()?.let { it -> return JsonPrimitive(unquote(it.text, 1)) }
        ctx.termCodeValue()?.let { it -> return JsonPrimitive(it.text) }
        ctx.dateValue()?.let { it -> return JsonPrimitive(it.text) }
        ctx.timeValue()?.let { it -> return JsonPrimitive(it.text) }
        ctx.dateTimeValue()?.let { it -> return JsonPrimitive(it.text) }
        return JsonPrimitive(requireNotNull(ctx.durationValue()).text)
    }

    private fun stringValueToJson(ctx: OdinParser.StringValueContext): JsonPrimitive {
        ctx.STRING_LIT()?.let { it -> return JsonPrimitive(unquote(it.text, 3)) }
        val unquoted = unquote(requireNotNull(ctx.STRING()).text, 1)
        return JsonPrimitive(unquoted.replace("\\\"", "\"").replace("\\\\", "\\"))
    }

    private fun unquote(text: String, quoteLen: Int): String = text.substring(quoteLen, text.length - quoteLen)

    private fun numberOrString(text: String): JsonElement =
        text.toLongOrNull()?.let { it -> JsonPrimitive(it) }
            ?: text.toDoubleOrNull()?.let { it -> JsonPrimitive(it) }
            ?: JsonPrimitive(text)
}
