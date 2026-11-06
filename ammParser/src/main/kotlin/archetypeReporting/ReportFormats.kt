package org.splashform.archetypeReporting

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** Output formats of reports: CSV (RFC 4180) and pretty-printed JSON. */
object ReportFormats {

    const val CSV_EXTENSION: String = ".csv"

    const val JSON_EXTENSION: String = ".json"

    const val MARKDOWN_EXTENSION: String = ".md"

    private const val CSV_DELIMITER: Char = ','

    private const val CSV_QUOTE: Char = '"'

    /** JSON configuration of report output. */
    val json: Json = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    /** [rows] as CSV, with a header row of [columns]; lines are ended with CRLF, as per RFC 4180. */
    fun toCsv(columns: List<String>, rows: List<List<String>>): String = buildString {
        (listOf(columns) + rows).forEach { row ->
            append(row.joinToString(CSV_DELIMITER.toString()) { it -> csvField(it) })
            append("\r\n")
        }
    }

    /** [value] as a CSV field: quoted if it contains a delimiter, quote or line break, with quotes doubled. */
    fun csvField(value: String): String =
        if (value.any { it -> it == CSV_DELIMITER || it == CSV_QUOTE || it == '\n' || it == '\r' })
            CSV_QUOTE + value.replace(CSV_QUOTE.toString(), "$CSV_QUOTE$CSV_QUOTE") + CSV_QUOTE
        else
            value

    fun toJson(element: JsonElement): String = json.encodeToString(JsonElement.serializer(), element)

    /** [value] made safe for use in a markdown table cell. */
    fun markdownCell(value: String): String = value.replace("|", "\\|").replace("\r", "").replace("\n", " ")
}
