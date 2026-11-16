package org.splashform.awbGui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image as SkiaImage
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchLibArtefactTypeItem
import org.splashform.archetypeLibrary.ArchLibClass
import org.splashform.archetypeLibrary.ArchLibDomain
import org.splashform.archetypeLibrary.ArchLibFilesysItem
import org.splashform.archetypeLibrary.ArchLibItem
import org.splashform.archetypeLibrary.ArchLibPackage
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.archetypeLibrary.ArchLibTemplateOverlay
import org.splashform.archetypeLibrary.ArchetypeLibrary
import org.splashform.workbenchUi.TreeItem
import org.splashform.workbenchUi.TreeSource

/**
 * The tree of the archetypes of [library] in [mode]: by RM class ([ArchetypeLibrary.semanticTree],
 * with each specialised archetype under its parent), or by file (the tree of the directories of
 * its source, [org.splashform.archetypeLibrary.ArchetypeLibrarySource.itemTree]). Only the nodes
 * with archetypes under them are shown. An archetype has the same id in both trees, so that it can
 * be found again when switching between them.
 */
class LibraryTreeSource(library: ArchetypeLibrary, mode: LibraryTreeMode) : TreeSource {

    val library: ArchetypeLibrary = library

    val mode: LibraryTreeMode = mode

    private val root: ArchLibItem
        get() = when (mode) {
            LibraryTreeMode.SEMANTIC -> library.semanticTree
            LibraryTreeMode.FILES -> library.libraryAccess.source.itemTree
        }

    override fun roots(): List<TreeItem> = items(root, mode.name)

    override fun children(item: TreeItem): List<TreeItem> =
        when (val payload = item.payload) {
            // the specialisations of an archetype are under it in the semantic tree only
            is ArchLibArchetype -> if (mode == LibraryTreeMode.SEMANTIC) items(payload, item.id) else emptyList()
            is ArchLibItem -> items(payload, item.id)
            else -> emptyList()
        }

    /** The nodes of the children of [parent] (whose node has [parentId]) with archetypes. */
    private fun items(parent: ArchLibItem, parentId: String): List<TreeItem> =
        parent.children
            .filter { it -> it is ArchLibArchetype || it.subtreeArtefactTotal > 0 }
            .map { it -> treeItem(it, parentId) }

    private fun treeItem(item: ArchLibItem, parentId: String): TreeItem =
        when (item) {
            is ArchLibArchetype -> TreeItem(archetypeId(item), item.name, item.artefactType, mode == LibraryTreeMode.SEMANTIC && item.hasChildren, item)
            else -> TreeItem("$parentId/${item.qualifiedName}", "${item.name} (${item.subtreeArtefactTotal})", item.groupName, true, item)
        }

    companion object {
        /** The id of the node of [archetype], in either tree. */
        fun archetypeId(archetype: ArchLibArchetype): String = "archetype:${archetype.qualifiedName}"
    }
}

/**
 * The icons of the archetype workbench (from the ADL Workbench): of the nodes of the trees of
 * libraries, by kind and, for archetypes, compile state; and of the RM classes of openEHR.
 */
object AwbIcons {

    private val painters: MutableMap<String, Painter?> = mutableMapOf()

    /** The icon of [item] in the tree of a library. */
    fun painter(item: ArchLibItem): Painter? =
        when (item) {
            is ArchLibArchetype -> icon(ARCHETYPE_DIR, archetypeIconName(item))
            is ArchLibClass -> rmClassIcon(item) ?: icon(ARCHETYPE_DIR, "model")
            is ArchLibPackage, is ArchLibDomain -> icon(ARCHETYPE_DIR, "model_group")
            is ArchLibFilesysItem -> icon(ARCHETYPE_DIR, "file_folder")
            is ArchLibArtefactTypeItem -> icon(ARCHETYPE_DIR, "archetype_category")
            else -> null
        }

    /** The icon [name] of the tools. */
    fun tool(name: String): Painter? = icon(ARCHETYPE_DIR, name)

