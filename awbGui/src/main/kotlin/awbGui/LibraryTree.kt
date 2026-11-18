package org.splashform.awbGui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import org.splashform.bmmCompiler.BmmEnv
import org.splashform.bmmRepository.BmmRepository
import java.io.File
import java.util.IdentityHashMap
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
import org.splashform.bmmModel.metaModel.metaClass.BmmClass
import org.splashform.aom2.common.AmmDefinitions
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.bmmUi.BmmIcons
import org.splashform.bmmUi.RmIconSource
import org.splashform.bmmUi.RmIcons
import org.splashform.workbenchUi.SvgIcons
import org.splashform.workbenchUi.TreeItem
import org.splashform.workbenchUi.TreeSource

/**
 * The kinds of the artefacts of a library, each shown in a tree of its own: the archetypes, and
 * the templates (with their overlays). The [countedTypes] are those counted in the tree, of
 * [AmmDefinitions.ARTEFACT_TYPES], the [shownTypes] those shown in it.
 */
enum class LibraryArtefactKind(val title: String, val countedTypes: List<String>, val shownTypes: List<String>) {
    ARCHETYPES("Archetypes", listOf(AmmDefinitions.ARTEFACT_TYPE_ARCHETYPE), listOf(AmmDefinitions.ARTEFACT_TYPE_ARCHETYPE)),
    TEMPLATES(
        "Templates",
        listOf(AmmDefinitions.ARTEFACT_TYPE_TEMPLATE),
        listOf(AmmDefinitions.ARTEFACT_TYPE_TEMPLATE, AmmDefinitions.ARTEFACT_TYPE_TEMPLATE_OVERLAY)
    );

    /** True if [archetype] is of this kind. */
    fun includes(archetype: ArchLibArchetype): Boolean = archetype.artefactType in shownTypes

    /** The number of the artefacts of this kind in [library]. */
    fun count(library: ArchetypeLibrary): Int = library.semanticTree.subtreeArtefactCount(countedTypes)

    companion object {
        /** The kind of [archetype]. */
        fun of(archetype: ArchLibArchetype): LibraryArtefactKind = entries.firstOrNull { it -> it.includes(archetype) } ?: ARCHETYPES
    }
}

/**
 * The tree of the artefacts of [kind] of [library] in [mode]: by RM class ([ArchetypeLibrary.semanticTree]),
 * or by file (the tree of the directories of its source,
 * [org.splashform.archetypeLibrary.ArchetypeLibrarySource.itemTree]). By RM class, each specialised
 * archetype is under its parent; each template is under its RM class, or the template it specialises,
 * with its overlays under it (rather than under the archetypes they and it specialise). Only the nodes
 * with artefacts of [kind] under them are shown. An artefact has the same id in all the trees, so that it
 * can be found again when switching between them.
 */
class LibraryTreeSource(library: ArchetypeLibrary, mode: LibraryTreeMode, kind: LibraryArtefactKind) : TreeSource {

    val library: ArchetypeLibrary = library

    val mode: LibraryTreeMode = mode

    val kind: LibraryArtefactKind = kind

    private val root: ArchLibItem
        get() = when (mode) {
            LibraryTreeMode.SEMANTIC -> library.semanticTree
            LibraryTreeMode.FILES -> library.libraryAccess.source.itemTree
        }

    private val isSemantic: Boolean
        get() = mode == LibraryTreeMode.SEMANTIC

    override fun roots(): List<TreeItem> = items(root, mode.name)

    override fun children(item: TreeItem): List<TreeItem> =
        when (val payload = item.payload) {
            is ArchLibItem -> items(payload, item.id)
            else -> emptyList()
        }

    /** The nodes of the children of [parent] (whose node has [parentId]) shown. */
    private fun items(parent: ArchLibItem, parentId: String): List<TreeItem> =
        shownChildren(parent).map { it -> treeItem(it, parentId) }

    /** The children of [parent] shown in this tree (see [LibraryTreeSource]). */
    private fun shownChildren(parent: ArchLibItem): List<ArchLibItem> =
        when {
            // the specialisations of an artefact are under it in the tree by RM class only
            parent is ArchLibArchetype && !isSemantic -> emptyList()
            parent is ArchLibTemplate && isSemantic -> templatesUnder(parent) + parent.overlays
            isSemantic && kind == LibraryArtefactKind.TEMPLATES -> parent.children.flatMap { it ->
                when (it) {
                    is ArchLibTemplate -> listOf(it)
                    is ArchLibArchetype -> templatesUnder(it)
                    else -> listOfNotNull(it.takeIf { _ -> hasShownArtefacts(it) })
                }
            }
            else -> parent.children.filter { it ->
                when (it) {
                    is ArchLibArchetype -> kind.includes(it)
                    else -> hasShownArtefacts(it)
                }
            }
        }

    /** The templates under [item] in [ArchetypeLibrary.semanticTree], not under another template. */
    private fun templatesUnder(item: ArchLibItem): List<ArchLibTemplate> =
        item.children.flatMap { it ->
            when (it) {
                is ArchLibTemplate -> listOf(it)
                is ArchLibTemplateOverlay -> emptyList()
                is ArchLibArchetype -> templatesUnder(it)
                else -> emptyList()
            }
        }

