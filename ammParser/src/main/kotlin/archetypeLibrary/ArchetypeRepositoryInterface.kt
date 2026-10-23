package org.splashform.archetypeLibrary

import archetypeLibrary.ArchetypeEnv
import java.io.File

/**
 * Access object for an archetype repository — a contiguous hierarchical structure (file system
 * or similar) containing one or more archetype libraries. At its root is a file named
 * `_repo.idx`. Converted from the Eiffel `ARCHETYPE_REPOSITORY_INTERFACE`, trimmed to the local
 * file-system case.
 *
 * Not converted — all version-control/remote access: `make_clone_remote_and_checkout`,
 * `make_associate_with_remote`, `repositoryType`, `remoteUrl`, `remoteRepositoryType`,
 * `checkedOutBranch`, `availableBranches`, `uncommittedFiles`, `getSynchronisationStatus`/
 * `getMergeStatus` and their `last*Status` fields, `isCheckoutArea`, `hasRepositoryAccess`,
 * `hasRepositoryTool`, `pullFromRemote`/`fetchFromRemote`/`stageAll`/`stageFiles`/`cleanFiles`/
 * `revertFiles`/`commit`/`pushToRemote`/`checkoutBranch`, and the `repositoryAccess`
 * (`VCS_TOOL_INTERFACE`) field — a repository here is always a plain local directory.
 * `addNewLibrary`/`addNewLibraryHere`/`validNewLibraryPath` (creating a new library, and
 * validating a path for one) are not converted — an editing workflow, not a read path; see
 * [ArchetypeLibraryInterfaces]'s class doc. `errors`/`ODIN_OBJECT_READER` load-error tracking is
 * not converted either (see [ArchetypeLibraryInterface]'s class doc).
 */
class ArchetypeRepositoryInterface(aRootDir: String) {

    val rootDir = aRootDir

    init {
        require(rootDir.isNotEmpty() && File(rootDir).isDirectory) { "Invalid repository directory: $rootDir"}
    }

    /**
     * This will always be rootDir/_repo.json
     */
    val repositoryDefinitionFilePath: String = File(rootDir, REPOSITORY_FILE_NAME).path

    private var localDefinitionCache: ArchetypeRepositoryDefinition? = null

    val repositoryDefinition: ArchetypeRepositoryDefinition
        get() {
            localDefinitionCache?.let { return it }
            val file = File(repositoryDefinitionFilePath)
            val definition = if (file.exists())
                ArchetypeRepositoryDefinition.readFrom(file)
            else
                ArchetypeRepositoryDefinition().also { it -> ArchetypeRepositoryDefinition.writeTo(it, file) }

            localDefinitionCache = definition
            return definition
        }

    /** Libraries of this repository, keyed by library key. */
    val libraryInterfaces: Map<String, ArchetypeLibraryInterface>
        get() {
            return ArchetypeEnv.libraryInterfaces.associateBy { it -> it.key }
                .filterValues { it -> it.repositoryKey == rootDir }
        }

    val key: String
        get() = repositoryDefinition.key

    /** True if the repository has any libraries. */
    val hasLibraries: Boolean
        get() = ArchetypeEnv.libraryInterfaces.any { it -> it.repositoryKey == rootDir }

    /** Library interfaces of this repository that failed to load. */
    val failedLibraryInterfaces: List<ArchetypeLibraryInterface>
        get() = ArchetypeEnv.libraryInterfaces.failedInterfaces
            .filter { it -> it.repositoryKey == rootDir }

    fun reloadRepositoryDefinition() {
        localDefinitionCache = null
    }

    /** Populate libraries from the file system, by finding all `_repo_lib.idx` files under [localDirectory]. */
    fun populateLibraries() {
        libraryInterfaces.keys.toList().forEach { it -> ArchetypeEnv.libraryInterfaces.remove(it) }
        failedLibraryInterfaces.forEach { it -> ArchetypeEnv.libraryInterfaces.removeFailedInterface(it) }

        File(rootDir).walkTopDown()
            .filter { it -> it.isFile && it.name == ArchetypeLibraryInterface.LIB_FILE_NAME }
            .forEach { it -> ArchetypeEnv.libraryInterfaces.extend(requireNotNull(it.parent), rootDir) }
    }

    companion object {
        const val REPOSITORY_FILE_NAME: String = "_repo.json"
    }
}