    /**
     * The name of the icon of [archetype]: by kind (archetype, template, template overlay) and
     * compile state (not compiled, under way, failed, valid with warnings, valid).
     */
    fun archetypeIconName(archetype: ArchLibArchetype): String {
        val kind = when (archetype) {
            is ArchLibTemplateOverlay -> "template_overlay"
            is ArchLibTemplate -> "template"
            else -> "archetype"
        }
        val state = archetype.compilationState
        val suffix = when {
            state == CompilationState.VALIDATED && archetype.errors.warningCount > 0 -> "_warning"
            state == CompilationState.VALIDATED -> "_valid"
            state.code < 0 -> "_parse_failed"
            state == CompilationState.UNREAD -> ""
            else -> "_parsed"
        }
        return kind + suffix
    }

    /** The icon of the RM class of [item], if one of openEHR with an icon. */
    private fun rmClassIcon(item: ArchLibClass): Painter? {
        val publisher = generateSequence(item.parent) { it -> it.parent }.filterIsInstance<ArchLibPackage>().firstOrNull()
            ?.qualifiedName?.substringBefore('-')?.lowercase()
        return if (publisher == OPENEHR) icon(OPENEHR_RM_DIR, item.name.lowercase()) else null
    }

    private fun icon(directory: String, name: String): Painter? {
        val path = "/$directory/$name.png"
        return painters.getOrPut(path) {
            AwbIcons::class.java.getResourceAsStream(path)?.use { it ->
                BitmapPainter(SkiaImage.makeFromEncoded(it.readBytes()).toComposeImageBitmap())
            }
        }
    }

    private const val ARCHETYPE_DIR: String = "icons/archetype"
    private const val OPENEHR_RM_DIR: String = "icons/rm/openehr"
    private const val OPENEHR: String = "openehr"
}

/** The icon of the node [item] of a tree of a library. */
@Composable
fun libraryTreeIcon(item: TreeItem): Painter? =
    (item.payload as? ArchLibItem)?.let { it -> AwbIcons.painter(it) }

// ---- Search ----

/**
 * The search of the nodes of a tree of a library: those whose text (the id of an archetype, else
 * the name of the node) matches the text searched for anywhere in it, ignoring case. The text is
 * a regular expression (e.g. `.*BP.*v1`), or, if not a valid one, taken literally.
 */
class LibraryTreeSearch(source: LibraryTreeSource) {

    val source: LibraryTreeSource = source

    /** The path (from a root) of each node of the tree, depth first. */
    private val paths: List<List<TreeItem>> by lazy {
        fun pathsUnder(path: List<TreeItem>): List<List<TreeItem>> =
            listOf(path) + source.children(path.last()).flatMap { it -> pathsUnder(path + it) }
        source.roots().flatMap { it -> pathsUnder(listOf(it)) }
    }

    /** The paths of the nodes matching [text] (see [LibraryTreeSearch]); at most [limit]. */
    fun matches(text: String, limit: Int = MAX_MATCHES): List<List<TreeItem>> {
        val pattern = pattern(text) ?: return emptyList()
        return paths.asSequence().filter { it -> pattern.containsMatchIn(searchText(it.last())) }.take(limit).toList()
    }

    companion object {
        /** The text of the node [item] searched in. */
        fun searchText(item: TreeItem): String =
            when (val payload = item.payload) {
                is ArchLibArchetype -> payload.qualifiedName
                is ArchLibItem -> payload.name
                else -> item.label
            }

        /** The pattern of [text]: as a regular expression if one, else literally; null if blank. */
        fun pattern(text: String): Regex? {
            val key = text.trim()
            return when {
                key.isEmpty() -> null
                else -> runCatching { Regex(key, RegexOption.IGNORE_CASE) }.getOrElse { _ -> Regex(Regex.escape(key), RegexOption.IGNORE_CASE) }
            }
        }

        private const val MAX_MATCHES: Int = 200
    }
}
