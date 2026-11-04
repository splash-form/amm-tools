package org.splashform.archetypeLibrary

import java.io.File

/**
 * Interface to a library containing source archetypes & templates.
 *
 * Converted from the Eiffel `ARCHETYPE_LIBRARY_INTERFACE`.
 *
 * `make_new` (creating a brand-new library with a placeholder definition file, for a "new repo"
 * editing dialog) and the `errors`/`ODIN_OBJECT_READER` load-error tracking are not converted —
 * both GUI/editing concerns; a bad or missing definition file here is just treated as absent.
 */
class ArchetypeLibraryInterface(libraryPath: String, repositoryKey: String) {

    init {
        require(validLibraryPath(libraryPath))
    }

    val repositoryKey: String = repositoryKey

    /** Primary physical artefact source. */
    val source: ArchetypeLibrarySource = ArchetypeLibraryFileSource(File(libraryPath).canonicalPath)

    /** guarantee a canonical path */
    val libraryPath: String = source.fullPath

    private val libraryDefinitionFile = File(source.fullPath, LIB_FILE_NAME)

    private var libraryDefinitionCache: ArchetypeLibraryDefinition? = null
    private var libraryDefinitionLoaded = false

    val libraryDefinition: ArchetypeLibraryDefinition?
        get() {
            if (!libraryDefinitionLoaded) {
                libraryDefinitionCache = if (libraryDefinitionFile.exists()) ArchetypeLibraryDefinition.readFrom(libraryDefinitionFile) else null
                libraryDefinitionLoaded = true
            }
            return libraryDefinitionCache
        }

    val key: String
        get() = libraryDefinition?.key ?: LIBRARY_DEFINITION_UNAVAILABLE

    /** True if this repository location exists. */
    val isValid: Boolean
        get() = validLibraryPath(libraryPath)

    val hasDefinition: Boolean
        get() = libraryDefinition != null

    internal fun reloadLibraryDefinition() {
        libraryDefinitionLoaded = false
        libraryDefinitionCache = null
    }

    internal fun saveLibraryDefinition(definition: ArchetypeLibraryDefinition) {
        ArchetypeLibraryDefinition.writeTo(definition, libraryDefinitionFile)
        libraryDefinitionCache = definition
        libraryDefinitionLoaded = true
    }

    /** Create the in-memory representation of the archetype library file system and populate it. */
    fun createLibrary(): ArchetypeLibrary = ArchetypeLibrary(this).also { it -> it.populate() }

    companion object {
        /** Base name (without extension) of the library definition and index files. */
        const val LIB_FILE_BASE_NAME: String = "_repo_lib"

        const val LIB_FILE_NAME: String = "$LIB_FILE_BASE_NAME.json"
        private const val LIBRARY_DEFINITION_UNAVAILABLE: String = "(definition not found)"

        fun validLibraryPath(path: String): Boolean =
            File(path).isDirectory && definitionFile(path).isFile

        fun definitionFile(path: String): File = File(
            File(path).canonicalPath,
            LIB_FILE_NAME
        )
    }
}
