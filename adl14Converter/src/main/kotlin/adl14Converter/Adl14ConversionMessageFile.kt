package org.splashform.adl14Converter

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/**
 * A message of the conversion of the artefact [artefactId]: an archetype, a template, or an
 * overlay of a template; an error if [isError], else a warning.
 */
class Adl14ArtefactMessage(artefactId: String, isError: Boolean, text: String) {

    val artefactId: String = artefactId

    val isError: Boolean = isError

    val text: String = text
}

/**
 * The conversion of an artefact from its original source: the [source] file (relative to the
 * repository, e.g. `adl14/local/templates/composition/Vital signs.oet`), the [time] of the
 * conversion (e.g. `2026-04-01T13:20:01`), and its [messages].
 */
class Adl14ArtefactConversion(source: String, time: String, messages: List<Adl14ArtefactMessage>) {

    val source: String = source

    val time: String = time

    val messages: List<Adl14ArtefactMessage> = messages
}

/**
 * The conversions of the artefacts of the last ADL 1.4 conversion of a repository, by artefact
 * converted (an archetype by its id; a template, with its overlays, by the template's id), in
 * the file [FILE] of the repository, replaced by each conversion; read by the archetype
 * workbench to show how an artefact was converted, and the messages of its conversion.
 */
object Adl14ConversionMessageFile {

    const val FILE: String = "logs/adl14_conversion_messages.json"

    private const val TIME: String = "time"
    private const val ARTEFACTS: String = "artefacts"
    private const val SOURCE: String = "source"
    private const val MESSAGES: String = "messages"
    private const val ARTEFACT: String = "artefact"
    private const val LEVEL: String = "level"
    private const val TEXT: String = "text"
    private const val ERROR: String = "error"
    private const val WARNING: String = "warning"

    private val json: Json = Json { prettyPrint = true }

    /** The conversions read, with the time the file was last changed, by file (see [read]). */
    private val cache: MutableMap<String, Pair<Long, Map<String, Adl14ArtefactConversion>>> = mutableMapOf()

    /** Write the [conversions] of the repository [repoDir], by artefact converted, of the conversion run at [time]. */
    fun write(repoDir: File, time: String, conversions: Map<String, Adl14ArtefactConversion>) {
        val artefacts = JsonObject(conversions.mapValues { (_, conversion) ->
            JsonObject(mapOf(
                SOURCE to JsonPrimitive(conversion.source),
                MESSAGES to JsonArray(conversion.messages.map { it ->
                    JsonObject(mapOf(
                        ARTEFACT to JsonPrimitive(it.artefactId),
                        LEVEL to JsonPrimitive(if (it.isError) ERROR else WARNING),
                        TEXT to JsonPrimitive(it.text)
                    ))
                })
            ))
        })
        File(repoDir, FILE).also { it -> it.parentFile.mkdirs() }
            .writeText(json.encodeToString(JsonObject.serializer(), JsonObject(mapOf(TIME to JsonPrimitive(time), ARTEFACTS to artefacts))))
    }

    /** The conversions of the last conversion of the repository [repoDir], by artefact converted; none if it has no such file, or it cannot be read. */
    fun read(repoDir: File): Map<String, Adl14ArtefactConversion> {
        val file = File(repoDir, FILE)
        if (!file.isFile) return emptyMap()
        val modified = file.lastModified()
        cache[file.absolutePath]?.takeIf { (time, _) -> time == modified }?.let { (_, conversions) -> return conversions }
        val conversions = runCatching {
            val root = json.parseToJsonElement(file.readText()).jsonObject
            val time = root[TIME]?.jsonPrimitive?.content ?: ""
            root[ARTEFACTS]?.jsonObject?.mapValues { (_, value) ->
                val entry = value.jsonObject
                Adl14ArtefactConversion(entry[SOURCE]?.jsonPrimitive?.content ?: "", time, entry[MESSAGES]?.jsonArray?.map { it ->
                    val message = it.jsonObject
                    Adl14ArtefactMessage(message.getValue(ARTEFACT).jsonPrimitive.content, message[LEVEL]?.jsonPrimitive?.content == ERROR,
                        message.getValue(TEXT).jsonPrimitive.content)
                } ?: emptyList())
            } ?: emptyMap()
        }.getOrDefault(emptyMap())
        cache[file.absolutePath] = Pair(modified, conversions)
        return conversions
    }

    /**
     * The conversion of the artefact [artefactId] of the repository [repoDir]; null if it was
     * not converted (in the last conversion). Of a template, with the messages of its overlays
     * too; of an overlay (of the template [templateId]), that of its template, with its own
     * messages only.
     */
    fun conversionOf(repoDir: File, artefactId: String, templateId: String? = null): Adl14ArtefactConversion? {
        val all = read(repoDir)
        return when (templateId) {
            null -> all[artefactId]
            else -> all[templateId]?.let { it -> Adl14ArtefactConversion(it.source, it.time, it.messages.filter { message -> message.artefactId == artefactId }) }
        }
    }
}
