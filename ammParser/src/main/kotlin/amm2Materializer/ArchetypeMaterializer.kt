package org.splashform.amm2Materializer

import archetypeLibrary.ArchetypeEnv
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.antlr.v4.kotlinruntime.CharStreams
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.common.AdlMessages
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.elParser.cadlReader.Cadl2Reader
import org.splashform.grammarUtils.logger.CompileStatusReporter
import org.splashform.resource.ResourceAnnotations
import org.splashform.resource.ResourceDescriptionItem
import java.io.File

/**
 * Materializer for one Archetype.
 *
 * [path] is the path of the directory archetype_id/vN
 * [metatype] is the artefact metatype, e.g. "archetype" or "operationalTemplate"
 *
 * The materializer reads the shredded form of the archetype, and converts it into a real
 * [AuthoredArchetype] object.
 */
class ArchetypeMaterializer(metatype: String, path: String) {

    private val archetypeDir: File = File(path)

    private val metatype: String = metatype

    init {
        require(archetypeDir.isDirectory) { "not a shredded archetype directory: $path" }
    }

    /**
     * Reads every shredded file under [archetypeDir] and assembles a real [AuthoredArchetype] —
     * including `model/definition.cdl`, parsed via [Cadl2Reader]/[Adl2Cadl2Listener] and built
     * into a real [CComplexObject] tree by [Cadl2BuilderVisitor]. `model/rules.el` stays
     * unconverted for now (see [Adl2RulesBuilderVisitor]'s class doc).
     *
     * Nothing here throws on bad archetype content: every failure (an unreadable or malformed
     * shredded file, cADL syntax errors, errors found while building the constraint tree) is
     * recorded in [statusReporter], and the result is null if any errors were recorded. Files
     * are grouped in [statusReporter] by their path relative to [archetypeDir].
     */
    fun materialize(statusReporter: CompileStatusReporter): AuthoredArchetype? {
        val initialErrorCount = statusReporter.errorCount

        val metadata = readSection(statusReporter, METADATA_FILE) { it -> readJsonObject(it) } ?: return null
        val archetypeId = readSection(statusReporter, METADATA_FILE) { _ ->
            ArchetypeHrid.makeFromString(requireNotNull(metadata["id"]?.jsonPrimitive?.content) { "missing 'id'" })
        } ?: return null
        if (!ArchetypeEnv.hasModelForArchetypeId(archetypeId)) {
            statusReporter.reportError(metatype, METADATA_FILE, 0, AdlMessages.message("materialise_e3", archetypeId.physicalId))
            return null
        }
        val bmmModel = ArchetypeEnv.modelForArchetypeId(archetypeId)

        val languageDto = readSection(statusReporter, LANGUAGE_FILE) { it -> decode<LanguageDto>(it) }
        val descriptionDir = File(archetypeDir, DESCRIPTION_DIR)
        val descriptionDto = readSection(statusReporter, "$DESCRIPTION_DIR/description.json") { it -> decode<DescriptionDto>(it) }
        val descriptionDetails = readDescriptionDetails(statusReporter, descriptionDir)
        val annotations = readAnnotations(statusReporter)
        val definition = parseDefinition(statusReporter, bmmModel)

        val termDefinitions = readSection(statusReporter, "$TERMINOLOGY_DIR/term_definitions") { it -> readTermDefinitions(it) }
        val termBindings = readSection(statusReporter, "$TERMINOLOGY_DIR/term_bindings") { it -> readTermBindings(it) }
        val valueSets = readSection(statusReporter, "$TERMINOLOGY_DIR/value_sets.json") { it -> readValueSets(it) }

        if (languageDto == null || descriptionDto == null || definition == null ||
            termDefinitions == null || termBindings == null || valueSets == null || statusReporter.errorCount > initialErrorCount
        ) {
            return null
        }

        val description = readSection(statusReporter, "$DESCRIPTION_DIR/description.json") { _ ->
            descriptionDto.toResourceDescription(languageDto.originalLanguage, descriptionDetails)
        } ?: return null
        val terminology = readSection(statusReporter, TERMINOLOGY_DIR) { _ ->
            materializeTerminology(
                originalLanguage = languageDto.originalLanguage,
                conceptCode = definition.nodeId,
                termDefinitions = termDefinitions,
                termBindings = termBindings,
                valueSets = valueSets
            )
        } ?: return null
        return readSection(statusReporter, METADATA_FILE) { _ ->
            materializeAuthoredArchetype(metadata, languageDto, description, terminology, annotations).also { it ->
                it.definition = definition
            }
        }
    }

    /**
     * Run [reader] on the file (or directory) [relativePath] under [archetypeDir], recording any
     * exception it throws as an error against [relativePath], and returning null in that case.
     */
    private fun <T> readSection(statusReporter: CompileStatusReporter, relativePath: String, reader: (File) -> T): T? =
        try {
            reader(File(archetypeDir, relativePath))
        } catch (e: Exception) {
            statusReporter.reportError(metatype, relativePath, 0, AdlMessages.message("materialise_e1", relativePath, e.message ?: e.toString()))
            null
        }

