package org.splashform.archetypeLibrary

import org.splashform.grammarUtils.Logger
import java.io.File

/**
 * Set of archetype libraries (repositories) read by the tool, keyed by library key (see
 * [ArchetypeLibraryDefinition.key]): the [ArchetypeLibraryInterface] of each (which holds its
 * in-memory [ArchetypeLibrary], built on first use), and the library currently in use.
 *
 * Converted from the Eiffel `ARCHETYPE_REPOSITORY_INTERFACES`, `ARCHETYPE_LIBRARY_INTERFACES`
 * and `SHARED_ARCHETYPE_LIBRARIES`, merged since a repository now holds exactly one library
 * (Task012), and trimmed to the local file-system case.
 *
 * The Eiffel original's `current_library_name` is backed by a persisted application-config
 * resource (a GUI preferences store, not converted); here it is just an in-memory property the
 * caller sets directly. Not converted: creating new libraries (`extend_new`, `make_new`), and
 * the version-control/remote operations (`hasRemoteRepository`, `validCloneDirectory`,
 * `extendAssociateWithRemote`, `extendCheckoutFromRemote`).
 */
class ArchetypeLibraries : Iterable<ArchetypeLibraryInterface> {

    /** Library interfaces, keyed by library key. */
    private val interfaces: MutableMap<String, ArchetypeLibraryInterface> = linkedMapOf()

    /** Key of the library currently in use. */
    var currentLibraryName: String = ""

    // -------------------------------- Library interfaces --------------------------------

    val keys: List<String>
        get() = interfaces.keys.toList()

    val isEmpty: Boolean
        get() = interfaces.isEmpty()

    fun has(key: String): Boolean = interfaces.containsKey(key)

    fun item(key: String): ArchetypeLibraryInterface {
        require(has(key)) { "no archetype library with key $key" }
        return interfaces.getValue(key)
    }

    /** True if the library at [path] has been added. */
    fun hasPath(path: String): Boolean = interfaceAtPath(path) != null

    /** The library at [path]. Requires [hasPath]. */
    fun itemAtPath(path: String): ArchetypeLibraryInterface =
        requireNotNull(interfaceAtPath(path)) { "no archetype library at $path" }

    override fun iterator(): Iterator<ArchetypeLibraryInterface> = interfaces.values.iterator()

    /**
     * True if [path] is a library that can be added: a valid library directory (see
     * [ArchetypeLibraryInterface.validLibraryPath]), not already added, whose key isn't that of a
     * library already added.
     */
    fun validCandidateLibrary(path: String): Boolean =
        ArchetypeLibraryInterface.validLibraryPath(path) && !hasPath(path) &&
            !has(ArchetypeLibraryDefinition.readFrom(ArchetypeLibraryInterface.definitionFile(path)).key)

    /**
     * Add the library at [path], its messages going to [logger] (see
     * [ArchetypeLibraryInterface.logger]), shredding its legacy single-file archetypes first (if
     * changed).
     */
    fun extend(path: String, logger: Logger = Logger) {
        require(validCandidateLibrary(path)) { "not a valid new archetype library: $path" }
        Logger.trace { "    ---------- READ library at $path ---------" }
        val libIf = ArchetypeLibraryInterface(path)
        libIf.logger = logger
        libIf.shred()
        interfaces[libIf.key] = libIf
    }

    // -------------------------------- Libraries --------------------------------

    /** The in-memory library with [key], built if not already. */
    fun library(key: String): ArchetypeLibrary = item(key).library

    fun useLibrary(key: String, refresh: Boolean) {
        currentLibraryName = key
        useCurrentLibrary(refresh)
    }

    /** Switch to the current library. [refresh] forces the in-memory library to be rebuilt from source. */
    fun useCurrentLibrary(refresh: Boolean) {
        require(isCurrentLibraryValid)
        if (refresh)
            item(currentLibraryName).refreshLibrary()
        library(currentLibraryName)
    }

    /** Application-wide archetype library access. Requires [isCurrentLibraryValid]. */
    val currentLibrary: ArchetypeLibrary
        get() {
            require(isCurrentLibraryValid)
            return library(currentLibraryName)
        }

    val currentLibraryInterface: ArchetypeLibraryInterface
        get() = item(currentLibraryName)

    val hasCurrentLibrary: Boolean
        get() = has(currentLibraryName)

    /** True if the current library's directory exists and can be loaded. */
    val isCurrentLibraryValid: Boolean
        get() = hasCurrentLibrary && item(currentLibraryName).isValid

    /**
     * Build every library, so that the full hierarchy — file-system and semantic trees alike — is
     * built at startup rather than lazily on first selection.
     */
    fun populateAll() {
        interfaces.values.forEach { it -> it.library }
    }

    // -------------------------------- Implementation --------------------------------

    private fun interfaceAtPath(path: String): ArchetypeLibraryInterface? {
        val canonicalPath = File(path).canonicalPath
        return interfaces.values.firstOrNull { it -> File(it.rootPath).canonicalPath == canonicalPath }
    }
}
