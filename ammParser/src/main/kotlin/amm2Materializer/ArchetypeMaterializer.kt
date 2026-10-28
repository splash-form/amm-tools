package org.splashform.amm2Materializer

import archetypeLibrary.ArchetypeEnv
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.antlr.v4.kotlinruntime.CharStreams
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.elParser.cadlReader.Cadl2Reader
import org.splashform.grammarUtils.Logger
import org.splashform.grammarUtils.logger.CompileStatusReporter
import org.splashform.resource.ResourceDescriptionItem
import java.io.File

/**
 * Materializer for one Archetype.
 *
 * [path] is the path of the directory archetype_id/vN
 */
class ArchetypeMaterializer(path: String) {

    private val archetypeDir: File = File(path)

    init {
        require(archetypeDir.isDirectory) { "not a shredded archetype directory: $path" }
    }

    /**
     * Reads every shredded file under [archetypeDir] and assembles a real [AuthoredArchetype] —
     * including `model/definition.cdl`, parsed via [Cadl2Reader]/[Adl2Cadl2Listener] and built
     * into a real [CComplexObject] tree by [Cadl2BuilderVisitor]. `model/rules.el` stays
     * unconverted for now (see [Adl2RulesBuilderVisitor]'s class doc).
     */
    fun materialize(): AuthoredArchetype {
        val statusReporter = CompileStatusReporter(archetypeDir.name)
        try {
            val metadata = readJsonObject(File(archetypeDir, "metadata.json"))
            val archetypeId = ArchetypeHrid.makeFromString(requireNotNull(metadata["id"]?.jsonPrimitive?.content) { "metadata.json missing 'id'" })
            val bmmModel = ArchetypeEnv.modelForArchetypeId(archetypeId)
            val languageDto = decode<LanguageDto>(File(archetypeDir, "language.json"))

            val descriptionDir = File(archetypeDir, "description")
            val descriptionDto = decode<DescriptionDto>(File(descriptionDir, "description.json"))
            val description = descriptionDto.toResourceDescription(languageDto.originalLanguage, readDescriptionDetails(descriptionDir))

            val annotations = readOptionalJson(File(archetypeDir, "annotations.json"))

            val definition = parseDefinition(statusReporter, bmmModel)

            val terminologyDir = File(archetypeDir, "terminology")
            val terminology = materializeTerminology(
                originalLanguage = languageDto.originalLanguage,
                conceptCode = definition.nodeId,
                termDefinitions = readTermDefinitions(terminologyDir),
                termBindings = readTermBindings(terminologyDir),
                valueSets = readValueSets(terminologyDir)
            )

            val archetype = materializeAuthoredArchetype(metadata, languageDto, description, terminology, annotations)
            archetype.definition = definition
            return archetype
        } finally {
            if (statusReporter.statuses.isNotEmpty()) statusReporter.logAll()
        }
    }

    private fun parseDefinition(statusReporter: CompileStatusReporter, bmmModel: BmmModel): CComplexObject {
        val cadlFile = File(archetypeDir, "model/definition.cdl")
        val cadl2Reader = Cadl2Reader(logging = false, keepAntlrErrors = false)
        val listener = Adl2Cadl2Listener()
        cadl2Reader.read(CharStreams.fromString(cadlFile.readText(), cadlFile.path), "definition", 0, listener)
        require(cadl2Reader.errors.hasNoErrors()) { "model/definition.cdl failed to parse in $archetypeDir:\n${cadl2Reader.errors}" }
        val rootCtx = requireNotNull(listener.result) { "no root object captured while parsing model/definition.cdl in $archetypeDir" }

        val visitor = Cadl2BuilderVisitor(statusReporter, archetypeDir.name, bmmModel)
        visitor.visitCRootObject(rootCtx)
        return visitor.result
    }

    private fun readJsonObject(file: File) = MATERIALIZER_JSON.parseToJsonElement(file.readText()).jsonObject

    private fun readOptionalJson(file: File) = file.takeIf { it.isFile }?.let { MATERIALIZER_JSON.parseToJsonElement(it.readText()) }

    private inline fun <reified T> decode(file: File): T = MATERIALIZER_JSON.decodeFromString(file.readText())

    /**
     * One malformed `details/<lang>.json` shouldn't fail the whole archetype — real CKM data has
     * at least one case of `keywords` written as a single comma-joined string instead of a
     * proper ODIN list (an authoring error in the source archetype, not a shredder bug) — so a
     * language whose detail file won't decode is logged and skipped rather than thrown.
     */
    private fun readDescriptionDetails(descriptionDir: File): Map<String, ResourceDescriptionItem> =
        File(descriptionDir, "details").takeIf { it.isDirectory }?.listFiles()
            ?.filter { it -> it.extension == "json" }
            ?.mapNotNull { it ->
                runCatching { it.nameWithoutExtension to decode<DescriptionItemDto>(it).toResourceDescriptionItem(it.nameWithoutExtension) }
                    .onFailure { e -> Logger.warn { "skipping malformed $it: ${e.message}" } }
                    .getOrNull()
            }
            ?.toMap()
            ?: emptyMap()

    private fun readTermDefinitions(terminologyDir: File): Map<String, Map<String, TermDto>> =
        File(terminologyDir, "term_definitions").takeIf { it.isDirectory }?.listFiles()
            ?.filter { it -> it.extension == "json" }
            ?.associate { it -> it.nameWithoutExtension to decode<Map<String, TermDto>>(it) }
            ?: emptyMap()

    private fun readTermBindings(terminologyDir: File): Map<String, Map<String, String>> =
        File(terminologyDir, "term_bindings").takeIf { it.isDirectory }?.listFiles()
            ?.filter { it -> it.extension == "json" }
            ?.associate { it -> it.nameWithoutExtension to decode<Map<String, String>>(it) }
            ?: emptyMap()

    private fun readValueSets(terminologyDir: File): Map<String, ValueSetDto> =
        File(terminologyDir, "value_sets.json").takeIf { it.isFile }?.let { decode<Map<String, ValueSetDto>>(it) } ?: emptyMap()
}