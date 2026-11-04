package org.splashform.archetypeRepository

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Metadata describing a physical archetype repository — a contiguous hierarchical structure
 * (file system or similar, e.g. a git repo) in which one or more archetype [ArchetypeLibraryDefinition]s
 * may exist. Converted from the Eiffel `ARCHETYPE_REPOSITORY_DEFINITION`.
 *
 * Persisted as JSON, not ODIN (see [ArchetypeLibraryDefinition]'s class doc). Typical file
 * content (`_repo.idx`):
 * ```
 * {
 *     "name": "CKM-mirror",
 *     "description": "openEHR.org Clinical Knowledge Manager (CKM) automated mirror",
 *     "maintainer": "openEHR"
 * }
 * ```
 *
 * `make_template` (a blank, placeholder-valued constructor for a "new repository" editing
 * dialog) is not converted — a GUI concern outside this toolchain's scope.
 */
@Serializable
data class ArchetypeRepositoryDefinition(
    val name: String = "",
    val description: String = "",
    val maintainer: String = ""
) {
    /** Key made from "maintainer-name". */
    val key: String
        get() = "$maintainer$KEY_SEPARATOR$name"

    companion object {
        private const val KEY_SEPARATOR: String = "-"

        private val json = Json { ignoreUnknownKeys = true }

        fun readFrom(file: File): ArchetypeRepositoryDefinition = json.decodeFromString(file.readText())

        fun writeTo(definition: ArchetypeRepositoryDefinition, file: File) {
            file.writeText(json.encodeToString(definition))
        }
    }
}
