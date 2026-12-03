package org.splashform.adl14Converter

import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.terminology.TerminologyAccess
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

/**
 * The result of one of the conversions of a repository, of one kind of source ([noun], e.g.
 * `archetypes`) by one algorithm ([title], e.g. `ADL 1.4 archetype conversion`): the counts,
 * and the messages of each source with any, by source file (relative to `adl14/`); written to
 * a log of its own (see [logText]).
 */
class Adl14ConversionReport(title: String, noun: String, logFile: String, countsSpecialised: Boolean = false) {

    val title: String = title

    val noun: String = noun

    /** The log of the conversion, relative to the repository (e.g. [Adl14RepositoryConverter.ARCHETYPE_LOG_FILE]). */
    val logFile: String = logFile

    /** True if the statistics count the specialised sources converted (archetypes). */
    val countsSpecialised: Boolean = countsSpecialised

    var sourceFiles: Int = 0

    var converted: Int = 0

    var convertedSpecialised: Int = 0

    /** The sources not converted (errors), by source file. */
    val failures: MutableMap<String, List<Adl14ConversionMessage>> = sortedMapOf()

    /**
     * The messages of the sources converted, by source file: warnings, and the errors of the
     * sources converted with errors (see [withErrors]).
     */
    val warnings: MutableMap<String, List<Adl14ConversionMessage>> = sortedMapOf()

    /**
     * The errors of the sources converted with errors (e.g. a template, some of whose included
     * archetypes were not found, and left out), by source file.
     */
    val withErrors: Map<String, List<Adl14ConversionMessage>>
        get() = warnings.mapValues { (_, messages) -> messages.filter { it -> it.isError } }.filterValues { it -> it.isNotEmpty() }

    /** The warnings of the sources converted (not their errors), by source file. */
    val warningsOnly: Map<String, List<Adl14ConversionMessage>>
        get() = warnings.mapValues { (_, messages) -> messages.filter { it -> !it.isError } }.filterValues { it -> it.isNotEmpty() }

    /** The statistics of the conversion, on one line. */
    val statistics: String
        get() = "$converted of $sourceFiles $noun converted" + (if (countsSpecialised) " ($convertedSpecialised specialised)" else "") +
            ", ${withErrors.size} with errors, ${failures.size} not converted"

    /**
     * The text of the log of this conversion, run at [time] (e.g. `2026-04-01T13:20:01`): the
     * time, the title and the statistics, then the sources not converted, those converted with
     * errors, and the warnings, with their messages.
     */
    fun logText(time: String): String = buildString {
        appendLine("$time $title: $statistics")
        section("not converted", failures)
        section("converted with errors", withErrors)
        section("warnings", warningsOnly)
    }

    private fun StringBuilder.section(title: String, messages: Map<String, List<Adl14ConversionMessage>>) {
        if (messages.isEmpty()) return
        appendLine()
        appendLine("---------- $title ----------")
        messages.forEach { (file, list) ->
            appendLine(file)
            list.forEach { it -> appendLine("    $it") }
        }
    }
}

/**
 * The result of converting a repository: the reports of the conversion of its [archetypes] and
 * of its OET [templates] and its Archetype Designer [adJsonTemplates] (see [Adl14ConversionReport]), and the
 * conversions of the artefacts.
 */
class Adl14RepositoryConversionSummary {

    val archetypes: Adl14ConversionReport =
        Adl14ConversionReport("ADL 1.4 archetype conversion", "archetypes", Adl14RepositoryConverter.ARCHETYPE_LOG_FILE, countsSpecialised = true)

    val templates: Adl14ConversionReport = Adl14ConversionReport("OET template conversion", "templates", Adl14RepositoryConverter.OET_LOG_FILE)

    val adJsonTemplates: Adl14ConversionReport =
        Adl14ConversionReport("Archetype Designer (.t.json) template conversion", "templates", Adl14RepositoryConverter.TJSON_LOG_FILE)

    /** The reports of the conversions run (that of the templates only if they were converted). */
    val reports: List<Adl14ConversionReport>
        get() = listOf(archetypes) + listOfNotNull(templates.takeIf { _ -> templates.sourceFiles > 0 }, adJsonTemplates.takeIf { _ -> adJsonTemplates.sourceFiles > 0 })

