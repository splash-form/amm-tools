package org.splashform.archetypeRepository

import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.archetypeCompiler.ArchetypeExportSummary
import org.splashform.archetypeCompiler.ExportForm
import org.splashform.archetypeCompiler.ExportSyntax
import org.splashform.archetypeLibrary.IdCoding
import org.splashform.archetypeReporting.ArchetypeReportSummary
import org.splashform.archetypeReporting.BindingTerminology
import java.io.File

/**
 * Set of archetype repositories read by the tool at startup, keyed by local repository path.
 * [ArchetypeRepositoryInterface]s are created for each repository path, and the
 *    [ArchetypeEnv.libraryInterfaces] singleton is populated with them.
 *
 * Converted from the Eiffel `ARCHETYPE_REPOSITORY_INTERFACES`, trimmed to the local file-system
 * case — see [ArchetypeRepositoryInterface]'s class doc for what that drops.
 *
 * Not converted: `hasRemoteRepository`, `validCloneDirectory`, `extendAssociateWithRemote`,
 * `extendCheckoutFromRemote`/`extendCheckoutFromRemoteFinalise` — all version-control/remote.
 */
class ArchetypeRepositories : Iterable<ArchetypeRepositoryInterface> {

    /** Repository interfaces keyed by repository path. */
    val repositories: MutableMap<String, ArchetypeRepositoryInterface> = mutableMapOf()

    /** Repository interface created by the most recent create operation. */
    var lastRepositoryInterface: ArchetypeRepositoryInterface? = null
        private set

    fun item(repoPath: String): ArchetypeRepositoryInterface {
        require(has(repoPath))
        return repositories.getValue(repoPath)
    }

    val count: Int
        get() = repositories.size

    fun has(repoLocalPath: String): Boolean = repositories.containsKey(repoLocalPath)

    fun hasRepository(repo: ArchetypeRepositoryInterface): Boolean = repositories.values.contains(repo)

    fun hasKey(key: String): Boolean = repositories.values.any { it -> it.key == key }

    val isEmpty: Boolean
        get() = repositories.isEmpty()

    fun repositoryExistsAtPath(path: String): Boolean =
        File(path, ArchetypeRepositoryInterface.REPOSITORY_FILE_NAME).exists()

    /**
     * True if a new repository can be established at [path]: it doesn't already exist, and
     * isn't a parent or child path of any other installed repository path.
     */
    fun validNewRepositoryPath(path: String): Boolean {
        if (repositoryExistsAtPath(path)) return false
        val candidate = File(path).path
        return repositories.keys.none { key ->
            val keyPath = File(key).path
            candidate.startsWith(keyPath) || keyPath.startsWith(candidate)
        }
    }

    /**
     * True if [path] is a valid, existing repository that can be loaded: it exists, isn't
     * already loaded, and its definition isn't a duplicate (by key) of one already loaded.
     *
     * It also must have a _repo.json file at the root, and at least the top directory adl2.
     */
    fun validCandidateRepository(path: String): Boolean {
        return when {
            !repositoryExistsAtPath(path) || repositories.containsKey(path) -> false
            ArchetypeRepositoryInterface.validRepositoryPath(path) -> true
            else -> false
        }
    }

    override fun iterator(): Iterator<ArchetypeRepositoryInterface> = repositories.values.iterator()

    fun wipeOut() {
        repositories.clear()
    }

    fun reload() {
        repositories.values.forEach { it ->
            it.reloadRepositoryDefinition()
            it.populateLibraries()
        }
    }

    /** Create a repository interface for the repository at [repositoryPath]. */
    fun extend(repositoryPath: String) {
        require(validCandidateRepository(repositoryPath))

        val repoIf = ArchetypeRepositoryInterface(repositoryPath)
        lastRepositoryInterface = repoIf
        repositories[repositoryPath] = repoIf

        // Now we shred the legacy single-file archetypes, if not already done.
        repoIf.shred()

        // Populate libraries from the shredded area.
        repoIf.populateLibraries()
    }

    /** Create a new local repository at [repositoryPath] and an interface for it. */
    fun extendCreateLocal(repositoryPath: String) {
        require(File(repositoryPath).isDirectory)

        val repoIf = ArchetypeRepositoryInterface(repositoryPath)
        lastRepositoryInterface = repoIf
        repositories[repositoryPath] = repoIf
    }

    /**
     * Export all valid archetypes and templates of the repository at [repoPath] to its
     * directory [outputDirName] if given, else to its generated-files directory (`adl2-gen`, or
     * `adl2-gen+rm` if [includeRm]), with the coding [idCoding] if given, else each library's
     * own - see [ArchetypeRepositoryInterface.export].
     */
    fun export(
        repoPath: String,
        form: ExportForm = ExportForm.FLAT,
        syntax: ExportSyntax = ExportSyntax.ADL2,
        includeRm: Boolean = false,
        outputDirName: String? = null,
        idCoding: IdCoding? = null
    ): ArchetypeExportSummary = item(repoPath).export(form, syntax, includeRm, outputDirName, idCoding)

    /**
     * Generate the reports and statistics of every library of the repository at [repoPath], in
     * its `reports` directory - see [ArchetypeRepositoryInterface.report].
     */
    fun report(
        repoPath: String,
        bindingTerminology: BindingTerminology = BindingTerminology.SNOMED_CT
    ): ArchetypeReportSummary = item(repoPath).report(bindingTerminology)

    /** Remove [repo] and all its libraries from the configuration (nothing on disk is touched). */
    fun remove(repo: ArchetypeRepositoryInterface) {
        require(hasRepository(repo))

        ArchetypeEnv.libraryInterfaces.removeRepository(repo.rootPath)
        repositories.remove(repo.rootPath)
    }
}
