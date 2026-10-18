package org.splashform.archetypeLibrary

import org.splashform.grammarUtils.Logger

/**
 * Set of archetype libraries read by the tool at startup, keyed by "maintainer-short_name".
 * Converted from the Eiffel `ARCHETYPE_LIBRARY_INTERFACES`.
 *
 * `extend_new`/`make_new` (creating a brand-new library) are not converted — see
 * [ArchetypeLibraryInterface]'s class doc.
 */
class ArchetypeLibraryInterfaces : Iterable<ArchetypeLibraryInterface> {

    private val interfaces: MutableMap<String, ArchetypeLibraryInterface> = mutableMapOf()

    /** Library interfaces that failed to load (no definition file found). */
    val failedInterfaces: MutableList<ArchetypeLibraryInterface> = mutableListOf()

    fun item(libShortName: String): ArchetypeLibraryInterface {
        require(has(libShortName))
        return interfaces.getValue(libShortName)
    }

    val keys: List<String>
        get() = interfaces.keys.toList()

    fun has(libKey: String): Boolean = interfaces.containsKey(libKey)

    fun hasItem(libIf: ArchetypeLibraryInterface): Boolean = interfaces.values.contains(libIf)

    val isEmpty: Boolean
        get() = interfaces.isEmpty()

    fun removeFailedInterface(libIf: ArchetypeLibraryInterface) {
        failedInterfaces.remove(libIf)
    }

    override fun iterator(): Iterator<ArchetypeLibraryInterface> = interfaces.values.iterator()

    internal fun removeRepository(repositoryKey: String) {
        val removalKeys = interfaces.values.filter { it -> it.repositoryKey == repositoryKey }.map { it -> it.key }
        removalKeys.forEach { it -> interfaces.remove(it) }
    }

    internal fun clear() {
        interfaces.clear()
    }

    internal fun remove(libraryKey: String) {
        require(has(libraryKey))
        interfaces.remove(libraryKey)
    }

    internal fun extend(path: String, repositoryKey: String) {
        Logger.trace{"    ---------- READ library at $path ---------"}

        val archLibIf = ArchetypeLibraryInterface(path, repositoryKey)
        if (archLibIf.hasDefinition)
            interfaces[archLibIf.key] = archLibIf
        else
            failedInterfaces.add(archLibIf)
    }

    /** Reload an existing library interface's definition, which could change its key. */
    fun reload(archLibIf: ArchetypeLibraryInterface) {
        require(archLibIf.hasDefinition && has(archLibIf.key))
        val oldKey = archLibIf.key
        archLibIf.reloadLibraryDefinition()
        if (archLibIf.key != oldKey) {
            interfaces.remove(oldKey)
            interfaces[archLibIf.key] = archLibIf
        }
    }
}