    /** The sources not converted, of all the conversions, by source file. */
    val failures: Map<String, List<Adl14ConversionMessage>>
        get() = archetypes.failures + templates.failures + adJsonTemplates.failures

    /** The messages of the sources converted, of all the conversions, by source file. */
    val warnings: Map<String, List<Adl14ConversionMessage>>
        get() = archetypes.warnings + templates.warnings + adJsonTemplates.warnings

    /** The errors of the sources converted with errors, of all the conversions, by source file. */
    val withErrors: Map<String, List<Adl14ConversionMessage>>
        get() = archetypes.withErrors + templates.withErrors + adJsonTemplates.withErrors

    /**
     * The conversions of the artefacts converted (their sources and messages), by artefact (an
     * archetype by its id; a template, with its overlays, by the template's id), written to
     * [Adl14ConversionMessageFile].
     */
    val artefactConversions: MutableMap<String, Adl14ArtefactConversion> = sortedMapOf()

    /** When the conversion was run, to the second. */
    var time: LocalDateTime = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)

    /** The statistics of the conversions run, on one line. */
    val statistics: String
        get() = reports.joinToString("; ") { it -> it.statistics }

    /** The time of the conversion, as in the logs (e.g. `2026-04-01T13:20:01`). */
    val timeText: String
        get() = time.format(TIME_FORMAT)
}

/**
 * Converts the ADL 1.4 archetypes of the repository at [repoDir] (`.adl` files under `adl14/`)
 * to legacy ADL 2 (Task16): each archetype is converted by [Adl14ArchetypeConverter], a
 * specialised archetype after its parent, and written to `adl2/`, at the same relative path as
 * its source, as `<id>.adls`. The `.adls` files already under `adl2/` are removed first, since
 * `adl2/` is the output of the conversion. The repository's `_repo.json` is given
 * `"id_coding": "adl14"` (the coding of the output, converted by the shredder), if it has no
 * `id_coding`. The log of each conversion (see [Adl14ConversionReport.logText]) replaces that
 * of the previous one: [ARCHETYPE_LOG_FILE] for the archetypes, [OET_LOG_FILE] for the OET templates,
 * [TJSON_LOG_FILE] for the Archetype Designer (`.t.json`) templates; their statistics are appended to
 * [HISTORY_FILE], one line per conversion. The templates are converted on the conversions of the
 * archetypes: the OET ones by [OetTemplateConverter], the `.t.json` ones by [AdJsonTemplateConverter],
 * all their ids reserved first (see [TemplateConversionContext]).
 *
 * The reference models must be loaded (see [ArchetypeEnv.loadReferenceModels]).
 */
class Adl14RepositoryConverter(repoDir: File, terminologyAccess: TerminologyAccess?) {

