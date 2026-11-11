package org.splashform.archetypeLibrary

/**
 * Representation of an archetype library on some medium such as a file system.
 *
 * Converted from
 * the Eiffel `ARCHETYPE_LIBRARY_SOURCE`, trimmed to what [ArchetypeLibraryFileSource]'s directory walk
 * actually needs.
 *
 * Not converted:
 *  - `errors: ERROR_ACCUMULATOR` — the shared validator/error-collection infrastructure isn't
 *    converted; subclasses log via the shared `Logger` instead (see [ArchetypeMiniParser]'s class doc).
 *  - `filesysNodeForPath`/`createFilesysNodeForPath` and the base `putArchetype`/`removeArchetype`
 *    that use them — [ArchetypeFileSource]'s own directory walk builds the filesystem tree
 *    directly with a folder stack as it recurses, and never calls these; in the Eiffel original
 *    they exist only to support adding a single new file to an already-populated library (an
 *    incremental-editing scenario out of scope for Task03).
 */
abstract class ArchetypeLibrarySource : Iterable<ArchLibArchetype> {

    abstract val fullPath: String

    /** Contents of the last opened archetype file. */
    abstract val text: String?

    /** Modification time of the last opened file, for comparison purposes. */
    abstract val textTimestamp: Long

    /** Tree representing the filesystem structure of the library; created by [populate]. */
    lateinit var itemTree: ArchLibArtefactTypeItem
        protected set

    /** List of all archetypes (including templates and template overlays) found in this directory tree, keyed by physical id. */
    protected val archPhysIdIndex: MutableMap<String, ArchLibArchetype> = mutableMapOf()

    /** Archetype added by the last call to [putArchetypeFromFile]. */
    var lastAddedArchetype: ArchLibArchetype? = null
        protected set

    fun archetypeWithId(id: String): ArchLibArchetype {
        require(hasArchetypeWithId(id))
        return archPhysIdIndex.getValue(id)
    }

    fun hasArchetypeWithId(archetypeId: String): Boolean = archPhysIdIndex.containsKey(archetypeId)

    protected fun resetItemTree(library: ArchetypeLibrary) {
        itemTree = ArchLibArtefactTypeItem(library, ARCHETYPE_CATEGORY)
    }

    override fun iterator(): Iterator<ArchLibArchetype> = archPhysIdIndex.values.iterator()

    abstract fun isValidPath(path: String): Boolean
    abstract fun isValidDirectory(path: String): Boolean
    abstract fun isValidDirectoryPart(path: String): Boolean

    /**
     * Populate from the shredded file area at [fullPath], creating the items of [library], the
     * library being built from this source.
     */
    abstract fun populate(library: ArchetypeLibrary)

    /** Add the archetype designated by [fullPath] to this repository. */
//    abstract fun putArchetypeFromFile(fullPath: String)
//
//    abstract fun readTextFromFile(fullPath: String)
//
//    abstract fun saveTextToFile(fullPath: String, text: String)

    companion object {
        private const val ARCHETYPE_CATEGORY: String = "archetypes"
    }
}