    private fun parseDefinition(statusReporter: CompileStatusReporter, bmmModel: BmmModel): CComplexObject? {
        val cadlText = readSection(statusReporter, DEFINITION_FILE) { it -> it.readText() } ?: return null
        val cadl2Reader = Cadl2Reader(logging = false, keepAntlrErrors = false)
        val listener = Adl2Cadl2Listener()
        cadl2Reader.read(CharStreams.fromString(cadlText, File(archetypeDir, DEFINITION_FILE).path), "definition", 0, listener)
        if (cadl2Reader.errors.hasErrors()) {
            cadl2Reader.errors.errors().forEach { err ->
                statusReporter.reportError(metatype, DEFINITION_FILE, err.lineNumber, AdlMessages.message("materialise_e2", DEFINITION_FILE, err.qualifiedMessage()))
            }
            return null
        }
        val rootCtx = listener.result
        if (rootCtx == null) {
            statusReporter.reportError(metatype, DEFINITION_FILE, 0, AdlMessages.message("materialise_e2", DEFINITION_FILE, "no root object found"))
            return null
        }

        // the visitor reports content errors to statusReporter itself; an exception here means
        // the parse tree had a shape the visitor doesn't expect, i.e. a toolchain error, but is
        // still recorded against this archetype rather than aborting a whole library build
        return readSection(statusReporter, DEFINITION_FILE) { _ ->
            val visitor = Cadl2BuilderVisitor(statusReporter, metatype, DEFINITION_FILE, bmmModel)
            visitor.visitCRootObject(rootCtx)
            visitor.result
        }
    }

    private fun readJsonObject(file: File) = readJsonElement(file).jsonObject

    private fun readJsonElement(file: File) = MATERIALIZER_JSON.parseToJsonElement(file.readText())

    private inline fun <reified T> decode(file: File): T = MATERIALIZER_JSON.decodeFromString(file.readText())

    /**
     * Each `details/<lang>.json` is read separately, so that one malformed file is reported as
     * an error against that file alone, rather than hiding errors in the others.
     */
    private fun readDescriptionDetails(statusReporter: CompileStatusReporter, descriptionDir: File): Map<String, ResourceDescriptionItem> =
        File(descriptionDir, "details").takeIf { it.isDirectory }?.listFiles()
            ?.filter { it -> it.extension == "json" }
            ?.sortedBy { it -> it.name }
            ?.mapNotNull { file ->
                readSection(statusReporter, "$DESCRIPTION_DIR/details/${file.name}") { it ->
                    file.nameWithoutExtension to decode<DescriptionItemDto>(it).toResourceDescriptionItem(file.nameWithoutExtension)
                }
            }
            ?.toMap()
            ?: emptyMap()

    /**
     * Each `annotations/documentation/<lang>.json` (annotations keyed by path) is read separately,
     * as for [readDescriptionDetails]. The result is null if there are no annotations.
     */
    private fun readAnnotations(statusReporter: CompileStatusReporter): ResourceAnnotations? {
        val docFiles = File(archetypeDir, ANNOTATIONS_DOCUMENTATION_DIR).takeIf { it.isDirectory }?.listFiles()
            ?.filter { it -> it.extension == "json" }
            ?.sortedBy { it -> it.name }
            ?.takeIf { it -> it.isNotEmpty() }
            ?: return null
        return ResourceAnnotations().also { annotations ->
            docFiles.forEach { file ->
                readSection(statusReporter, "$ANNOTATIONS_DOCUMENTATION_DIR/${file.name}") { it ->
                    annotations.addAnnotationTable(decode<Map<String, Map<String, String>>>(it), file.nameWithoutExtension)
                }
            }
        }
    }

    private fun readTermDefinitions(termDefinitionsDir: File): Map<String, Map<String, TermDto>> =
        termDefinitionsDir.takeIf { it.isDirectory }?.listFiles()
            ?.filter { it -> it.extension == "json" }
            ?.associate { it -> it.nameWithoutExtension to decode<Map<String, TermDto>>(it) }
            ?: emptyMap()

    private fun readTermBindings(termBindingsDir: File): Map<String, Map<String, String>> =
        termBindingsDir.takeIf { it.isDirectory }?.listFiles()
            ?.filter { it -> it.extension == "json" }
            ?.associate { it -> it.nameWithoutExtension to decode<Map<String, String>>(it) }
            ?: emptyMap()

    private fun readValueSets(valueSetsFile: File): Map<String, ValueSetDto> =
        valueSetsFile.takeIf { it.isFile }?.let { decode<Map<String, ValueSetDto>>(it) } ?: emptyMap()

    companion object {
        const val METADATA_FILE: String = "metadata.json"
        const val LANGUAGE_FILE: String = "language.json"
        const val ANNOTATIONS_DOCUMENTATION_DIR: String = "annotations/documentation"
        const val DESCRIPTION_DIR: String = "description"
        const val TERMINOLOGY_DIR: String = "terminology"
        const val DEFINITION_FILE: String = "model/definition.cdl"
    }
}