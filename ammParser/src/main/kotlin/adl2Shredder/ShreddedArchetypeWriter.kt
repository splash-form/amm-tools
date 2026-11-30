package org.splashform.adl2Shredder

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import org.splashform.aom2.model.archetype.ArchetypeHrid
import java.io.File

/**
 * Writes a [ShreddedArchetype] out as the multi-file shredded form described in Task04, under
 * `<targetParentDir>/<hridRoot>/v<majorVersion>/`. The overlays of a template are written in the
 * same form (Task06), under the template's own `overlays/` sub-directory, i.e. each in
 * `<template dir>/overlays/<overlay hridRoot>/v<majorVersion>/`.
 */
object ShreddedArchetypeWriter {

    /** Name of the file in the shredded directory of an archetype containing its full id. */
    const val ID_FILE_NAME: String = "id"

    /**
     * Path, in the shredded directory of an ADL 1.4-coded archetype, of the file of its code map
     * ([ShreddedArchetype.adl14CodeMap]): a JSON object from each ADL 2 code to its ADL 1.4 code.
     */
    const val ADL14_CODES_FILE_PATH: String = "model/adl14_codes.json"

    private val json = Json { prettyPrint = true }

    /** Shredded directory of the archetype with [id] under [targetParentDir]. */
    fun archetypeDir(targetParentDir: File, id: ArchetypeHrid): File =
        File(File(targetParentDir, id.hridRoot), "v${id.majorVersion}")

    fun write(archetype: ShreddedArchetype, targetParentDir: File) {
        val id = requireNotNull(archetype.archetypeId)
        val archetypeDir = archetypeDir(targetParentDir, id)
        archetypeDir.mkdirs()

        // Write the full id to a file called 'id', for easy access in later processing.
        File(archetypeDir, ID_FILE_NAME).writeText(id.physicalId)

        // Write out the full contents of the archetype in shredded form
        writeMetadata(archetype, archetypeDir)
        writeModel(archetype, archetypeDir)
        archetype.language?.let { it -> writeJson(it, File(archetypeDir, "language.json")) }
        archetype.description?.let { it -> writeDescription(it, archetypeDir) }
        archetype.terminology?.let { it -> writeTerminology(it, archetypeDir) }
        archetype.annotations?.let { it -> writeAnnotations(it, archetypeDir) }
        archetype.rmOverlay?.let { it -> writeJson(it, File(archetypeDir, org.splashform.amm2Materializer.ArchetypeMaterializer.RM_OVERLAY_FILE)) }
        archetype.componentTerminologies?.let { it ->
            writeJson(it, File(archetypeDir, "component_terminologies.json"))
        }
        archetype.overlays.forEach { overlay -> write(overlay, File(archetypeDir, OVERLAYS_DIR)) }
    }

    private fun writeMetadata(archetype: ShreddedArchetype, archetypeDir: File) {
        val id = requireNotNull(archetype.archetypeId)
        val obj = buildJsonObject {
            put("id", JsonPrimitive(id.physicalId))
            put(ARTEFACT_TYPE_KEY, JsonPrimitive(archetype.artefactType))
            archetype.specialise?.let { it -> put("specialise", JsonPrimitive(it)) }
            archetype.metadata.forEach { (key, value) -> put(key, value) }
        }
        writeJson(obj, File(archetypeDir, "metadata.json"))
    }

    private fun writeModel(archetype: ShreddedArchetype, archetypeDir: File) {
        val modelDir = File(archetypeDir, "model")
        modelDir.mkdirs()
        File(modelDir, "definition.cdl").writeText(archetype.definitionText)
        archetype.rulesText?.let { it -> File(modelDir, "rules.el").writeText(it) }
        archetype.adl14CodeMap?.let { it ->
            writeJson(JsonObject(it.mapValues { (_, code) -> JsonPrimitive(code) }), File(archetypeDir, ADL14_CODES_FILE_PATH))
        }
    }

    /** `description.json` holds everything except `details`, which is split one file per language. */
    private fun writeDescription(description: JsonElement, archetypeDir: File) {
        val obj = description.jsonObject
        val topLevel = buildJsonObject { obj.forEach { (key, value) -> if (key != DETAILS_KEY) put(key, value) } }
        writeJson(topLevel, File(archetypeDir, "description/description.json"))

        obj[DETAILS_KEY]?.jsonObject?.forEach { (lang, value) ->
            writeJson(value, File(archetypeDir, "description/details/$lang.json"))
        }
    }

    /**
     * `term_definitions`/`term_bindings` are split one file per language/terminology; `value_sets`
     * isn't language-specific, so it stays as one file. Any other top-level key (forward
     * compatibility — none seen in this project's archetypes so far) falls through to its own
     * generic `terminology/<key>.json`.
     */
    private fun writeTerminology(terminology: JsonElement, archetypeDir: File) {
        val obj = terminology.jsonObject
        obj[TERM_DEFINITIONS_KEY]?.jsonObject?.forEach { (lang, value) ->
            writeJson(value, File(archetypeDir, "terminology/term_definitions/$lang.json"))
        }
        obj[TERM_BINDINGS_KEY]?.jsonObject?.forEach { (terminologyName, value) ->
            writeJson(value, File(archetypeDir, "terminology/term_bindings/$terminologyName.json"))
        }
        obj[VALUE_SETS_KEY]?.let { it -> writeJson(it, File(archetypeDir, "terminology/value_sets.json")) }

        obj.forEach { (key, value) ->
            if (key !in KNOWN_TERMINOLOGY_KEYS) writeJson(value, File(archetypeDir, "terminology/$key.json"))
        }
    }

    /**
     * `documentation` is split one file per language, as `annotations/documentation/<lang>.json`,
     * each holding that language's annotations keyed by path. Any other top-level key (none is
     * defined in ADL2 so far) falls through to its own generic `annotations/<key>.json`.
     */
    private fun writeAnnotations(annotations: JsonElement, archetypeDir: File) {
        val obj = annotations.jsonObject
        obj[DOCUMENTATION_KEY]?.jsonObject?.forEach { (lang, value) ->
            writeJson(value, File(archetypeDir, "annotations/documentation/$lang.json"))
        }

        obj.forEach { (key, value) ->
            if (key != DOCUMENTATION_KEY) writeJson(value, File(archetypeDir, "annotations/$key.json"))
        }
    }

    private fun writeJson(content: JsonElement, file: File) {
        file.parentFile.mkdirs()
        file.writeText(json.encodeToString(content))
    }

    /** Sub-directory of a template's directory holding its overlays. */
    const val OVERLAYS_DIR: String = "overlays"

    const val ARTEFACT_TYPE_KEY: String = "artefact_type"

    private const val DETAILS_KEY: String = "details"
    private const val DOCUMENTATION_KEY: String = "documentation"
    private const val TERM_DEFINITIONS_KEY: String = "term_definitions"
    private const val TERM_BINDINGS_KEY: String = "term_bindings"
    private const val VALUE_SETS_KEY: String = "value_sets"
    private val KNOWN_TERMINOLOGY_KEYS: Set<String> = setOf(TERM_DEFINITIONS_KEY, TERM_BINDINGS_KEY, VALUE_SETS_KEY)
}
