package org.splashform.archetypeLibrary

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Metadata describing an archetype library, i.e. a repository: a contiguous hierarchical
 * structure (file system or similar, usually a Git clone) in which archetypes can be found.
 * Converted from the Eiffel `ARCHETYPE_REPOSITORY_DEFINITION` and `ARCHETYPE_LIBRARY_DEFINITION`,
 * merged since a repository now holds exactly one library (Task012).
 *
 * Persisted as JSON, not ODIN — ODIN is being retired for everything other than archetype files
 * themselves (per Task03), in the `_repo.json` file at the root of the repository
 * ([ArchetypeLibraryInterface.DEFINITION_FILE_NAME]). Typical file content:
 * ```
 * {
 *     "name": "CKM-ADL2-test",
 *     "description": "openEHR.org Clinical Knowledge Manager (CKM) automated mirror",
 *     "maintainer": "openEHR",
 *     "maintainer_uri": "http://openEHR.org",
 *     "id_coding": "adl14"
 * }
 * ```
 *
 * [idCoding] (`id_coding`) is the coding of the library's source archetypes (see [IdCoding]); if absent, ADL 2.
 *
 * The Eiffel originals' `make_template` (placeholder-valued constructor for a "new repository"
 * editing dialog) and `make_dt` (DT-building constructor), and the library's `remote`, are not
 * converted — GUI/DT and version-control concerns outside this toolchain's scope.
 */
@Serializable
data class ArchetypeLibraryDefinition(
    val name: String = "",
    val description: String = "",
    val maintainer: String = "",
    @SerialName("maintainer_uri") val maintainerUri: String = "",
    @SerialName("id_coding") val idCoding: IdCoding = IdCoding.ADL2
) {
    /** Key made from "maintainer-name", with spaces in [name] replaced by underscores. */
    val key: String
        get() = "$maintainer$KEY_SEPARATOR${name.replace(" ", "_")}"

    companion object {
        private const val KEY_SEPARATOR: String = "-"

        // unknown fields are ignored, and an unknown id_coding value is read as the default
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