    companion object {
        const val SOURCE_DIR: String = "adl14"
        const val TARGET_DIR: String = "adl2"
        const val REPOSITORY_FILE: String = "_repo.json"
        /** The log of the last conversion of the ADL 1.4 archetypes. */
        const val ARCHETYPE_LOG_FILE: String = "logs/adl14_archetype_conversion.txt"

        /** The log of the last conversion of the OET templates. */
        const val OET_LOG_FILE: String = "logs/oet_template_conversion.txt"

        /** The log of the last conversion of the `.t.json` templates (by their converter, to come). */
        const val TJSON_LOG_FILE: String = "logs/tjson_template_conversion.txt"

        /** The statistics of every conversion, one line each, appended. */
        const val HISTORY_FILE: String = "logs/conversion_history.txt"

        /** An ADL 2 (or ADL 1.4) code in a message, not part of a longer word or id. */
        private val MESSAGE_CODE_REGEX: Regex = Regex("""(?<![A-Za-z0-9_.-])(?:id|at|ac)[0-9]+(?:\.[0-9]+)*(?![A-Za-z0-9_-])""")

        /** The directory of the logs. */
        const val LOGS_DIR: String = "logs"
        const val SOURCE_EXTENSION: String = "adl"
        const val TEMPLATE_EXTENSION: String = "oet"
        const val TARGET_EXTENSION: String = "adls"
        const val STEP_READING: String = "Reading the archetypes"
        const val STEP_CONVERTING: String = "Converting the archetypes"
        const val STEP_TEMPLATES: String = "Converting the templates"
        const val STEP_AD_TEMPLATES: String = "Converting the .t.json templates"

        /** The extension of the Archetype Designer templates (`.t.json`). */
        const val AD_TEMPLATE_EXTENSION: String = "t.json"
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
    fun convert(convertTemplates: Boolean = true, convertAdTemplates: Boolean = true, onProgress: (String, Int, Int) -> Unit = { _, _, _ -> }): Adl14RepositoryConversionSummary {
        require(isValid) { "not a repository with $SOURCE_DIR/ and $REPOSITORY_FILE: $repoDir" }
        val summary = Adl14RepositoryConversionSummary()
        val files = sourceFiles()
        summary.archetypes.sourceFiles = files.size

        // read all, by archetype id
        val sources = linkedMapOf<String, Pair<File, Adl14Source>>()
        files.forEachIndexed { index, file ->
            onProgress(STEP_READING, index, files.size)
            val (source, errors) = Adl14Reader.readText(file.readText(), file.name)
            when {
                errors.hasErrors() -> summary.archetypes.failures[relativePath(file)] =
                    errors.errors().map { it -> Adl14ConversionMessage(true, it.qualifiedMessage()) }
                sources.containsKey(source.archetypeId) -> summary.archetypes.failures[relativePath(file)] =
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
            // the messages with the ADL 1.4 codes of their ADL 2 codes
            val messages = withAdl14Codes(result.messages.messages, emptyMap(), result.lineageCodeMaps)
            if (text == null || result.messages.hasErrors) {
                summary.archetypes.failures[path] = messages.filter { it -> it.isError }
                return@forEach
            }
            val target = File(File(targetDir, file.parentFile.relativeTo(sourceDir).path), result.archetype!!.archetypeId.physicalId + "." + TARGET_EXTENSION)
            target.parentFile.mkdirs()
            target.writeText(text)
            summary.archetypes.converted++
            if (source.parentId != null) summary.archetypes.convertedSpecialised++
            messages.takeIf { it -> it.isNotEmpty() }?.let { it -> summary.archetypes.warnings[path] = it }
            val archetypeId = result.archetype!!.archetypeId.physicalId
            summary.artefactConversions[archetypeId] = Adl14ArtefactConversion(repoPath(file), summary.timeText,
                messages.map { it -> Adl14ArtefactMessage(archetypeId, it.isError, it.text) })
        }

        // the templates, on the conversions of the archetypes
        val templateContext = TemplateConversionContext(conversions.filterValues { it -> it.archetype != null }, terminologyAccess)
        val oetConverter = OetTemplateConverter(templateContext)
        val adConverter = AdJsonTemplateConverter(templateContext)
        val oetFiles = if (convertTemplates) templateFiles() else emptyList()
        val adFiles = if (convertAdTemplates) adJsonTemplateFiles() else emptyList()
        summary.templates.sourceFiles = oetFiles.size
        summary.adJsonTemplates.sourceFiles = adFiles.size
        // all read first, so that the ids of all the templates are reserved before overlays are named
        val oets = oetFiles.associateWith { it -> runCatching { OetReader.read(it) } }
        val ads = adFiles.associateWith { it -> runCatching { AdJsonReader.read(it) } }
        templateContext.reserveTemplateNames(oets.values.mapNotNull { it -> it.getOrNull()?.name })
        adConverter.reserve(ads.values.mapNotNull { it -> it.getOrNull() })
        // the template files written, by template id, so that two templates with the same id are found
        val written = mutableMapOf<String, String>()
        oetFiles.forEachIndexed { index, file ->
            onProgress(STEP_TEMPLATES, index, oetFiles.size)
            convertTemplate(file, summary.templates, summary, written) { oetConverter.convert(oets.getValue(file).getOrThrow()) }
        }
        adFiles.forEachIndexed { index, file ->
            onProgress(STEP_AD_TEMPLATES, index, adFiles.size)
            convertTemplate(file, summary.adJsonTemplates, summary, written) { adConverter.convert(ads.getValue(file).getOrThrow()) }
        }

        markAdl14Coded()
        writeLogs(summary, convertTemplates, convertAdTemplates)
        Adl14ConversionMessageFile.write(repoDir, summary.timeText, summary.artefactConversions)
        return summary
    }

    /**
     * Convert the template [file] by [convert], writing it to `adl2/` (unless a template with its
     * id was written already, in [written]), and recording the result in [report] and [summary].
     */
    private fun convertTemplate(file: File, report: Adl14ConversionReport, summary: Adl14RepositoryConversionSummary,
                                written: MutableMap<String, String>, convert: () -> OetConversion) {
        val path = relativePath(file)
        val result = try {
            convert()
        } catch (e: Exception) {
            report.failures[path] = listOf(Adl14ConversionMessage(true, "not read: ${e.message}"))
            return
        }
        val text = result.legacyAdl2()
        val template = result.template
        // the messages with the ADL 1.4 codes of their ADL 2 codes, of the artefact each is about
        val messages = withAdl14Codes(result.messages.messages, result.codeMaps, template?.let { it -> result.codeMaps[it.archetypeId.physicalId] } ?: emptyList())
        if (text == null || template == null) {
            report.failures[path] = messages.filter { it -> it.isError }
            return
        }
        val id = template.archetypeId.physicalId
        written[id]?.let { other ->
            report.failures[path] = listOf(Adl14ConversionMessage(true, "template id $id already made from $other; not written"))
            return
        }
        written[id] = path
        val target = File(File(targetDir, file.parentFile.relativeTo(sourceDir).path), id + "." + TARGET_EXTENSION)
        target.parentFile.mkdirs()
        target.writeText(text)
        report.converted++
        messages.takeIf { it -> it.isNotEmpty() }?.let { it -> report.warnings[path] = it }
        summary.artefactConversions[id] = Adl14ArtefactConversion(repoPath(file), summary.timeText,
            artefactMessages(messages, id, result.overlays.map { it -> it.archetypeId.physicalId }))
    }

    /**
     * [messages] with the ADL 2 codes in their texts given with their ADL 1.4 codes, e.g.
     * `at0021.1 (id22.1)`: from the code maps (ADL 2 to ADL 1.4) of the artefact each is about, in
     * [codeMaps] by the artefact id at its start (`<id>: ...`), else [defaultMaps]. An id code with
     * no ADL 1.4 code recorded is given its computed one; an at- or ac-code with none is left as it
     * is (it may be an ADL 1.4 code).
     */
    private fun withAdl14Codes(messages: List<Adl14ConversionMessage>, codeMaps: Map<String, List<Map<String, String>>>,
                               defaultMaps: List<Map<String, String>>): List<Adl14ConversionMessage> =
        messages.map { message ->
            val maps = codeMaps[message.text.substringBefore(": ")] ?: defaultMaps
            val text = MESSAGE_CODE_REGEX.replace(message.text) { match ->
                val code = match.value
                val legacy = maps.firstNotNullOfOrNull { it -> it[code] }
                    ?: if (code.startsWith(Adl2TermCodeTools.ID_CODE_LEADER)) Adl2TermCodeTools.adl2CodeToAdl14Code(code) else null
                if (legacy == null || legacy == code) code else "$legacy ($code)"
            }
            if (text == message.text) message else Adl14ConversionMessage(message.isError, text)
        }

    /**
     * Write the logs of the conversions of [summary] (of the OET templates, if [convertTemplates];
     * of the `.t.json` templates, if [convertAdTemplates]), each replacing that of the previous
     * conversion, and append their statistics to the history.
     */
    private fun writeLogs(summary: Adl14RepositoryConversionSummary, convertTemplates: Boolean, convertAdTemplates: Boolean) {
        val logs = (listOf(summary.archetypes) + listOfNotNull(summary.templates.takeIf { _ -> convertTemplates },
            summary.adJsonTemplates.takeIf { _ -> convertAdTemplates })).map { it -> it.logFile to it }
        logs.forEach { (path, report) ->
            File(repoDir, path).also { it -> it.parentFile.mkdirs() }.writeText(report.logText(summary.timeText))
        }
        File(repoDir, HISTORY_FILE).appendText(logs.joinToString("") { (_, report) -> "${summary.timeText} ${report.title}: ${report.statistics}\n" })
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

    /** The Archetype Designer template files of the repository (`adl14/**/*.t.json`), in order of path. */
    fun adJsonTemplateFiles(): List<File> = sourceDir.walkTopDown().filter { it -> it.isFile && it.name.endsWith(".$AD_TEMPLATE_EXTENSION") }.sorted().toList()
}
