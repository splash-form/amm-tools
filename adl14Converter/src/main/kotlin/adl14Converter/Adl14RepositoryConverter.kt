package org.splashform.adl14Converter

import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.terminology.TerminologyAccess
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

/** The result of converting a repository: the counts, and the messages of each archetype with any, by source file. */
class Adl14RepositoryConversionSummary {

    var sourceFiles: Int = 0

    var converted: Int = 0

    var convertedSpecialised: Int = 0

    var templateFiles: Int = 0

    var templatesConverted: Int = 0

    /** The archetypes not converted (errors), by source file (relative to `adl14/`). */
    val failures: MutableMap<String, List<Adl14ConversionMessage>> = sortedMapOf()

    /**
     * The messages of the archetypes and templates converted, by source file (relative to
     * `adl14/`): warnings, and the errors of the templates converted with errors (see [withErrors]).
     */
    val warnings: MutableMap<String, List<Adl14ConversionMessage>> = sortedMapOf()

    /**
     * The errors of the sources converted with errors (e.g. a template, some of whose included
     * archetypes were not found, and left out), by source file.
     */
    val withErrors: Map<String, List<Adl14ConversionMessage>>
        get() = warnings.mapValues { (_, messages) -> messages.filter { it -> it.isError } }.filterValues { it -> it.isNotEmpty() }

    /**
     * The conversions of the artefacts converted (their sources and messages), by artefact (an
     * archetype by its id; a template, with its overlays, by the template's id), written to
     * [Adl14ConversionMessageFile].
     */
    val artefactConversions: MutableMap<String, Adl14ArtefactConversion> = sortedMapOf()

    /** When the conversion was run, to the second. */
    var time: LocalDateTime = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)

    /** The statistics of the conversion, on one line. */
    val statistics: String
        get() = "$converted of $sourceFiles archetypes converted ($convertedSpecialised specialised), " +
            "$templatesConverted of $templateFiles templates converted (${withErrors.size} with errors), ${failures.size} not converted"

    /** The time of the conversion, as in the log (e.g. `2026-04-01T13:20:01`). */
    val timeText: String
        get() = time.format(TIME_FORMAT)

    /**
     * The entry of this conversion in the log [Adl14RepositoryConverter.LOG_FILE]: the time (e.g.
     * `2026-04-01T13:20:01`) and the statistics, then the sources not converted, those converted
     * with errors, and the warnings, with their messages.
     */
    fun logEntry(): String = buildString {
        appendLine("$timeText ADL 1.4 conversion: $statistics")
        if (failures.isNotEmpty()) {
            appendLine()
            appendLine("---------- not converted ----------")
            failures.forEach { (file, messages) ->
                appendLine(file)
                messages.forEach { it -> appendLine("    $it") }
            }
        }
        val errors = withErrors
        if (errors.isNotEmpty()) {
            appendLine()
            appendLine("---------- converted with errors ----------")
            errors.forEach { (file, messages) ->
                appendLine(file)
                messages.forEach { it -> appendLine("    $it") }
            }
        }
        val warningsOnly = warnings.mapValues { (_, messages) -> messages.filter { it -> !it.isError } }.filterValues { it -> it.isNotEmpty() }
        if (warningsOnly.isNotEmpty()) {
            appendLine()
            appendLine("---------- warnings ----------")
            warningsOnly.forEach { (file, messages) ->
                appendLine(file)
                messages.forEach { it -> appendLine("    $it") }
            }
        }
    }
}

/**
 * Converts the ADL 1.4 archetypes of the repository at [repoDir] (`.adl` files under `adl14/`)
 * to legacy ADL 2 (Task16): each archetype is converted by [Adl14ArchetypeConverter], a
 * specialised archetype after its parent, and written to `adl2/`, at the same relative path as
 * its source, as `<id>.adls`. The `.adls` files already under `adl2/` are removed first, since
 * `adl2/` is the output of the conversion. The repository's `_repo.json` is given
 * `"id_coding": "adl14"` (the coding of the output, converted by the shredder), if it has no
 * `id_coding`; and the entry of the conversion (see [Adl14RepositoryConversionSummary.logEntry])
 * is appended to the log [LOG_FILE].
 *
 * The reference models must be loaded (see [ArchetypeEnv.loadReferenceModels]).
 */
class Adl14RepositoryConverter(repoDir: File, terminologyAccess: TerminologyAccess?) {