    /**
     * True if [item] has artefacts shown under it; by RM class, those counted, since the overlays
     * are not under their template in [ArchetypeLibrary.semanticTree].
     */
    private fun hasShownArtefacts(item: ArchLibItem): Boolean =
        item.subtreeArtefactCount(if (isSemantic) kind.countedTypes else kind.shownTypes) > 0

    private fun treeItem(item: ArchLibItem, parentId: String): TreeItem =
        when (item) {
            is ArchLibArchetype -> TreeItem(archetypeId(item), item.name, item.artefactType, shownChildren(item).isNotEmpty(), item)
            else -> TreeItem("$parentId/${item.qualifiedName}", "${item.name} (${item.subtreeArtefactCount(kind.countedTypes)})", item.groupName, true, item)
        }

    companion object {
        /** The id of the node of [archetype], in any tree. */
        fun archetypeId(archetype: ArchLibArchetype): String = "archetype:${archetype.qualifiedName}"
    }
}

/**
 * The icons of the archetype workbench (redrawn after those of the ADL Workbench): of the nodes of the trees of
 * libraries, by kind and, for archetypes, compile state; and the sources of the icons of the RM
 * classes (see [RmIcons]).
 */
object AwbIcons {

    /** The icon of [item] in the tree of a library. */
    @Composable
    fun painter(item: ArchLibItem): Painter? =
        when (item) {
            is ArchLibArchetype -> icon(archetypeIcons, archetypeIconName(item))
            is ArchLibClass -> icon(archetypeIcons, "model")
            is ArchLibPackage, is ArchLibDomain -> icon(archetypeIcons, "model_group")
            is ArchLibFilesysItem -> icon(archetypeIcons, "file_folder")
            is ArchLibArtefactTypeItem -> icon(archetypeIcons, "archetype_category")
            else -> null
        }

    /** The source of the icons of the RM [model], from the BMM repository that has it; null if none has it. */
    fun rmIconSource(model: BmmModel): RmIconSource? =
        synchronized(modelSources) {
            modelSources.getOrPut(model) {
                BmmEnv.bmmRepositories.values.firstOrNull { it -> it.bmmModels.values.any { m -> m === model } }?.let { it -> iconSource(it) }
            }
        }

    /** The source of the icons of the RM that has [bmmClass], from the BMM repository that has it; null if none has it. */
    fun rmIconSource(bmmClass: BmmClass): RmIconSource? =
        synchronized(classSources) {
            classSources.getOrPut(bmmClass) {
                BmmEnv.bmmRepositories.values.firstOrNull { repository ->
                    repository.bmmModels.values.any { it -> it.hasClassDefinition(bmmClass.name) && it.classDefinition(bmmClass.name) === bmmClass }
                }?.let { it -> iconSource(it) }
            }
        }

    private fun iconSource(repository: BmmRepository): RmIconSource =
        RmIconSource(repository.key, File(repository.absSrcRepoDir, RmIcons.PUBLISHED_ICONS_PATH))

    private val modelSources: MutableMap<BmmModel, RmIconSource?> = IdentityHashMap()

    private val classSources: MutableMap<BmmClass, RmIconSource?> = IdentityHashMap()

    /** The icon [name] of the tools. */
    @Composable
    fun tool(name: String): Painter? = icon(archetypeIcons, name)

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

    @Composable
    private fun icon(icons: SvgIcons, name: String): Painter? = icons.painter(name)

    /** The icons of archetypes and of the nodes of the trees of libraries (see `iconsrc/make_archetype_icons.py`). */
    private val archetypeIcons: SvgIcons = SvgIcons("icons/archetype")
}

/**
 * The icon of the node [item] of a tree of a library: of an RM class, that published with its RM
 * (see [RmIcons]) if any, else that of BMM classes (e.g. abstract or not); of a package of an RM
 * (e.g. EHR), that of packages; of a domain (the top of the tree of RM classes), that of a model.
 */
@Composable
fun libraryTreeIcon(item: TreeItem): Painter? =
    when (val payload = item.payload) {
        is ArchLibClass -> AwbIcons.rmIconSource(payload.classDefinition)?.let { it -> RmIcons.painter(it, payload.classDefinition) }
            ?: BmmIcons.painter(payload.classDefinition)
            ?: AwbIcons.painter(payload)
        is ArchLibPackage -> libraryIcons.painter(PACKAGE_ICON) ?: AwbIcons.painter(payload)
        is ArchLibDomain -> libraryIcons.painter(MODEL_ICON) ?: AwbIcons.painter(payload)
        is ArchLibItem -> AwbIcons.painter(payload)
        else -> null
    }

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

/** The generic SVG icons of the trees of libraries. */
private val libraryIcons: SvgIcons = SvgIcons("icons/library")

private const val MODEL_ICON: String = "model"
private const val PACKAGE_ICON: String = "package"
