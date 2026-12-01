package org.splashform.amm2Materializer

import java.io.File

// ---- TODOs ----

/** The sections of an archetype in which [ArchetypeTodo]s are found. */
enum class ArchetypeSection {
    LANGUAGE,
    DESCRIPTION,
    DEFINITION,
    TERMINOLOGY,
    ANNOTATIONS
}

/**
 * A `TODO` or `FIXME` ([tag]), with the [text] after it on its line, in [section] of the shredded
 * form of an archetype: in a text item at [location] (e.g. `description.details[en].purpose`,
 * `terminology.term_definitions[en][id3].description`), or in a comment of the definition
 * (`definition.cdl`), on [line] (1-based; 0 in a text item), at the node [nodeId] (that of the
 * nearest node id at or above it; null if none), its [location] then `definition`.
 */
data class ArchetypeTodo(val tag: String, val text: String, val section: ArchetypeSection, val location: String, val line: Int = 0, val nodeId: String? = null)

/** A section of the shredded form of an archetype, or part of one, whose texts may have TODOs and FIXMEs. */
interface TodoSearchable {

    /** The TODOs and FIXMEs of the texts of this, at [location] (to which the names of its items are appended). */
    fun todos(location: String): List<ArchetypeTodo>
}

/** The tags of [ArchetypeTodo]s. */
val ARCHETYPE_TODO_TAGS: List<String> = listOf("TODO", "FIXME")

private val TODO_PATTERN: Regex = Regex("""\b(TODO|FIXME)\b[\s:.\-]*(.*)""")

/** The TODOs and FIXMEs of [text] (one per line that has one), in [section], at [location]; none if null. */
fun textTodos(text: String?, section: ArchetypeSection, location: String): List<ArchetypeTodo> =
    text?.lines()?.mapNotNull { line ->
        TODO_PATTERN.find(line)?.let { it -> ArchetypeTodo(it.groupValues[1], it.groupValues[2].trim(), section, location) }
    } ?: emptyList()

/** The TODOs and FIXMEs of the texts of [items], each at `location[key]`; none if null. */
fun mapTodos(items: Map<String, String>?, section: ArchetypeSection, location: String): List<ArchetypeTodo> =
    items?.flatMap { (key, it) -> textTodos(it, section, "$location[$key]") } ?: emptyList()

/**
 * The TODOs and FIXMEs of the comments (`-- ...`, not in a string) of the cADL [text] of a
 * definition, with their lines, and the node id nearest at or above each.
 */
fun cdlTodos(text: String): List<ArchetypeTodo> {
    val result = mutableListOf<ArchetypeTodo>()
    var nodeId: String? = null
    text.lines().forEachIndexed { index, line ->
        val code = codePart(line)
        NODE_ID_PATTERN.find(code)?.let { it -> nodeId = it.groupValues[1] }
        val comment = line.substring(code.length).removePrefix(CADL_COMMENT_START)
        textTodos(comment, ArchetypeSection.DEFINITION, DEFINITION_LOCATION).forEach { it ->
            result.add(it.copy(line = index + 1, nodeId = nodeId))
        }
    }
    return result
}

/** [line] up to its comment (`--` not in a string), if any. */
private fun codePart(line: String): String {
    var inString = false
    var i = 0
    while (i < line.length) {
        val c = line[i]
        when {
            c == '\\' && inString -> i++
            c == '"' -> inString = !inString
            !inString && line.startsWith(CADL_COMMENT_START, i) -> return line.substring(0, i)
        }
        i++
    }
    return line
}

private const val CADL_COMMENT_START: String = "--"
private val NODE_ID_PATTERN: Regex = Regex("""\[(id[0-9.]+)""")

/** The [ArchetypeTodo.location] of the TODOs of the definition. */
const val DEFINITION_LOCATION: String = "definition"

// ---- Finder ----

/**
 * Finds the TODOs and FIXMEs of the shredded form of an archetype, template or template overlay
 * (its version directory, e.g. `.../openEHR-EHR-OBSERVATION.x/v1`; that of a template, not those
 * of its overlays, which are under it): in the texts that can be translated (the description,
 * the translations, the terms, the annotations), through the [TodoSearchable] DTOs of its files,
 * and in the comments of its definition. A file that cannot be read is passed over (the compiler
 * reports it).
 */
object ShreddedTodoFinder {

    fun todos(archetypeDir: File): List<ArchetypeTodo> = buildList {
        addAll(section(archetypeDir, ArchetypeMaterializer.LANGUAGE_FILE) { it -> decode<LanguageDto>(it).todos("language") })
        addAll(section(archetypeDir, "${ArchetypeMaterializer.DESCRIPTION_DIR}/description.json") { it -> decode<DescriptionDto>(it).todos("description") })
        jsonFiles(File(archetypeDir, "${ArchetypeMaterializer.DESCRIPTION_DIR}/details")).forEach { file ->
            addAll(section(file) { it -> decode<DescriptionItemDto>(it).todos("description.details[${file.nameWithoutExtension}]") })
        }
        addAll(section(archetypeDir, ArchetypeMaterializer.DEFINITION_FILE) { it -> cdlTodos(it.readText()) })
        jsonFiles(File(archetypeDir, "${ArchetypeMaterializer.TERMINOLOGY_DIR}/term_definitions")).forEach { file ->
            addAll(section(file) { it ->
                decode<Map<String, Map<String, String>>>(it).flatMap { (code, items) ->
                    TermDto.fromItems(items).todos("terminology.term_definitions[${file.nameWithoutExtension}][$code]")
                }
            })
        }
        jsonFiles(File(archetypeDir, ArchetypeMaterializer.ANNOTATIONS_DOCUMENTATION_DIR)).forEach { file ->
            addAll(section(file) { it ->
                decode<Map<String, Map<String, String>>>(it).flatMap { (path, items) ->
                    mapTodos(items, ArchetypeSection.ANNOTATIONS, "annotations[${file.nameWithoutExtension}][$path]")
                }
            })
        }
    }

    /** The files read by [todos] under [archetypeDir], with when they were last changed (0 if not there), to tell if they have changed. */
    fun stamps(archetypeDir: File): Map<String, Long> =
        (listOf(File(archetypeDir, ArchetypeMaterializer.LANGUAGE_FILE), File(archetypeDir, "${ArchetypeMaterializer.DESCRIPTION_DIR}/description.json"),
            File(archetypeDir, ArchetypeMaterializer.DEFINITION_FILE)) +
            listOf("${ArchetypeMaterializer.DESCRIPTION_DIR}/details", "${ArchetypeMaterializer.TERMINOLOGY_DIR}/term_definitions",
                ArchetypeMaterializer.ANNOTATIONS_DOCUMENTATION_DIR).flatMap { it -> jsonFiles(File(archetypeDir, it)) })
            .associate { it -> it.path to it.lastModified() }

    private fun jsonFiles(dir: File): List<File> =
        dir.takeIf { it -> it.isDirectory }?.listFiles()?.filter { it -> it.extension == "json" }?.sortedBy { it -> it.name } ?: emptyList()

    private fun section(dir: File, relativePath: String, reader: (File) -> List<ArchetypeTodo>): List<ArchetypeTodo> =
        section(File(dir, relativePath), reader)

    private fun section(file: File, reader: (File) -> List<ArchetypeTodo>): List<ArchetypeTodo> =
        if (!file.isFile) emptyList() else try {
            reader(file)
        } catch (e: Exception) {
            emptyList()
        }

    private inline fun <reified T> decode(file: File): T = MATERIALIZER_JSON.decodeFromString(file.readText())
}
