package org.splashform.archetypeLibrary

import java.io.File

/**
 * Interface to a library containing source archetypes & templates. Converted from the Eiffel
 * `ARCHETYPE_LIBRARY_INTERFACE`.
 *
 * `make_new` (creating a brand-new library with a placeholder definition file, for a "new repo"
 * editing dialog) and the `errors`/`ODIN_OBJECT_READER` load-error tracking are not converted —
 * both GUI/editing concerns; a bad or missing definition file here is just treated as absent.
 */
class ArchetypeLibraryInterface(libraryPath: String, val repositoryKey: String) {

    init {
        require(File(libraryPath).isDirectory)
    }

    /** Primary physical artefact source. */
    val source: ArchetypeLibrarySource = ArchetypeFileSource(File(libraryPath).canonicalPath)

    val libraryPath: String
        get() = source.fullPath

    private val libraryDefinitionFilePath: String
        get() = File(libraryPath, LIB_FILE_NAME).path

    private var libraryDefinitionCache: ArchetypeLibraryDefinition? = null
    private var libraryDefinitionLoaded = false

    val libraryDefinition: ArchetypeLibraryDefinition?
        get() {
            require(hasLibraryPath)
            if (!libraryDefinitionLoaded) {
                val file = File(libraryDefinitionFilePath)
                libraryDefinitionCache = if (file.exists()) ArchetypeLibraryDefinition.readFrom(file) else null
                libraryDefinitionLoaded = true
            }
            return libraryDefinitionCache
        }

    val key: String
        get() = libraryDefinition?.key ?: LIBRARY_DEFINITION_UNAVAILABLE

    val hasLibraryPath: Boolean
        get() = libraryPath.isNotEmpty()

    /** True if this repository location exists. */
    val isValid: Boolean
        get() = File(libraryPath).isDirectory

    val hasDefinition: Boolean
        get() = libraryDefinition != null

    val isRemote: Boolean
        get() = libraryDefinition?.remote != null

    internal fun reloadLibraryDefinition() {
        libraryDefinitionLoaded = false
        libraryDefinitionCache = null
    }

    internal fun saveLibraryDefinition(definition: ArchetypeLibraryDefinition) {
        ArchetypeLibraryDefinition.writeTo(definition, File(libraryDefinitionFilePath))
        libraryDefinitionCache = definition
        libraryDefinitionLoaded = true
    }

    /** Create the in-memory representation of the archetype library file system and populate it. */
    fun createLibrary(): ArchetypeLibrary = ArchetypeLibrary(this).also { it -> it.populate() }

    companion object {
        const val LIB_FILE_NAME: String = "_repo_lib.json"
        private const val LIBRARY_DEFINITION_UNAVAILABLE: String = "(definition not found)"
    }
}
