package org.splashform.adl14Converter

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File

/**
 * An Archetype Designer (AD) template (`.t.json`): a JSON serialisation of an AOM 2 template
 * (close to Archie's: classes by `@type`, attributes in camelCase), with its overlays inline,
 * and ADL 1.4 at-codes specialised in the ADL 2 way (`at0034.1`, new codes `at0.36`, value sets
 * `ac0.1`). Read leniently ([AdJsonReader]): the parts are kept as JSON, read by the converter
 * ([AdJsonTemplateConverter]).
 */
class AdJsonTemplate(json: JsonObject) {

    val json: JsonObject = json

    /** The template's name (`templateId`, e.g. `Amniotomy`), from which its id is made. */
    val name: String = json.string("templateId") ?: json.obj("archetypeId")?.string("value") ?: ""

    /** The template itself, as an artefact. */
    val root: AdJsonArtefact = AdJsonArtefact(json)

    /** The overlays of the template, by their AD ids (e.g. `openEHR-EHR-SECTION.ovl-adhoc-001.v1`). */
    val overlays: Map<String, AdJsonArtefact> = (json["templateOverlays"] as? JsonArray).orEmpty()
        .mapNotNull { it -> (it as? JsonObject)?.let { o -> AdJsonArtefact(o) } }.associateBy { it -> it.adId }

    /** The original language (e.g. `en`). */
    val originalLanguage: String = json.obj("originalLanguage")?.string("codeString") ?: "en"

    /** The description (`RESOURCE_DESCRIPTION`). */
    val description: JsonObject? = json.obj("description")

    /** The `otherDetails` of the description (e.g. `sem_ver`, `licence`). */
    val otherDetails: Map<String, String> = description?.obj("otherDetails")?.mapNotNull { (k, v) ->
        (v as? JsonPrimitive)?.contentOrNull?.let { it -> k to it }
    }?.toMap() ?: emptyMap()

    /** The semantic version of the template (`sem_ver`, e.g. `1.0.0-alpha.37`), if it has one. */
    val semVer: String? = otherDetails["sem_ver"]?.takeIf { it -> it.isNotBlank() }
}

/** A template or template overlay of an [AdJsonTemplate]. */
class AdJsonArtefact(json: JsonObject) {

    val json: JsonObject = json

    /** Its AD id (e.g. `openEHR-EHR-ACTION.t_procedure.v1`, `openEHR-EHR-SECTION.ovl-adhoc-001.v1`). */
    val adId: String = json.obj("archetypeId")?.string("value") ?: ""

    /** The id of the archetype it specialises (ADL 1.4, e.g. `openEHR-EHR-ACTION.procedure.v1`). */
    val parentArchetypeId: String = json.string("parentArchetypeId") ?: ""

    /** Its definition (a `C_COMPLEX_OBJECT`), differential, nested from the root. */
    val definition: JsonObject? = json.obj("definition")

    val terminology: JsonObject? = json.obj("terminology")

    /** The terms of [language], by code: (text, description). */
    fun terms(language: String): Map<String, Pair<String, String>> =
        terminology?.obj("termDefinitions")?.obj(language)?.mapNotNull { (code, v) ->
            (v as? JsonObject)?.let { it -> code to Pair(it.string("text") ?: "", it.string("description") ?: "") }
        }?.toMap() ?: emptyMap()

    /** The value sets, by id: their members (ADL 1.4 codes). */
    val valueSets: Map<String, List<String>>
        get() = terminology?.obj("valueSets")?.mapNotNull { (id, v) ->
            (v as? JsonObject)?.let { it -> id to (it["members"] as? JsonArray).orEmpty().mapNotNull { m -> (m as? JsonPrimitive)?.contentOrNull } }
        }?.toMap() ?: emptyMap()

    /** The term bindings, by terminology id: the binding (a URI or code) of each code or path. */
    val termBindings: Map<String, Map<String, String>>
        get() = terminology?.obj("termBindings")?.mapNotNull { (terminologyId, v) ->
            (v as? JsonObject)?.let { it -> terminologyId to it.mapNotNull { (k, b) -> bindingText(b)?.let { text -> k to text } }.toMap() }
        }?.toMap() ?: emptyMap()

    private fun bindingText(binding: JsonElement): String? =
        when (binding) {
            is JsonPrimitive -> binding.contentOrNull
            is JsonObject -> binding.string("value") ?: binding.string("uri") ?: binding.obj("uri")?.string("value")
            else -> null
        }
}

/** Reads `.t.json` files into [AdJsonTemplate]s. */
object AdJsonReader {

    private val json: Json = Json { ignoreUnknownKeys = true }

    fun read(file: File): AdJsonTemplate = read(file.readText())

    fun read(text: String): AdJsonTemplate {
        val root = json.parseToJsonElement(text).jsonObject
        require(root.string("@type") == "TEMPLATE") { "not an Archetype Designer template (@type TEMPLATE)" }
        return AdJsonTemplate(root)
    }
}

// ---- JSON access ----

internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.array(key: String): List<JsonElement> = (this[key] as? JsonArray).orEmpty()

internal fun JsonObject.objects(key: String): List<JsonObject> = array(key).mapNotNull { it -> it as? JsonObject }

internal fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
