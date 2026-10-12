package org.splashform.archetypeLibrary

import archetypeLibrary.ArchetypeEnv
import java.io.File

/**
 * Set of archetype repositories read by the tool at startup, keyed by local repository path.
 * Converted from the Eiffel `ARCHETYPE_REPOSITORY_INTERFACES`, trimmed to the local file-system
 * case — see [ArchetypeRepositoryInterface]'s class doc for what that drops.
 *
 * Not converted: `hasRemoteRepository`, `validCloneDirectory`, `extendAssociateWithRemote`,
 * `extendCheckoutFromRemote`/`extendCheckoutFromRemoteFinalise` — all version-control/remote.
 */
class ArchetypeRepositoryInterfaces : Iterable<ArchetypeRepositoryInterface> {

    private val repositories: MutableMap<String, ArchetypeRepositoryInterface> = mutableMapOf()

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

    /** Path of the loaded repository with the same key as the candidate in the last call to [validCandidateRepository]. */
    var lastDuplicateKeyPath: String = ""
        private set

    /**
     * True if [path] is a valid, existing repository that can be loaded: it exists, isn't
     * already loaded, and its definition isn't a duplicate (by key) of one already loaded.
     */
    fun validCandidateRepository(path: String): Boolean {
        lastDuplicateKeyPath = ""
        if (!repositoryExistsAtPath(path) || repositories.containsKey(path)) return false
        val candidateKey = ArchetypeRepositoryInterface(path).key
        if (!hasKey(candidateKey)) return true
        repositories.values.firstOrNull { it -> it.key == candidateKey }?.let { it -> lastDuplicateKeyPath = it.localDirectory }
        return false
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
        repoIf.populateLibraries()
        repositories[repositoryPath] = repoIf
    }

    /** Create a new local repository at [repositoryPath] and an interface for it. */
    fun extendCreateLocal(repositoryPath: String) {
        require(File(repositoryPath).isDirectory)
        val repoIf = ArchetypeRepositoryInterface(repositoryPath)
        lastRepositoryInterface = repoIf
        repositories[repositoryPath] = repoIf
    }

    /** Remove [repo] and all its libraries from the configuration (nothing on disk is touched). */
    fun remove(repo: ArchetypeRepositoryInterface) {
        require(hasRepository(repo))
        ArchetypeEnv.libraryInterfaces.removeRepository(repo.localDirectory)
        repositories.remove(repo.localDirectory)
    }
}
