package org.splashform.archetypeLibrary

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Metadata describing a physical archetype library — the root point for a hierarchical structure
 * (file system or similar) in which archetypes can be found. Converted from the Eiffel
 * `ARCHETYPE_LIBRARY_DEFINITION`.
 *
 * Persisted as JSON, not ODIN — ODIN is being retired for everything other than archetype files
 * themselves (per Task03). Typical file content (`_repo_lib.idx`):
 * ```
 * {
 *     "name": "openEHR ADL reference",
 *     "shortName": "ADLref",
 *     "description": "openEHR ADL 1.5 regression test archetypes",
 *     "maintainer": "openEHR"
 * }
 * ```
 *
 * The Eiffel original's `make_template` (placeholder-valued constructor for a "new repository"
 * editing dialog) and `make_dt` (DT-building constructor) are not converted — both GUI/DT
 * concerns outside this toolchain's scope.
 */
@Serializable
data class ArchetypeLibraryDefinition(
    val name: String = "",
    val shortName: String = "",
    val description: String = "",
    val maintainer: String = "",
    val remote: ArchetypeLibraryRemote? = null
) {
    /** Key made from "maintainer-short_name", with spaces in [shortName] replaced by underscores. */
    val key: String
        get() = "$maintainer$KEY_SEPARATOR${shortName.replace(" ", "_")}"

    companion object {
        private const val KEY_SEPARATOR: String = "-"

        private val json = Json { ignoreUnknownKeys = true }

        fun readFrom(file: File): ArchetypeLibraryDefinition = json.decodeFromString(file.readText())

        fun writeTo(definition: ArchetypeLibraryDefinition, file: File) {
            file.writeText(json.encodeToString(definition))
        }
    }
}
