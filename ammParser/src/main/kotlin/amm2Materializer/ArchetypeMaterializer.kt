package org.splashform.amm2Materializer

import org.splashform.aom2.model.archetype.RmOverlay
import org.splashform.adl2Common.ArchetypeEnv
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.antlr.v4.kotlinruntime.CharStreams
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.archetype.Template
import org.splashform.aom2.model.archetype.TemplateOverlay
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.common.AdlMessages
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.elParser.cadlReader.Cadl2Reader
import org.splashform.grammarUtils.logger.CompileStatusReporter
import org.splashform.resource.ResourceAnnotations
import org.splashform.resource.ResourceDescriptionItem
import java.io.File

/**
 * Materializer for one Archetype, Template or Template overlay.
 *
 * [path] is the path of the directory archetype_id/vN
 * [metatype] is the artefact metatype, e.g. "archetype" or "template"
 *
 * The materializer reads the shredded form of the archetype, and converts it into a real
 * [AuthoredArchetype] (or [Template]) object, or for a template overlay, a [TemplateOverlay].
 */
class ArchetypeMaterializer(metatype: String, path: String) {

    private val archetypeDir: File = File(path)

    private val metatype: String = metatype

    init {
        require(archetypeDir.isDirectory) { "not a shredded archetype directory: $path" }
    }

    /**
     * Reads every shredded file under [archetypeDir] and assembles a real [AuthoredArchetype] —
     * a [Template] if `metadata.json` says the artefact type is `template` — including
     * `model/definition.cdl`, parsed via [Cadl2Reader]/[Adl2Cadl2Listener] and built into a real
     * [CComplexObject] tree by [Cadl2BuilderVisitor]. `model/rules.el` stays unconverted for now
     * (see [Adl2RulesBuilderVisitor]'s class doc).
     *
     * Nothing here throws on bad archetype content: every failure (an unreadable or malformed
     * shredded file, cADL syntax errors, errors found while building the constraint tree) is
     * recorded in [statusReporter], and the result is null if any errors were recorded. Files
     * are grouped in [statusReporter] by their path relative to [archetypeDir].
     */
    fun materialize(statusReporter: CompileStatusReporter): AuthoredArchetype? {
        val parts = readCommonParts(statusReporter, null) ?: return null
        val languageDto = requireNotNull(parts.languageDto)
        val description = readSection(statusReporter, "$DESCRIPTION_DIR/description.json") { _ ->
            requireNotNull(parts.descriptionDto).toResourceDescription(languageDto.originalLanguage, parts.descriptionDetails)
        } ?: return null
        return readSection(statusReporter, METADATA_FILE) { _ ->
            materializeAuthoredArchetype(parts.metadata, languageDto, description, parts.terminology, parts.annotations).also { it ->
                it.definition = parts.definition
                it.rmOverlay = readRmOverlay(statusReporter)
                if (it is Template)
                    it.setOverlays(overlayIds())
            }
        }
    }

    /**
     * As for [materialize], for a template overlay, which has no `language.json`, `description/`
     * or `annotations/` of its own: [originalLanguage] is that of the owning template.
     */
    fun materializeOverlay(statusReporter: CompileStatusReporter, originalLanguage: String): TemplateOverlay? {
        val parts = readCommonParts(statusReporter, originalLanguage) ?: return null
        return readSection(statusReporter, METADATA_FILE) { _ ->
            materializeTemplateOverlay(parts.metadata, parts.terminology).also { it ->
                it.definition = parts.definition
                it.rmOverlay = readRmOverlay(statusReporter)
            }
        }
    }

    /** The rm_overlay section, from `rm_overlay.json`, if there is one. */
    private fun readRmOverlay(statusReporter: CompileStatusReporter): RmOverlay? =
        File(archetypeDir, RM_OVERLAY_FILE).takeIf { it -> it.isFile }?.let { _ ->
            readSection(statusReporter, RM_OVERLAY_FILE) { it -> materializeRmOverlay(readJsonObject(it)) }
        }

    /** Original language from `language.json`, or null (with errors in [statusReporter]) if it can't be read. */
    fun readOriginalLanguage(statusReporter: CompileStatusReporter): String? =
        readSection(statusReporter, LANGUAGE_FILE) { it -> decode<LanguageDto>(it).originalLanguage }

    /**
     * The languages of the artefact: its original language and those of its translations, from
     * its `language.json`; none if it has no such file (a template overlay) or it can't be read.
     */
    fun readLanguages(): Set<String> =
        File(archetypeDir, LANGUAGE_FILE).takeIf { it -> it.isFile }
            ?.let { it -> runCatching { decode<LanguageDto>(it) }.getOrNull() }
            ?.let { it -> setOf(it.originalLanguage) + it.translations.keys }
            ?: emptySet()

    /** The terminologies of the artefact's term bindings: the names of the files of its `terminology/term_bindings` directory. */
    fun readBindingTerminologies(): Set<String> =
        File(archetypeDir, "$TERMINOLOGY_DIR/$TERM_BINDINGS_DIR").listFiles()
            ?.filter { it -> it.isFile && it.extension == "json" }
            ?.mapTo(linkedSetOf()) { it -> it.nameWithoutExtension }
            ?: emptySet()

