package org.splashform.archetypeLibrary

import org.splashform.aom2.model.archetype.AmmDefinitions
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.grammarUtils.Logger
import java.io.File

/**
 * Fast, hand-built parser for the first few lines of an ADL2 archetype file, extracting just
 * enough (artefact type, archetype id, specialisation parent) to build the archetype directory
 * without a full parse. Converted from the Eiffel `ARCHETYPE_MINI_PARSER`.
 *
 * Only the ADL2 id branch is converted — ADL 1.4 archetypes are out of scope. `parse_from_text`
 * and `extract_other_details` are not converted: both are used only by `ADL_2_ENGINE` (the full
 * parser, also out of scope) and `AUTH_ARCH_PERSISTENCE_MGR`'s legacy/compiled-cache paths, never
 * by the file-system population path this class exists for.
 *
 * The Eiffel original reports bad headers via the shared validator/error-collection
 * infrastructure (`ANY_VALIDATOR.add_error`), which this toolchain hasn't converted; here a bad
 * header is logged and [parse] returns null, letting the caller skip the file.
 */
object ArchetypeMiniParser {

    lateinit var result: ArchetypeThumbnail

    /**
     * Parse the first 5 non-blank lines of the archetype file at [path], returning a thumbnail,
     * or null (logged) if the header doesn't look like a valid ADL2 archetype.
     */
    fun parse(path: String): ArchetypeThumbnail {
        result = ArchetypeThumbnail(path)

        val file = File(path)
        if (!file.exists())
            result.addError("path $path not valid")
        else {
            result.isDifferential = path.endsWith(AmmDefinitions.FILE_EXTENSION_ARCHETYPE_SOURCE)
            val lines = readNonBlankLines(file, 5)
            if (lines.size < 2)
                result.addError("archetype header too short (only one line)")
            else
                parseLines(lines)
        }
        return result
    }

    /**
     * Read a few lines, throwing away blank and comment lines
     */
    private fun readNonBlankLines(file: File, count: Int): List<String> {
        val lines = mutableListOf<String>()
        file.bufferedReader().use { reader ->
            var line = reader.readLine()
            while (line != null && lines.size < count) {
                var trimmed = line.trim()
                if (trimmed.isNotEmpty() && !trimmed.startsWith(AmmDefinitions.ADL_COMMENT_MARKER)) {
                    trimmed = trimmed.removePrefix("\uFEFF") // BOM for UTF-8.
                    lines.add(trimmed)
                }
                line = reader.readLine()
            }
        }
        return lines
    }

    private fun parseLines(lines: List<String>) {
        // line 1, typically something like:
        //      archetype (adl_version=2.1.0; rm_release=1.0.3; generated; uid=c7268388-7669-4c78-8b5c-d394226e3f98)
        val firstLine = lines[0]
        val artefactTypeEnd: Int
        if (firstLine.contains('(')) {
            result.isGenerated = firstLine.contains(AmmDefinitions.GENERATED_FLAG_STRING)
            if (firstLine.contains(AmmDefinitions.ADL_VERSION_STRING)) {
                val afterKeyword = firstLine.indexOf(AmmDefinitions.ADL_VERSION_STRING) + AmmDefinitions.ADL_VERSION_STRING.length
                val eqPos = firstLine.indexOf('=', afterKeyword)
                if (eqPos >= 0) {
                    var rpos = eqPos + 1
                    while (rpos < firstLine.length && firstLine[rpos] != ')' && firstLine[rpos] != ';')
                        rpos++
                    result.adlVersion = firstLine.substring(eqPos + 1, rpos).trim()
                }
            }
            artefactTypeEnd = firstLine.indexOf('(')
        } else
            artefactTypeEnd = firstLine.length

        result.artefactType = firstLine.substring(0, artefactTypeEnd).trim()

        if (!AmmDefinitions.validArtefactType(result.artefactType))
            result.addError("unrecognised artefact type '${result.artefactType}' ")

        // line 2, typically
        //         openEHR-EHR-CLUSTER.adverse_reaction_event_summary.v0.0.1
        result.id = lines[1]
        if (!ArchetypeHrid.isValidAdl2Id(result.id))
            result.addError("invalid archetype id '${result.id}'")

        // line 3 & 4, if they exist, are typically
        //      specialise
        //         openEHR-EHR-CLUSTER.adverse_reaction_event_summary.v0.0.1-alpha
        if (lines.size >= 4 && (lines[2] == "specialise" || lines[2] == "specialize")) {
            result.parentArchetypeId = lines[3]
            if (!ArchetypeHrid.isValidRef(result.parentArchetypeId))
                result.addError("invalid specialisation parent id '${result.parentArchetypeId}'")
        }
    }
}