    companion object {
        const val SOURCE_DIR: String = "adl14"
        const val TARGET_DIR: String = "adl2"
        const val REPOSITORY_FILE: String = "_repo.json"
        const val LOG_FILE: String = "logs/adl14_conversion.txt"
        const val SOURCE_EXTENSION: String = "adl"
        const val TEMPLATE_EXTENSION: String = "oet"
        const val TARGET_EXTENSION: String = "adls"
        const val STEP_READING: String = "Reading the archetypes"
        const val STEP_CONVERTING: String = "Converting the archetypes"
        const val STEP_TEMPLATES: String = "Converting the templates"
        private const val ID_CODING_KEY: String = "id_coding"
        private const val ADL14_CODING: String = "adl14"
    }

    val repoDir: File = repoDir

    private val terminologyAccess: TerminologyAccess? = terminologyAccess

    val sourceDir: File
        get() = File(repoDir, SOURCE_DIR)

    val targetDir: File
        get() = File(repoDir, TARGET_DIR)

    /** True if [repoDir] is a repository with ADL 1.4 sources. */
    val isValid: Boolean
        get() = sourceDir.isDirectory && File(repoDir, REPOSITORY_FILE).isFile

    /**
     * Convert the repository: its archetypes, and its `.oet` templates if [convertTemplates].
     * [onProgress] is told of the step under way (e.g. "Reading"), and how many of its items are
     * done, of how many.
     */
    fun convert(convertTemplates: Boolean = true, onProgress: (String, Int, Int) -> Unit = { _, _, _ -> }): Adl14RepositoryConversionSummary {
        require(isValid) { "not a repository with $SOURCE_DIR/ and $REPOSITORY_FILE: $repoDir" }
        val summary = Adl14RepositoryConversionSummary()
        val files = sourceFiles()
        summary.sourceFiles = files.size

        // read all, by archetype id
        val sources = linkedMapOf<String, Pair<File, Adl14Source>>()
        files.forEachIndexed { index, file ->
            onProgress(STEP_READING, index, files.size)
            val (source, errors) = Adl14Reader.readText(file.readText(), file.name)
            when {
                errors.hasErrors() -> summary.failures[relativePath(file)] =
                    errors.errors().map { it -> Adl14ConversionMessage(true, it.qualifiedMessage()) }
                sources.containsKey(source.archetypeId) -> summary.failures[relativePath(file)] =
                    listOf(Adl14ConversionMessage(true, "duplicate archetype id ${source.archetypeId} (also in ${relativePath(sources.getValue(source.archetypeId).first)})"))
                else -> sources[source.archetypeId] = Pair(file, source)
            }
        }

        // convert, parents first
        val conversions = mutableMapOf<String, Adl14Conversion>()
        fun conversion(id: String, lineage: Set<String>): Adl14Conversion? = conversions[id] ?: sources[id]?.let { (_, source) ->
            val parentId = source.parentId
            val parent = if (parentId != null && parentId !in lineage) conversion(parentId, lineage + id) else null
            convertOne(id, source, parent).also { it -> conversions[id] = it }
        }

        targetDir.walkTopDown().filter { it -> it.isFile && it.extension == TARGET_EXTENSION }.forEach { it -> it.delete() }
        var done = 0
        sources.forEach { (id, pair) ->
            onProgress(STEP_CONVERTING, done++, sources.size)
            val (file, source) = pair
            val result = conversion(id, setOf(id)) ?: return@forEach
            val text = if (result.messages.hasErrors) null else result.legacyAdl2()
            val path = relativePath(file)
            if (text == null || result.messages.hasErrors) {
                summary.failures[path] = result.messages.messages.filter { it -> it.isError }
                return@forEach
            }
            val target = File(File(targetDir, file.parentFile.relativeTo(sourceDir).path), result.archetype!!.archetypeId.physicalId + "." + TARGET_EXTENSION)
            target.parentFile.mkdirs()
            target.writeText(text)
            summary.converted++
            if (source.parentId != null) summary.convertedSpecialised++
            result.messages.messages.takeIf { it -> it.isNotEmpty() }?.let { it -> summary.warnings[path] = it }
            val archetypeId = result.archetype!!.archetypeId.physicalId
            summary.artefactConversions[archetypeId] = Adl14ArtefactConversion(repoPath(file), summary.timeText,
                result.messages.messages.map { it -> Adl14ArtefactMessage(archetypeId, it.isError, it.text) })
        }

        // the templates, on the conversions of the archetypes
        val templateConverter = OetTemplateConverter(conversions.filterValues { it -> it.archetype != null }, terminologyAccess)
        val templateFiles = if (convertTemplates) templateFiles() else emptyList()
        summary.templateFiles = templateFiles.size
        // all read first, so that the ids of all the templates are reserved before overlays are named
        val oets = templateFiles.associateWith { it -> runCatching { OetReader.read(it) } }
        templateConverter.reserveTemplateNames(oets.values.mapNotNull { it -> it.getOrNull()?.name })
        templateFiles.forEachIndexed { index, file ->
            onProgress(STEP_TEMPLATES, index, templateFiles.size)
            val path = relativePath(file)
            val result = try {
                templateConverter.convert(oets.getValue(file).getOrThrow())
            } catch (e: Exception) {
                summary.failures[path] = listOf(Adl14ConversionMessage(true, "not read: ${e.message}"))
                return@forEachIndexed
            }
            val text = result.legacyAdl2()
            val template = result.template
            if (text == null || template == null) {
                summary.failures[path] = result.messages.messages.filter { it -> it.isError }
                return@forEachIndexed
            }
            val target = File(File(targetDir, file.parentFile.relativeTo(sourceDir).path), template.archetypeId.physicalId + "." + TARGET_EXTENSION)
            target.parentFile.mkdirs()
            target.writeText(text)
            summary.templatesConverted++
            result.messages.messages.takeIf { it -> it.isNotEmpty() }?.let { it -> summary.warnings[path] = it }
            summary.artefactConversions[template.archetypeId.physicalId] = Adl14ArtefactConversion(repoPath(file), summary.timeText,
                artefactMessages(result.messages.messages, template.archetypeId.physicalId, result.overlays.map { it -> it.archetypeId.physicalId }))
        }

        markAdl14Coded()
        File(repoDir, LOG_FILE).also { it -> it.parentFile.mkdirs() }.let { log ->
            log.appendText((if (log.length() > 0) "\n" else "") + summary.logEntry())
        }
        Adl14ConversionMessageFile.write(repoDir, summary.timeText, summary.artefactConversions)
        return summary
    }

