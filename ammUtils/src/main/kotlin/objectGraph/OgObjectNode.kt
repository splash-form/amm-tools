package org.splashform.ammUtils.objectGraph

/**
 * Non-terminal object node in an object graph: holds [OgAttributeNode] children, each of which
 * in turn holds object-level children (leaves, nodes, or proxies).
 */
open class OgObjectNode(nodeId: String) : OgNode<OgAttributeNode>(nodeId) {

    @Deprecated("deprecated form of node creation; all nodes should have ids")
    constructor() : this(OgDefinitions.ANONYMOUS_NODE_ID)

    /** True if this node has a proper node id, i.e. not something like "unknown" or "unknown_1". */
    override val isAddressable: Boolean
        get() = !nodeId.startsWith(OgDefinitions.ANONYMOUS_NODE_ID)

    /** All paths below this point (including the root path itself, if this is the root). */
    open val pathMap: Map<OgPath, OgItem>
        get() {
            val result = LinkedHashMap<OgPath, OgItem>()
            for (childAttr in this) {
                val attrPath = OgPath.makeRelative(OgPathItem(childAttr.nodeId))
                if (isRoot) attrPath.isAbsolute = true
                result[attrPath] = childAttr

                for (subChildObj in childAttr) {
                    if (subChildObj is OgObjectNode) {
                        for ((subPath, subItem) in subChildObj.pathMap) {
                            val aPath = subPath.deepTwin()
                            if (subChildObj.isAddressable) {
                                val siblingBypassTarget = (subChildObj as? OgObjectProxy)
                                    ?.takeIf { !it.hasSiblingTarget }
                                    ?.targetObject
                                if (siblingBypassTarget != null) {
                                    aPath.prependSegment(
                                        OgPathItem(childAttr.nodeId, siblingBypassTarget.nodeId)
                                    )
                                } else {
                                    aPath.prependSegment(
                                        OgPathItem(childAttr.nodeId, subChildObj.nodeId)
                                    )
                                }
                            } else {
                                aPath.prependSegment(OgPathItem(childAttr.nodeId))
                            }
                            childAttr.differentialPath?.let { aPath.prependPath(it.deepTwin()) }
                            if (isRoot) aPath.isAbsolute = true
                            result[aPath] = subItem
                        }
                    }

                    val leafPath = OgPath.makeRelative(OgPathItem(childAttr.nodeId, subChildObj.nodeId))
                    childAttr.differentialPath?.let { leafPath.prependPath(it.deepTwin()) }
                    if (isRoot) leafPath.isAbsolute = true
                    result[leafPath] = subChildObj
                }
            }
            if (isRoot) result[path] = this
            return result
        }

    /** Find the object node(s) at the relative path [path]. */
    fun objectNodesAtPath(path: String): List<OgItem> {
        val ogPath = OgPath(path)
        return if (ogPath.isRoot) listOf(this) else objectNodesAtCpath(compressPath(ogPath))
    }

    /** Find the attribute node corresponding to the terminal segment of [path]. */
    fun attributeNodesAtPath(path: String): List<OgAttributeNode> =
        attributeNodesAtCpath(compressPath(OgPath(path)))

    /** True if [path] exists in the object structure. */
    fun hasPath(path: String): Boolean {
        val ogPath = OgPath(path)
        return if (ogPath.isRoot) isRoot else hasCpath(compressPath(ogPath))
    }

    /** True if [path] refers to an object node in the structure. */
    fun hasObjectPath(path: String): Boolean {
        val ogPath = OgPath(path)
        return if (ogPath.isRoot) isRoot else objectNodesAtCpath(compressPath(ogPath)).isNotEmpty()
    }

    /** True if [path] refers to an attribute node in the structure. */
    fun hasAttributePath(path: String): Boolean {
        val ogPath = OgPath(path)
        return if (ogPath.isRoot) false else attributeNodesAtCpath(compressPath(ogPath)).isNotEmpty()
    }

    /** Change the name of an attribute. */
    fun replaceAttributeName(oldName: String, newName: String) {
        require(hasChildWithId(oldName)) { "Old_name_valid" }
        require(newName.isNotEmpty()) { "New_name_valid" }
        childWithId(oldName).setNodeId(newName)
    }

    // -------- Implementation (module-internal, mirroring the Eiffel `feature {OG_OBJECT_NODE}` export) --------

    /** True if there is any node at the possibly compressed path [cpath]. */
    internal open fun hasCpath(cpath: OgPath): Boolean {
        return if (cpath.isFinal) {
            val first = cpath.first()
            if (first.isAddressable) objectsAtPathSegment(first).isNotEmpty()
            else attributeAtPathSegment(first) != null
        } else {
            val childPath = cpath.subPath()
            objectsAtPathSegment(cpath.first()).any { it is OgObjectNode && it.hasCpath(childPath) }
        }
    }

    /** Find the child objects matching the possibly compressed path [cpath]. */
    internal open fun objectNodesAtCpath(cpath: OgPath): List<OgItem> {
        val childObjs = objectsAtPathSegment(cpath.first())
        return if (cpath.isFinal) {
            childObjs
        } else {
            val childPath = cpath.subPath()
            childObjs.filterIsInstance<OgObjectNode>().flatMap { it.objectNodesAtCpath(childPath) }
        }
    }

    /** Find the child attributes matching the possibly compressed path [cpath]. */
    internal open fun attributeNodesAtCpath(cpath: OgPath): List<OgAttributeNode> {
        return if (cpath.isFinal) {
            attributeAtPathSegment(cpath.first())?.let { listOf(it) } ?: emptyList()
        } else {
            val childPath = cpath.subPath()
            objectsAtPathSegment(cpath.first()).filterIsInstance<OgObjectNode>()
                .flatMap { it.attributeNodesAtCpath(childPath) }
        }
    }

    internal fun attributeAtPathSegment(segment: OgPathItem): OgAttributeNode? =
        if (hasChildWithId(segment.attrName)) childWithId(segment.attrName) else null

    internal fun objectsAtPathSegment(segment: OgPathItem): List<OgItem> {
        val attr = attributeAtPathSegment(segment) ?: return emptyList()
        return if (segment.isAddressable) {
            when {
                attr.hasChildWithId(segment.objectId) -> listOf(attr.childWithId(segment.objectId))
                attr.hasProxyChildWithTargetId(segment.objectId) -> listOf(attr.proxyChildWithTargetId(segment.objectId))
                else -> emptyList()
            }
        } else {
            attr.allChildren
        }
    }

    /**
     * If there is an attribute under this (root) object node with a differential path matching
     * a leading section of [path], generate a new path whose first attribute contains the
     * differential section in it; else return [path] unchanged.
     */
    private fun compressPath(path: OgPath): OgPath {
        require(!path.isCompressed) { "Path_valid" }
        if (!isRoot) return path

        val pathStr = path.asString()
        var candKey = ""
        for (childAttr in this) {
            val key = childAttr.nodeKey
            if (childAttr.hasDifferentialPath && pathStr.startsWith(key) && key.length > candKey.length) {
                candKey = key
            }
        }
        if (candKey.isEmpty()) return path

        val diffPath = childWithId(candKey).differentialPath ?: return path
        val result = path.subPathFrom(diffPath.count)
        result.compressPath(candKey)
        if (path.isAbsolute) result.isAbsolute = true
        return result
    }
}