    /** Ids of the overlays of a template, from the `id` files under `overlays/`, in name order. */
    fun overlayIds(): List<String> =
        overlayDirs().map { it -> File(it, ID_FILE).readText().trim() }

    /** Version directories (`overlays/<overlay id root>/vN`) of the overlays of a template, in name order. */
    fun overlayDirs(): List<File> =
        File(archetypeDir, OVERLAYS_DIR).takeIf { it -> it.isDirectory }?.listFiles()
            ?.filter { it -> it.isDirectory }
            ?.sortedBy { it -> it.name }
            ?.flatMap { overlayRootDir ->
                overlayRootDir.listFiles()?.filter { it -> it.isDirectory && File(it, ID_FILE).isFile }?.sortedBy { it -> it.name } ?: emptyList()
            }
            ?: emptyList()

    /** Parts read by both [materialize] and [materializeOverlay]. */
    private class CommonParts(
        metadata: JsonObject,
        languageDto: LanguageDto?,
        descriptionDto: DescriptionDto?,
        descriptionDetails: Map<String, ResourceDescriptionItem>,
        annotations: ResourceAnnotations?,
        definition: CComplexObject,
        terminology: ArchetypeTerminology
    ) {
        val metadata: JsonObject = metadata
        val languageDto: LanguageDto? = languageDto
        val descriptionDto: DescriptionDto? = descriptionDto
        val descriptionDetails: Map<String, ResourceDescriptionItem> = descriptionDetails
        val annotations: ResourceAnnotations? = annotations
        val definition: CComplexObject = definition
        val terminology: ArchetypeTerminology = terminology
    }

    /**
     * Read the parts of the shredded artefact; if [overlayOriginalLanguage] is null, it is an
     * authored archetype or template, else a template overlay, with that original language.
     * Null if any errors were recorded.
     */
    private fun readCommonParts(statusReporter: CompileStatusReporter, overlayOriginalLanguage: String?): CommonParts? {
        val initialErrorCount = statusReporter.errorCount
        val isOverlay = overlayOriginalLanguage != null

        val metadata = readSection(statusReporter, METADATA_FILE) { it -> readJsonObject(it) } ?: return null
        val archetypeId = readSection(statusReporter, METADATA_FILE) { _ ->
            ArchetypeHrid.makeFromString(requireNotNull(metadata["id"]?.jsonPrimitive?.content) { "missing 'id'" })
        } ?: return null
        if (!ArchetypeEnv.hasModelForArchetypeId(archetypeId)) {
            statusReporter.reportError(metatype, METADATA_FILE, 0, AdlMessages.message("materialise_e3", archetypeId.physicalId))
            return null
        }
        val bmmModel = ArchetypeEnv.modelForArchetypeId(archetypeId)

        val languageDto = if (isOverlay) null else readSection(statusReporter, LANGUAGE_FILE) { it -> decode<LanguageDto>(it) }
        val descriptionDto = if (isOverlay) null else readSection(statusReporter, "$DESCRIPTION_DIR/description.json") { it -> decode<DescriptionDto>(it) }
        val descriptionDetails = if (isOverlay) emptyMap() else readDescriptionDetails(statusReporter, File(archetypeDir, DESCRIPTION_DIR))
        val annotations = if (isOverlay) null else readAnnotations(statusReporter)
        val definition = parseDefinition(statusReporter, bmmModel)

        val termDefinitions = readSection(statusReporter, "$TERMINOLOGY_DIR/term_definitions") { it -> readTermDefinitions(it) }
        val termBindings = readSection(statusReporter, "$TERMINOLOGY_DIR/$TERM_BINDINGS_DIR") { it -> readTermBindings(it) }
        val valueSets = readSection(statusReporter, "$TERMINOLOGY_DIR/value_sets.json") { it -> readValueSets(it) }

        val originalLanguage = overlayOriginalLanguage ?: languageDto?.originalLanguage
        if (originalLanguage == null || !isOverlay && descriptionDto == null || definition == null ||
            termDefinitions == null || termBindings == null || valueSets == null || statusReporter.errorCount > initialErrorCount
        ) {
            return null
        }

        val terminology = readSection(statusReporter, TERMINOLOGY_DIR) { _ ->
            materializeTerminology(
                originalLanguage = originalLanguage,
                conceptCode = definition.nodeId,
                termDefinitions = termDefinitions,
                termBindings = termBindings,
                valueSets = valueSets
            )
        } ?: return null

        return CommonParts(metadata, languageDto, descriptionDto, descriptionDetails, annotations, definition, terminology)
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
            ?.associate { it -> it.nameWithoutExtension to decode<Map<String, Map<String, String>>>(it).mapValues { (_, items) -> TermDto.fromItems(items) } }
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
        const val TERM_BINDINGS_DIR: String = "term_bindings"
        const val DEFINITION_FILE: String = "model/definition.cdl"
        const val RM_OVERLAY_FILE: String = "rm_overlay.json"
        const val ID_FILE: String = "id"
        const val OVERLAYS_DIR: String = "overlays"
    }
}