package org.splashform.ammUtils.objectGraph

/**
 * Object representation of a path in an object graph ('OG'). This abstraction supports a path
 * concept similar to, and convertible to, Xpath paths. An OG path is a simplified form of an
 * Xpath, and contains 'predicate' sections, e.g. /items[at0004] which in pure Xpath would be
 * /items[@node_id = 'at0004'].
 *
 * The Eiffel `OG_PATH` has seven differently-named creation procedures. Here, the single
 * general-purpose constructor plus the copy and parse-from-string constructors cover all but
 * the two shortest-segment, flag-only variants and the predicate-stripping variant, which
 * remain as thin companion wrappers around the constructor (`makeRoot`/`makeAbsolute`/
 * `makeRelative`/`makeMovable`/`makePureFromString`) purely for call-site readability — the
 * constructor itself is public and is the real construction mechanism.
 */
class OgPath(
    segments: MutableList<OgPathItem> = mutableListOf(),
    isAbsolute: Boolean = false,
    isMovable: Boolean = false,
    isTerminal: Boolean = false
) : Iterable<OgPathItem> {

    /** A deep copy of [other]. */
    constructor(other: OgPath) : this(
        other.items.mapTo(mutableListOf()) { OgPathItem(it) },
        other.isAbsolute,
        other.isMovable,
        other.isTerminal
    )

    /** Parse [pathString] into a path. */
    constructor(pathString: String) : this(
        OgPathParser.parse(pathString) ?: throw IllegalArgumentException("invalid OG path: $pathString")
    )

    internal val items: MutableList<OgPathItem> = segments

    /** True if this path is relative to the root of the hierarchical structure. */
    var isAbsolute: Boolean = isAbsolute
        private set

    /**
     * True if this path is a pattern which may apply anywhere from the reference point down.
     * Corresponds to Xpath '//' paths.
     */
    var isMovable: Boolean = isMovable
        private set

    /**
     * True if this path refers to a node which is the last addressable node in a chain (not
     * necessarily a leaf node in the structure, however, since leaf nodes often have no
     * addressing).
     */
    var isTerminal: Boolean = isTerminal
        internal set

    companion object {

        /** Make a root path, i.e. "/". */
        fun makeRoot(): OgPath = OgPath(isAbsolute = true)

        /** Make a path of the form /attr[xxx]/attr/attr[xxx]... */
        fun makeAbsolute(segment: OgPathItem): OgPath = OgPath(mutableListOf(segment), isAbsolute = true)

        /** Make a path of the form attr[xxx]/attr[xxx]... */
        fun makeRelative(segment: OgPathItem): OgPath = OgPath(mutableListOf(segment))

        /** Make a path of the form //attr[xxx]/attr[xxx]..., equivalent to an Xpath "//" path. */
        fun makeMovable(segment: OgPathItem): OgPath = OgPath(mutableListOf(segment), isMovable = true)

        /** Parse [s] into a path containing no predicates, stripping them first if necessary. */
        fun makePureFromString(s: String): OgPath = OgPath(stripPredicates(s))

        /** True if [path] parses as a valid OG path string. */
        fun isValidPathString(path: String): Boolean {
            require(path.isNotEmpty()) { "not a_path.is_empty" }
            return OgPathParser.isValid(path)
        }

        private fun stripPredicates(path: String): String = buildString {
            var i = 0
            while (i < path.length) {
                if (path[i] == '[') {
                    while (i < path.length && path[i] != ']') i++
                } else {
                    append(path[i])
                }
                i++
            }
        }
    }

    override fun iterator(): Iterator<OgPathItem> = items.iterator()

    // -------- Access --------

    fun itemAt(index: Int): OgPathItem {
        require(index in items.indices) { "i > 0 and i <= count" }
        return items[index]
    }

    fun first(): OgPathItem {
        require(items.isNotEmpty()) { "not is_empty" }
        return items.first()
    }

    fun last(): OgPathItem {
        require(items.isNotEmpty()) { "not is_empty" }
        return items.last()
    }

    val count: Int
        get() = items.size

    /** The parent path of the current path, i.e. the same path minus the last segment. */
    fun parentPath(): OgPath {
        require(!isRoot) { "not is_root" }
        val result = OgPath(this)
        result.items.removeAt(result.items.lastIndex)
        return result
    }

    /** The current path minus its first segment. */
    fun subPath(): OgPath = subPathFrom(1)

    /** The section of the current path from item [fromIndex] (0-based) to the end. */
    fun subPathFrom(fromIndex: Int): OgPath {
        require(fromIndex in items.indices) { "valid start index" }
        val result = makeRelative(OgPathItem(items[fromIndex]))
        if (isTerminal) result.isTerminal = true
        for (i in (fromIndex + 1) until items.size) {
            result.items.add(OgPathItem(items[i]))
        }
        return result
    }

    /** Last object node id in the path if it exists, else an empty string. */
    fun lastObjectNodeId(): String {
        for (i in items.indices.reversed()) {
            if (items[i].isAddressable) return items[i].objectId
        }
        return ""
    }

    /** A deep copy of this path. */
    fun deepTwin(): OgPath = OgPath(this)

    // -------- Status Report --------

    /** True if this path refers to the root node, i.e. it is the path '/'. */
    val isRoot: Boolean
        get() = items.isEmpty() && isAbsolute

    val isEmpty: Boolean
        get() = items.isEmpty()

    /** True if this path has a leading compressed path in its first attribute. */
    val isCompressed: Boolean
        get() = items.isNotEmpty() && items.first().isCompressed

    /** True if this path has only one segment. */
    val isFinal: Boolean
        get() = items.size == 1

    /** True if there is at least one addressable item (i.e. predicate) in this path. */
    val hasAddressableItem: Boolean
        get() = items.any { it.isAddressable }

    // -------- Validation --------

    /** True if the parsed form of [path] matches the leading segments of this path. */
    fun matches(path: String): Boolean {
        require(isValidPathString(path)) { "valid_path_string" }
        val other = OgPathParser.parse(path) ?: return false
        if (other.items.size > items.size) return false
        return other.items.indices.all { items[it] == other.items[it] }
    }

    // -------- Modification --------

    fun removeFirst() {
        items.removeAt(0)
    }

    fun removeLast() {
        items.removeAt(items.lastIndex)
    }

    /** Add a segment to the end. */
    fun appendSegment(item: OgPathItem) {
        require(!item.isCompressed) { "Segment_not_compressed" }
        items.add(item)
    }

    /** Add a segment to the front. */
    fun prependSegment(item: OgPathItem) {
        require(!isCompressed) { "Not_compressed" }
        items.add(0, item)
    }

    /** Add [path] to the end. */
    fun appendPath(path: OgPath) {
        require(!path.isCompressed) { "Path_not_compressed" }
        items.addAll(path.items)
    }

    /** Add [path] to the beginning, and copy isAbsolute/isMovable if necessary. */
    fun prependPath(path: OgPath) {
        require(!isCompressed) { "Not_compressed" }
        val existing = ArrayList(items)
        items.clear()
        items.addAll(path.items)
        items.addAll(existing)
        isAbsolute = path.isAbsolute
        isMovable = path.isMovable
    }

    /**
     * Set the attrName of the first item to a path ending in an attribute rather than the
     * usual single attribute name; used for differential path processing.
     */
    fun compressPath(path: String) {
        require(path.isNotEmpty()) { "Path_valid" }
        items.first().setCompressedAttr(path)
    }

    // -------- Status Setting --------

    fun setAbsolute() {
        isAbsolute = true
    }

    fun setMovable() {
        isMovable = true
    }

    // -------- Output --------

    fun asString(): String = buildString {
        if (isAbsolute) {
            append(OgDefinitions.SEGMENT_SEPARATOR)
        } else if (isMovable) {
            append(OgDefinitions.MOVABLE_LEADER)
        }
        for ((idx, pathItem) in items.withIndex()) {
            if (pathItem.isFeatureCall) break
            append(pathItem.asString())
            if (idx != items.lastIndex) append(OgDefinitions.SEGMENT_SEPARATOR)
        }
    }

    override fun equals(other: Any?): Boolean = other is OgPath && asString() == other.asString()

    override fun hashCode(): Int = asString().hashCode()

    override fun toString(): String = asString()
}
