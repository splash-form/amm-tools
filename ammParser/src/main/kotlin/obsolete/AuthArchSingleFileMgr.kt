package obsolete

import org.splashform.archetypeLibrary.ArchetypeLibrarySource
import java.io.File

/**
 * Persisted (on-disk) state for an authored archetype.
 *
 * Converted from the Eiffel
 * `AUTH_ARCH_PERSISTENCE_MGR` (and its deferred parent `ARCH_PERSISTENCE_MGR`), trimmed to the
 * read path needed to catalogue an archetype found on disk.
 *
 * Not converted: the `legacy_flat_*` surface (ADL 1.4, out of scope); `refresh_from_source`/
 * `is_source_modified`/`old_id`/`parent_id` edit-tracking (this toolchain has no editing workflow
 * to drive them yet — Task03 is read-only cataloguing); the ADL 1.4→2 text upgrade rewrite and
 * `extract_other_details` call in `source_text` (ADL2 sources don't need rewriting; see
 * [ArchetypeMiniParser]'s class doc for why `other_details` extraction is deferred).
 */
class AuthArchSingleFileMgr(
    val sourceFilePath: String,
    val fileRepository: ArchetypeLibrarySource,
    archThumbnail: ArchetypeThumbnail
) {
    val adlVersion: String = archThumbnail.adlVersion

    /** Type of artefact known from the last file read, e.g. "archetype". */
    val lastArtefactType: String = archThumbnail.artefactType

    /** True if the archetype was generated from a legacy ADL 1.4 source, rather than authored directly. */
    val isSourceGenerated: Boolean = archThumbnail.isGenerated

    val fileDirectory: String
        get() = File(sourceFilePath).parent ?: ""

    val hasSourceFile: Boolean
        get() = sourceFilePath.isNotEmpty() && File(sourceFilePath).exists()

    val hasSource: Boolean
        get() = hasSourceFile

    val sourceId: String
        get() = sourceFilePath

    /** Differential (source) text of this archetype, read fresh from [sourceFilePath]. */
    fun sourceText(): String {
        require(hasSource)
        return File(sourceFilePath).readText()
    }
}