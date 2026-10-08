package org.splashform.ammUtils.objectGraph

/**
 * Object node that references another object elsewhere in the structure (an 'internal
 * reference'), via an absolute path from the root, which is treated as if it also existed
 * under this object.
 */
class OgObjectProxy(nodeId: String, refPath: String) : OgObjectNode(nodeId) {

    companion object {
        /** True if [path] is syntactically valid (does not check whether it resolves to anything). */
        fun isValidPath(path: String): Boolean = OgPath.isValidPathString(path)
    }

    /** The reference path, parsed; throws [IllegalArgumentException] if [refPath] is invalid. */
    val targetPath: OgPath = OgPath(refPath)

    /** Object at [targetPath], or null if the path does not resolve in the current structure. */
    val targetObject: OgObjectNode?
        get() {
            var root: OgItem = this
            while (root.parent != null) {
                root = root.parent!!
            }
            val rootObjectNode = root as? OgObjectNode ?: return null
            return rootObjectNode.objectNodesAtPath(targetPath.asString()).firstOrNull() as? OgObjectNode
        }

    override val pathMap: Map<OgPath, OgItem>
        get() = targetObject?.pathMap ?: emptyMap()

    /**
     * True if the target path is a sibling of the path of this proxy object. If so, paths
     * through this object should use this object's node id, and append the paths of the
     * children of the target; otherwise, they should bypass this node, and use the target
     * node and its children.
     */
    val hasSiblingTarget: Boolean
        get() = path.parentPath().asString() == targetPath.parentPath().asString()

    override fun hasCpath(cpath: OgPath): Boolean = targetObject?.hasCpath(cpath) ?: false

    override fun objectNodesAtCpath(cpath: OgPath): List<OgItem> =
        targetObject?.objectNodesAtCpath(cpath) ?: emptyList()

    override fun attributeNodesAtCpath(cpath: OgPath): List<OgAttributeNode> =
        targetObject?.attributeNodesAtCpath(cpath) ?: emptyList()
}
