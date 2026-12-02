package org.splashform.amm2Materializer

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import org.antlr.v4.kotlinruntime.ParserRuleContext
import org.splashform.aom2.common.AdlMessages
import org.splashform.aom2.model.constraint.CDefaultValue
import org.splashform.elParser.generated.Cadl2Parser

/**
 * Builds the JSON of a cADL default value (`_default = (json) {...}`, see [CDefaultValue]) from
 * its parse tree, as a [JsonObject], reporting through [reportError] what the grammar lets
 * through but JSON does not allow:
 *  - a key repeated in an object (VDFJK; the first value is kept);
 *  - `true`, `false` not in lower case (the cADL lexer's booleans are case-insensitive);
 *  - numbers not in JSON form (e.g. `1.0 x 10^3`, or leading zeros);
 *  - escapes not in JSON (`\a`, `\v`, `\?`), and control characters (e.g. newlines) in strings
 *    (all VDFJL).
 * Missing or trailing commas, and unquoted keys, are syntax errors already. Numbers keep their
 * text, so that e.g. `2.50` stays as written.
 */
class CadlJsonBuilder(reportError: (ParserRuleContext, String) -> Unit) {

    private val reportError: (ParserRuleContext, String) -> Unit = reportError

    fun build(ctx: Cadl2Parser.JsonObjectContext): JsonObject {
        val result = linkedMapOf<String, JsonElement>()
        when (ctx) {
            is Cadl2Parser.TypedObjectContext -> {
                result[CDefaultValue.TYPE_KEY] = JsonPrimitive(string(ctx.jsonTypeMarker().STRING().text, ctx.jsonTypeMarker()))
                addPairs(ctx.jsonPair(), result)
            }
            is Cadl2Parser.UntypedObjectContext -> addPairs(ctx.jsonPair(), result)
        }
        return JsonObject(result)
    }

    private fun addPairs(pairs: List<Cadl2Parser.JsonPairContext>, result: MutableMap<String, JsonElement>) {
        pairs.forEach { it ->
            val key = string(it.STRING().text, it)
            when {
                key in result -> reportError(it, AdlMessages.message("VDFJK", key))
                else -> result[key] = value(it.jsonValue())
            }
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun value(ctx: Cadl2Parser.JsonValueContext): JsonElement = when (ctx) {
        is Cadl2Parser.JsonStringValueContext -> JsonPrimitive(string(ctx.STRING().text, ctx))
        is Cadl2Parser.JsonNumberValueContext -> {
            val text = ctx.jsonNumber().text
            if (!JSON_NUMBER.matches(text))
                reportError(ctx, AdlMessages.message("VDFJL", text, "not a JSON number"))
            JsonUnquotedLiteral(text)
        }
        is Cadl2Parser.JsonObjectValueContext -> build(ctx.jsonObject())
        is Cadl2Parser.JsonArrayValueContext -> JsonArray(ctx.jsonArray().jsonValue().map { it -> value(it) })
        is Cadl2Parser.JsonTrueValueContext -> boolean(ctx, true)
        is Cadl2Parser.JsonFalseValueContext -> boolean(ctx, false)
        else -> JsonNull
    }

    private fun boolean(ctx: ParserRuleContext, value: Boolean): JsonPrimitive {
        if (ctx.text != value.toString())
            reportError(ctx, AdlMessages.message("VDFJL", ctx.text, "JSON booleans are lower case"))
        return JsonPrimitive(value)
    }

    /** The content of the string literal [quoted], unescaped (JSON escapes only). */
    private fun string(quoted: String, ctx: ParserRuleContext): String {
        val text = quoted.substring(1, quoted.length - 1)
        val result = StringBuilder()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c == '\\' && i + 1 < text.length -> {
                    val e = text[i + 1]
                    when (e) {
                        'u' -> {
                            result.append(text.substring(i + 2, minOf(i + 6, text.length)).toIntOrNull(16)?.toChar() ?: '?')
                            i += 4
                        }
                        in JSON_ESCAPES -> result.append(JSON_ESCAPES.getValue(e))
                        else -> reportError(ctx, AdlMessages.message("VDFJL", "\\$e", "not a JSON escape"))
                    }
                    i += 2
                }
                c < ' ' -> {
                    reportError(ctx, AdlMessages.message("VDFJL", quoted.take(MAX_SHOWN), "control character in a JSON string"))
                    result.append(c)
                    i++
                }
                else -> {
                    result.append(c)
                    i++
                }
            }
        }
        return result.toString()
    }

    private companion object {
        val JSON_NUMBER: Regex = Regex("""-?(0|[1-9][0-9]*)(\.[0-9]+)?([eE][+-]?[0-9]+)?""")
        val JSON_ESCAPES: Map<Char, Char> = mapOf('"' to '"', '\\' to '\\', '/' to '/', 'b' to '\b', 'f' to '\u000C', 'n' to '\n', 'r' to '\r', 't' to '\t')
        const val MAX_SHOWN: Int = 40
    }
}
