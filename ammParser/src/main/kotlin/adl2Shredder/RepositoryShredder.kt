package org.splashform.adl2Shredder

import org.splashform.aom2.model.archetype.AmmDefinitions
import org.splashform.archetypeLibrary.ArchetypeRepositoryInterface
import java.io.File

/**
 * Shreds every ADL2 archetype file under a repository's `adl2/` directory into the new multi-file
 * form under `adl2-shredded/`, mirroring the rest of the directory structure as-is (non-archetype
 * files, e.g. `_repo_lib.json`, are copied verbatim).
 *
 * Deliberately runs independently of Task03's library/RM-model cataloguing
 * ([org.splashform.archetypeLibrary.ArchetypeEnv]): the shredded form is intended to become the
 * normative source form that all real parsing eventually happens from, so even an archetype with
 * a malformed header or no matching loaded RM model still gets a shredding attempt here, rather
 * than being silently skipped the way [org.splashform.archetypeLibrary.ArchetypeFileSource] skips
 * it when cataloguing.
 */
object RepositoryShredder {

    private const val SOURCE_DIR_NAME: String = "adl2"
    private const val SHREDDED_DIR_NAME: String = "adl2-shredded"

    /** [repo]'s source files are at `<repo.rootDir>/adl2`. */
    fun shred(repo: ArchetypeRepositoryInterface) {
        val srcDir = File(repo.rootDir, SOURCE_DIR_NAME)
        val outputDir = File(repo.rootDir, SHREDDED_DIR_NAME)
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