    /**
     * The [messages] of the conversion of the template [templateId], each of the artefact it is
     * about: an overlay (of [overlayIds]) or the template, named at its start (`<id>: ...`, which
     * is removed); else the template.
     */
    private fun artefactMessages(messages: List<Adl14ConversionMessage>, templateId: String, overlayIds: List<String>): List<Adl14ArtefactMessage> =
        messages.map { message ->
            val artefactId = (overlayIds + templateId).firstOrNull { it -> message.text.startsWith("$it: ") }
            Adl14ArtefactMessage(artefactId ?: templateId, message.isError, artefactId?.let { it -> message.text.removePrefix("$it: ") } ?: message.text)
        }

    private fun convertOne(id: String, source: Adl14Source, parent: Adl14Conversion?): Adl14Conversion {
        val hrid = runCatching { ArchetypeHrid.makeFromString("$id.0.0") }.getOrNull()
        if (hrid == null || !ArchetypeEnv.hasModelForArchetypeId(hrid)) {
            val messages = Adl14ConversionMessages().also { it -> it.error("no reference model for $id") }
            return Adl14Conversion(null, emptyMap(), messages)
        }
        return Adl14ArchetypeConverter(ArchetypeEnv.modelForArchetypeId(hrid), terminologyAccess).convert(source, parent)
    }

    /** Add `"id_coding": "adl14"` to the repository's `_repo.json`, if it has no `id_coding`. */
    private fun markAdl14Coded() {
        val file = File(repoDir, REPOSITORY_FILE)
        val text = file.readText()
        if (!text.contains("\"$ID_CODING_KEY\""))
            file.writeText(text.trimEnd().removeSuffix("}").trimEnd() + ",\n    \"$ID_CODING_KEY\": \"$ADL14_CODING\"\n}\n")
    }

    private fun relativePath(file: File): String = file.relativeTo(sourceDir).path

    /** The path of [file] relative to the repository, e.g. `adl14/local/templates/composition/Vital signs.oet`. */
    private fun repoPath(file: File): String = file.relativeTo(repoDir).path

    /** The ADL 1.4 archetype source files of the repository (`adl14/**/*.adl`), in order of path. */
    fun sourceFiles(): List<File> = sourceDir.walkTopDown().filter { it -> it.isFile && it.extension == SOURCE_EXTENSION }.sorted().toList()

    /** The OET template files of the repository (`adl14/**/*.oet`), in order of path. */
    fun templateFiles(): List<File> = sourceDir.walkTopDown().filter { it -> it.isFile && it.extension == TEMPLATE_EXTENSION }.sorted().toList()
}
