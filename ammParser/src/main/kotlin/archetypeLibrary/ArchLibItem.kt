package org.splashform.archetypeLibrary

import org.splashform.aom2.common.AmmDefinitions

/**
 * Node in a tree describing the contents of an archetype library/directory, converted from the
 * Eiffel `ARCH_LIB_ITEM`. Each item refers to the [library] it belongs to, rather than assuming
 * it is the application's current library.
 *
 * Not converted from the Eiffel original:
 *  - `IDENTIFIED_TOOL_ARTEFACT`'s `global_artefact_identifier` — only used for GUI history
 *    tracking (`SELECTION_HISTORY`/`ARCHETYPE_LIBRARY_SELECTION_HISTORY`), which is out of scope.
 *  - `BMM_DEFINITIONS` inheritance (only needed by the RM-class-tree descendants `ARCH_LIB_MODEL`/
 *    `ARCH_LIB_PACKAGE`/`ARCH_LIB_CLASS`, themselves deferred pending BMM integration).
 */
abstract class ArchLibItem(library: ArchetypeLibrary) : Iterable<ArchLibItem>, Comparable<ArchLibItem> {

    /** Library this item belongs to. */
    val library: ArchetypeLibrary = library

    /** Name distinguishing the type of item and the group to which its repository belongs. */
    abstract val groupName: String

    /**
     * Semantic name of this node, relative to its parent concept — a class/package name, or an
     * archetype's id. Used to generate the ontological [path].
     */
    abstract val qualifiedName: String

    /** Lower-case form of [qualifiedName], for case-insensitive matching. */
    val qualifiedKey: String
        get() = qualifiedName.lowercase()

    /** Name of this node to use in a display context. */
    abstract val name: String

    /** Path from the root of the directory structure down to this node. */
    val path: String
        get() = (parent?.let { it -> it.path + SEMANTIC_PATH_SEPARATOR } ?: "") + name

    val depth: Int
        get() = path.count { it == SEMANTIC_PATH_SEPARATOR_CHAR }

    private var parentBacking: ArchLibItem? = null

    /**
     * Parent node, or null if this is a root. Declared `open` so [ArchLibModelItem] can narrow
     * it covariantly to `ArchLibModelItem`, mirroring the Eiffel original's per-subclass
     * covariant redefinition of this attribute's type (not expressible as a Kotlin `var`
     * override — only a `val` getter can narrow covariantly).
     */
    open val parent: ArchLibItem?
        get() = parentBacking

    internal fun setParent(aParent: ArchLibItem) {
        parentBacking = aParent
    }

    /** True if this node is the root of the tree. */
    val isRoot: Boolean
        get() = parent == null

    /** True if there are any artefacts at or below this point. */
    abstract val hasArtefacts: Boolean

    protected val childrenList: MutableList<ArchLibItem> = mutableListOf()

    /** Child nodes, kept sorted by [qualifiedName]. */
    val children: List<ArchLibItem>
        get() = childrenList

    val hasChildren: Boolean
        get() = childrenList.isNotEmpty()

    fun hasChild(child: ArchLibItem): Boolean = child in childrenList

    fun hasChildWithQualifiedKey(key: String): Boolean {
        require(key == key.lowercase())
        return childrenList.any { it -> it.qualifiedKey == key }
    }

    fun hasChildWithName(aName: String): Boolean {
        require(aName == aName.lowercase())
        return childrenList.any { it -> it.name == aName }
    }

    /** True if any direct child matches [test]. */
    fun hasMatchingChildren(test: (ArchLibItem) -> Boolean): Boolean = childrenList.any { it -> test(it) }

    fun childWithQualifiedKey(key: String): ArchLibItem {
        require(hasChildWithQualifiedKey(key))
        return childrenList.first { it -> it.qualifiedKey == key }
    }

    fun childWithName(aName: String): ArchLibItem {
        require(hasChildWithName(aName))
        return childrenList.first { it -> it.name == aName }
    }

    val firstChild: ArchLibItem?
        get() = childrenList.firstOrNull()

    /** Count of direct children that are archetypes. */
    val localArchetypeCount: Int
        get() = childrenList.count { it -> it is ArchLibArchetype }

    /** Tool-wide category for this artefact, useful for indexing visual type indicators like icons. */
    val globalArtefactCategory: String
        get() = groupName

    internal open fun putChild(child: ArchLibItem) {
        require(child !== this && !hasChild(child))
        childrenList.add(child)
        childrenList.sortBy { it -> it.qualifiedName }
        child.setParent(this)
        resetSubtreeArtefactCount()
    }

    internal fun removeChild(child: ArchLibItem) {
        require(hasChild(child))
        childrenList.remove(child)
        resetSubtreeArtefactCount()
    }

    internal fun wipeOut() {
        childrenList.clear()
    }

    override fun compareTo(other: ArchLibItem): Int = qualifiedName.compareTo(other.qualifiedName)

    override fun iterator(): Iterator<ArchLibItem> = childrenList.iterator()

    // -------- Artefact counts --------

    private var subtreeArtefactCountsCache: Map<String, Int>? = null

    /** Counts of archetype descendants, keyed by artefact type (archetype, template, ...). */
    val subtreeArtefactCounts: Map<String, Int>
        get() {
            subtreeArtefactCountsCache?.let { return it }
            val counts = AmmDefinitions.ARTEFACT_TYPES.associateWith { 0 }.toMutableMap()
            for (child in childrenList) {
                for (type in AmmDefinitions.ARTEFACT_TYPES) {
                    counts[type] = counts.getValue(type) + child.subtreeArtefactCounts.getValue(type)
                }
                if (child is ArchLibArchetype)
                    counts[child.artefactType] = counts.getValue(child.artefactType) + 1
            }
            subtreeArtefactCountsCache = counts
            return counts
        }

    /** Number of artefacts below this node of the types mentioned in [artefactTypes]. */
    fun subtreeArtefactCount(artefactTypes: List<String>): Int =
        artefactTypes.sumOf { type -> subtreeArtefactCounts.getValue(type) }

    /** Number of artefacts below this node of any type. */
    val subtreeArtefactTotal: Int
        get() = subtreeArtefactCounts.values.sum()

    protected fun resetSubtreeArtefactCount() {
        subtreeArtefactCountsCache = null
        var node: ArchLibItem? = parent
        while (node != null) {
            node.subtreeArtefactCountsCache = null
            node = node.parent
        }
    }

    companion object {
        const val SEMANTIC_PATH_SEPARATOR: String = "/"
        const val SEMANTIC_PATH_SEPARATOR_CHAR: Char = '/'
    }
}
