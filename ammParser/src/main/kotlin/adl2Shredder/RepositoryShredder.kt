package org.splashform.adl2Shredder

import org.splashform.aom2.model.archetype.AmmDefinitions
import org.splashform.archetypeLibrary.ArchetypeRepositoryInterface
import java.io.File

/**
 * Shreds every ADL2 archetype file under a repository's `adl2/` directory into the new multi-file
 * form under `adl2-shredded/`, mirroring the rest of the directory structure as-is (non-archetype
 * files, e.g. `_repo_lib.json`, are copied verbatim).
 *
 * The shredded form is intended to become the normative source form that all real parsing
 * happens from, so only archetypes that the library can use are shredded: one with a malformed
 * archetype id, or whose reference model isn't loaded (see
 * [org.splashform.archetypeLibrary.ArchetypeEnv.hasModelForArchetypeId]), is logged and skipped
 * by [ArchetypeShredder]. The reference models must therefore be loaded before shredding.
 */
object RepositoryShredder {

    /** [repo]'s source files are at `<repo.rootDir>/adl2`. */
    fun shred(repo: ArchetypeRepositoryInterface) {
        val srcDir = repo.repositoryLegacyDir
        val outputDir = repo.repositoryShreddedDir
        if (!srcDir.isDirectory) return

        // clean regenerate, for now - see RepositoryShredder's class doc; a later pass will mark
        // already-shredded archetypes so they aren't overwritten on every run
        outputDir.deleteRecursively()
        outputDir.mkdirs()

        srcDir.walkTopDown().filter { it -> it.isFile }.forEach { file ->
            val targetParentDir = File(outputDir, file.parentFile.relativeTo(srcDir).path)
            if (file.name.endsWith(AmmDefinitions.FILE_EXTENSION_ARCHETYPE_SOURCE, ignoreCase = true))
                ArchetypeShredder.shred(file, targetParentDir)
            else {
                targetParentDir.mkdirs()
                file.copyTo(File(targetParentDir, file.name), overwrite = true)
            }
        }
    }
}