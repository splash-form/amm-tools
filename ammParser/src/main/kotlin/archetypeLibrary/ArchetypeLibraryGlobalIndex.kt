package org.splashform.archetypeLibrary

import org.splashform.adl2Common.ArchetypeEnv

/**
 * Shared, process-wide access to archetype libraries — in-memory logical catalogues of
 * archetypes/templates, one per repository.
 *
 * Converted from the Eiffel `SHARED_ARCHETYPE_LIBRARIES`.
 *
 * The Eiffel original's `current_library_name` is backed by a persisted application-config
 * resource (`SHARED_ADL_APP_RESOURCES.app_cfg`, a GUI preferences store not converted); here it
 * is just an in-memory property the caller sets directly. `init_gen_dirs_from_current_library`
 * (creating compiler-generated-output directories) is not converted — no compiler exists yet
 * (Task04/05).
 */
class ArchetypeLibraryGlobalIndex {

    /** Key of the library currently in use (see [ArchetypeLibraryDefinition.key]). */
    var currentLibraryName: String = ""

    val libraries: MutableMap<String, ArchetypeLibrary> = mutableMapOf()

    fun useLibrary(key: String, refresh: Boolean) {
        currentLibraryName = key
        useCurrentLibrary(refresh)
    }

    /** Application-wide archetype directory access. Requires [isCurrentLibraryValid]. */
    val currentLibrary: ArchetypeLibrary
        get() {
            require(isCurrentLibraryValid)
            if (!libraries.containsKey(currentLibraryName))
                useCurrentLibrary(false)
            return libraries.getValue(currentLibraryName)
        }

    /** Switch to the current library. [refresh] forces the in-memory library to be rebuilt from source. */
    fun useCurrentLibrary(refresh: Boolean) {
        require(isCurrentLibraryValid)
        if (!libraries.containsKey(currentLibraryName) || refresh)
            libraries[currentLibraryName] = ArchetypeEnv.libraryInterfaces.item(currentLibraryName).createLibrary()
    }

    /**
     * Populate every library interface discovered so far (not just [currentLibraryName])
     * so the full hierarchy — file-system and semantic trees alike — is built at startup rather
     * than lazily on first selection. Called once from `AppShell.initialise`, after repositories
     * (and therefore their library interfaces) have been read.
     */
    fun populateAll() {
        ArchetypeEnv.libraryInterfaces.forEach { libIf -> libraries[libIf.key] = libIf.createLibrary() }
    }

    val currentLibraryInterface: ArchetypeLibraryInterface
        get() {
            require(hasCurrentLibrary)
            return ArchetypeEnv.libraryInterfaces.item(currentLibraryName)
        }

    val hasLibraries: Boolean
        get() = !ArchetypeEnv.libraryInterfaces.isEmpty

    val hasCurrentLibrary: Boolean
        get() = ArchetypeEnv.libraryInterfaces.has(currentLibraryName)

    fun hasLibrary(key: String): Boolean = ArchetypeEnv.libraryInterfaces.has(key)

    /** True if the current library's directory exists and can be loaded. */
    val isCurrentLibraryValid: Boolean
        get() = hasCurrentLibrary && ArchetypeEnv.libraryInterfaces.item(currentLibraryName).isValid
}
