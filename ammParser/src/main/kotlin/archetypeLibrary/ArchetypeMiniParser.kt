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

    /**
     * Parse the first 5 non-blank lines of the archetype file at [path], returning a thumbnail,
     * or null (logged) if the header doesn't look like a valid ADL2 archetype.
     */
    fun parse(path: String): ArchetypeThumbnail? {
        val file = File(path)
        require(file.exists()) { "path_valid" }

        val isDifferential = path.endsWith(AmmDefinitions.FILE_EXTENSION_ARCHETYPE_SOURCE)
        val lines = readNonBlankLines(file, 5)
        return parseLines(lines, path, isDifferential)
    }

    private fun readNonBlankLines(file: File, count: Int): List<String> {
        val result = mutableListOf<String>()
        file.bufferedReader().use { reader ->
            var line = reader.readLine()
            while (line != null && result.size < count) {
                val trimmed = line.trim()
                if (trimmed.isNotEmpty()) {
                    result.add(trimmed)
                }
                line = reader.readLine()
            }
        }
        return result
    }

    private fun parseLines(lines: List<String>, sourceId: String, isDifferential: Boolean): ArchetypeThumbnail? {
        if (lines.size < 2) {
            Logger.warn{"archetype header too short in $sourceId"}
            return null
        }

        var isGenerated = false
        var adlVersion = ""
        val firstLine = lines[0]
        val artefactTypeEnd: Int

        if (firstLine.contains('(')) {
            isGenerated = firstLine.contains(AmmDefinitions.GENERATED_FLAG_STRING)
            if (firstLine.contains(AmmDefinitions.ADL_VERSION_STRING)) {
                val afterKeyword = firstLine.indexOf(AmmDefinitions.ADL_VERSION_STRING) + AmmDefinitions.ADL_VERSION_STRING.length
                val eqPos = firstLine.indexOf('=', afterKeyword)
                if (eqPos >= 0) {
                    var rpos = eqPos + 1
                    while (rpos < firstLine.length && firstLine[rpos] != ')' && firstLine[rpos] != ';') {
                        rpos++
                    }
                    adlVersion = firstLine.substring(eqPos + 1, rpos).trim()
                }
            }
            artefactTypeEnd = firstLine.indexOf('(')
        } else {
            artefactTypeEnd = firstLine.length
        }

        val artefactTypeName = firstLine.substring(0, artefactTypeEnd).trim()

        if (!AmmDefinitions.validArtefactType(artefactTypeName)) {
            Logger.warn{"unrecognised artefact type '$artefactTypeName' in $sourceId"}
            return null
        }

        val archetypeIdLine = lines[1]
        if (!ArchetypeHrid.isValidAdl2Id(archetypeIdLine)) {
            Logger.warn{"invalid archetype id '$archetypeIdLine' in $sourceId"}
            return null
        }

        var parentIdStr: String? = null
        if (lines.size >= 4 && (lines[2] == "specialise" || lines[2] == "specialize")) {
            val parentRefLine = lines[3]
            if (ArchetypeHrid.isValidRef(parentRefLine)) {
                parentIdStr = parentRefLine
            } else {
                Logger.warn{"invalid specialisation parent id '$parentRefLine' in $sourceId"}
            }
        }

        val thumbnail = ArchetypeThumbnail(adlVersion, archetypeIdLine, artefactTypeName, isDifferential, isGenerated)
        parentIdStr?.let { it -> thumbnail.parentArchetypeId = it }
        return thumbnail
    }
}
