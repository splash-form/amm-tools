package org.splashform.archetypeLibrary

import org.splashform.adl2Common.ArchetypeEnv
import java.io.File

/**
 * Access object for an archetype repository — a contiguous hierarchical structure (file system
 * or similar) containing one or more archetype libraries. At its root is a file named
 * `_repo.json`.
 *
 * The directory structure is:
 *
 * <root>
 *   +--- _repo.json
 *   +--- adl2/
 *   +--- adl2-shredded/
 *
 * The adl2 directory contains single file archetypes, i.e. the legacy representation
 * (ADL2 shell syntax, ODIN for all descriptive content and cadl2 for constraints, EL/BEL
 * for rules.
 *
 * Adl2-shredded contains the same archetypes shredded into multiple files, for easier
 * parsing, serialisation and maintenance. This will become the default representation in the
 * future.
 *
 * Within the adl2 directory, there are subdirectories for each library, indicated by a
 * `_repo_lib.idx` file, which is a JSON file describing the library's contents.
 *
 * Converted from the Eiffel `ARCHETYPE_REPOSITORY_INTERFACE`, trimmed to the local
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
class ArchetypeRepositoryInterface(aRootDirPath: String) {

    init {
        require(validRepositoryPath(aRootDirPath)) { "Invalid repository directory: $aRootDirPath"}
    }

    val rootPath = aRootDirPath

    /** This will always be rootDir/_repo.json */
    val repositoryDefinitionFile = definitionFile(rootPath)

    /** This will always be rootDir/_repo.json */
    val repositoryLegacyDir: File = repositoryLegacyDir(rootPath)

    /** This will always be rootDir/_repo.json */
    val repositoryShreddedDir: File = repositoryShreddedDir(rootPath)

    val repositoryDefinition: ArchetypeRepositoryDefinition
        get() {
            localDefinitionCache?.let { return it }
            val definition = if (repositoryDefinitionFile.exists())
                ArchetypeRepositoryDefinition.readFrom(repositoryDefinitionFile)
            else
                ArchetypeRepositoryDefinition().also { it -> ArchetypeRepositoryDefinition.writeTo(it, repositoryDefinitionFile) }

            localDefinitionCache = definition
            return definition
        }

    /** Libraries of this repository, keyed by library key. */
    val libraryInterfaces: Map<String, ArchetypeLibraryInterface>
        get() {
            return ArchetypeEnv.libraryInterfaces.associateBy { it -> it.key }
                .filterValues { it -> it.repositoryKey == rootPath }
        }

    val key: String
        get() = repositoryDefinition.key

    val isShredded: Boolean
        get() = repositoryShreddedDir.exists()

    /** True if the repository has any libraries. */
    val hasLibraries: Boolean
        get() = ArchetypeEnv.libraryInterfaces.any { it -> it.repositoryKey == rootPath }

    /** Library interfaces of this repository that failed to load. */
    val failedLibraryInterfaces: List<ArchetypeLibraryInterface>
        get() = ArchetypeEnv.libraryInterfaces.failedInterfaces
            .filter { it -> it.repositoryKey == rootPath }

    fun reloadRepositoryDefinition() {
        localDefinitionCache = null
    }

    /** Populate libraries from the file system, by finding all `_repo_lib.idx` files under [localDirectory]. */
    fun populateLibraries() {
        libraryInterfaces.keys.toList().forEach { it -> ArchetypeEnv.libraryInterfaces.remove(it) }
        failedLibraryInterfaces.forEach { it -> ArchetypeEnv.libraryInterfaces.removeFailedInterface(it) }

        repositoryShreddedDir.walkTopDown()
            .filter { it -> it.isFile && it.name == ArchetypeLibraryInterface.LIB_FILE_NAME }  // look for _repo_lib.json files
            .forEach { it -> ArchetypeEnv.libraryInterfaces.extend(requireNotNull(it.parent), rootPath) }
    }

    private var localDefinitionCache: ArchetypeRepositoryDefinition? = null

    companion object {
        const val REPOSITORY_FILE_NAME: String = "_repo.json"
        const val LEGACY_FILES_DIR: String = "adl2"
        const val SHREDDED_FILES_DIR: String = "adl2-shredded"

        fun validRepositoryPath(path: String): Boolean =
            File(path).isDirectory && definitionFile(path).isFile &&
                    repositoryLegacyDir(path).isDirectory

        fun definitionFile(path: String): File = File(
            File(path).canonicalPath,
            REPOSITORY_FILE_NAME
        )

        fun repositoryLegacyDir(path: String): File = File(path, LEGACY_FILES_DIR)

        fun repositoryShreddedDir(path: String): File = File(path, SHREDDED_FILES_DIR)
    }
}
