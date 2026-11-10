package org.splashform.archetypeLibrary

import kotlinx.serialization.SerialName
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
 *     "maintainer": "openEHR",
 *     "maintainer_uri": "http://openEHR.org",
 *     "idCoding": "adl14"
 * }
 * ```
 *
 * [idCoding] is the coding of the library's source archetypes (see [IdCoding]); if absent, ADL 2.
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
    @SerialName("maintainer_uri") val maintainerUri: String = "",
    val remote: ArchetypeLibraryRemote? = null,
    val idCoding: IdCoding = IdCoding.ADL2
) {
    /** Key made from "maintainer-short_name", with spaces in [shortName] replaced by underscores. */
    val key: String
        get() = "$maintainer$KEY_SEPARATOR${shortName.replace(" ", "_")}"

    companion object {
        private const val KEY_SEPARATOR: String = "-"

        // an unknown idCoding value is read as the default
        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

        fun readFrom(file: File): ArchetypeLibraryDefinition = json.decodeFromString(file.readText())

        fun writeTo(definition: ArchetypeLibraryDefinition, file: File) {
            file.writeText(json.encodeToString(definition))
        }
    }
}

/**
 * Coding of the node ids and value codes of a library's source archetypes (Task10):
 *
 *  - [ADL2]: ADL 2 codes (`id1`, `at4`, `ac1`);
 *  - [ADL14]: ADL 2 syntax with ADL 1.4 legacy codes (`at0000`, `at0004`, `ac0001`). Such archetypes
 *    are converted to ADL 2 coding when shredded, and by default the ADL 1.4 codes are restored in
 *    the generated outputs (see `org.splashform.adl14Coding`).
 */
@Serializable
enum class IdCoding {
    @SerialName("adl2")
    ADL2,

    @SerialName("adl14")
    ADL14
}
