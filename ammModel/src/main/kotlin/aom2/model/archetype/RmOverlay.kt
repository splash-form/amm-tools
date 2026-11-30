package org.splashform.aom2.model.archetype

/** The visibility of an RM attribute or archetype node, e.g. in a form. */
enum class VisibilityType {
    HIDE,
    SHOW;

    companion object {
        /** The visibility of the ODIN value [value] (`hide`, `show`); null if none. */
        fun fromKeyword(value: String): VisibilityType? = entries.firstOrNull { it -> it.keyword == value }
    }

    /** The ODIN value of this visibility: `hide`, `show`. */
    val keyword: String
        get() = name.lowercase()
}

/**
 * The visibility of an RM attribute or archetype node ([visibility]), and the alias of its name
 * ([alias], a term code, e.g. `local::at12`, without brackets).
 */
class RmVisibility(visibility: VisibilityType?, alias: String?) {

    val visibility: VisibilityType? = visibility

    val alias: String? = alias

    fun deepCopy(): RmVisibility = RmVisibility(visibility, alias)

    override fun equals(other: Any?): Boolean =
        other is RmVisibility && other.visibility == visibility && other.alias == alias

    override fun hashCode(): Int = 31 * (visibility?.hashCode() ?: 0) + (alias?.hashCode() ?: 0)
}

/**
 * The `rm_overlay` section of an archetype: settings of RM attributes and archetype nodes for
 * their use at run time, by path. So far only their visibility and aliases ([rmVisibility]):
 *
 *     rm_overlay
 *         rm_visibility = <
 *             ["/path/to[id4]/node[id213]/rm/attribute"] = <
 *                 visibility = <"show">
 *                 alias = <[local::at12]>
 *             >
 *         >
 *
 * In a template, the paths are from its root, through the archetype roots it includes; in an
 * operational template, the overlays of the archetypes and templates included are merged in,
 * their paths prefixed by those of their roots (see [mergeFrom]).
 */
class RmOverlay {

    /** The visibility settings, keyed by path. */
    val rmVisibility: MutableMap<String, RmVisibility> = linkedMapOf()

    val isEmpty: Boolean
        get() = rmVisibility.isEmpty()

    fun deepCopy(): RmOverlay = RmOverlay().also { it -> rmVisibility.forEach { (path, v) -> it.rmVisibility[path] = v.deepCopy() } }

    /**
     * Add the settings of [other] whose paths, prefixed by [pathPrefix] (e.g. the path of an
     * archetype root), are not here already, or all of them if [overriding].
     */
    fun mergeFrom(other: RmOverlay, pathPrefix: String = "", overriding: Boolean = false) {
        other.rmVisibility.forEach { (path, v) ->
            val fullPath = prefixedPath(pathPrefix, path)
            if (overriding || fullPath !in rmVisibility)
                rmVisibility[fullPath] = v.deepCopy()
        }
    }

    private fun prefixedPath(prefix: String, path: String): String = when {
        prefix.isEmpty() || prefix == PATH_SEPARATOR -> path
        path == PATH_SEPARATOR -> prefix
        else -> prefix.removeSuffix(PATH_SEPARATOR) + path
    }

    private companion object {
        const val PATH_SEPARATOR: String = "/"
    }
}
