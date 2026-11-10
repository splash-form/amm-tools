package org.splashform.archetypeGraph

import org.splashform.adl14Coding.Adl14CodeRestorer
import org.splashform.aom2.model.archetype.Archetype
import org.splashform.archetypeLibrary.ArchLibAuthoredArchetype
import org.splashform.archetypeLibrary.ArchetypeLibrary
import org.splashform.archetypeLibrary.ArchetypeLibraryDefinition
import org.splashform.bmmModel.metaModel.metaClass.BmmClass
import org.splashform.bmmModel.definitions.BmmSyntaxDefinitions
import org.splashform.grammarUtils.Logger

/**
 * Form of each archetype a knowledge graph is generated from: differential or flat. OPTs are not
 * needed: the relations of a template to the archetypes it uses are what its OPT realises.
 */
enum class KgSourceForm {
    DIFFERENTIAL, FLAT
}

// -------------------------------- URIs --------------------------------

/** Scheme of the URIs of the entities of a knowledge graph. */
interface KgUriScheme {

    /** URI of the archetype with major version id [majorVersionId], e.g. `openEHR-EHR-CLUSTER.exam.v2`. */
    fun archetypeUri(majorVersionId: String): String

    /** URI of the node with [tag] in the archetype with URI [archetypeUri]. */
    fun nodeUri(archetypeUri: String, tag: String): String

    /** URI of the BMM class [bmmClass]. */
    fun bmmClassUri(bmmClass: BmmClass): String
}

/**
 * The default [KgUriScheme]:
 *  - archetype: `<publisher uri>/<library>/<major version id>`;
 *  - node: `<archetype uri>#<tag>`;
 *  - BMM class: `<publisher uri>/bmm/<class path>`, with '/' separating the packages.
 */
class PublisherKgUriScheme(publisherUri: String, libraryName: String) : KgUriScheme {

    companion object {
        const val NODE_SEPARATOR: Char = '#'
        const val BMM_SEGMENT: String = "bmm"

        /**
         * Scheme for the library with [definition]: the publisher URI is its `maintainer_uri`, or
         * if not set, its `maintainer`; the library name is its `shortName`.
         */
        fun forLibrary(definition: ArchetypeLibraryDefinition): PublisherKgUriScheme =
            PublisherKgUriScheme(definition.maintainerUri.ifEmpty { definition.maintainer }, definition.shortName)
    }

    val publisherUri: String = publisherUri.trimEnd('/')

    val libraryName: String = libraryName

    override fun archetypeUri(majorVersionId: String): String = "$publisherUri/$libraryName/$majorVersionId"

    override fun nodeUri(archetypeUri: String, tag: String): String = "$archetypeUri$NODE_SEPARATOR$tag"

    override fun bmmClassUri(bmmClass: BmmClass): String =
        "$publisherUri/$BMM_SEGMENT/" + bmmClass.classPath.replace(BmmSyntaxDefinitions.PACKAGE_NAME_DELIMITER, '/')
}

// -------------------------------- Library view --------------------------------

/**
 * The view of a compiled [library] that a knowledge graph is generated from: the [form] of each
 * archetype used, the [uriScheme], and the archetypes [selected] for the graph, i.e. the valid
 * archetypes and templates (not template overlays), only the most recent valid version of each
 * major version. Several versions with the same major version are reported as a clash, in
 * [versionClashes].
 *
 * If [restoreAdl14Codes] (an ADL 1.4-coded library), paths are given with the ADL 1.4 codes of
 * the archetypes ([nativePath]).
 */
class KgLibraryView(library: ArchetypeLibrary, form: KgSourceForm, uriScheme: KgUriScheme, restoreAdl14Codes: Boolean = false) {

    companion object {
        /** A major version id, optionally namespaced, at the start of an archetype id or reference. */
        private val MAJOR_VERSION_ID_REGEX: Regex =
            Regex("""^((?:[A-Za-z][\w.]*::)?[A-Za-z]\w*-[A-Za-z]\w*-[A-Za-z]\w*\.[A-Za-z][\w-]*\.v[0-9]+)(?:\..*)?$""")

        /** The major version id of the archetype id or reference [ref], e.g. `openEHR-EHR-CLUSTER.exam.v2`, or null if it has none. */
        fun majorVersionId(ref: String): String? = MAJOR_VERSION_ID_REGEX.matchEntire(ref)?.groupValues?.get(1)
    }

    val library: ArchetypeLibrary = library

    val form: KgSourceForm = form

    val uriScheme: KgUriScheme = uriScheme

    /** Restorer of the ADL 1.4 codes in paths, if the library is ADL 1.4-coded. */
    val codeRestorer: Adl14CodeRestorer? = if (restoreAdl14Codes) Adl14CodeRestorer(library) else null

    /** The archetypes and templates of the graph, by major version id. */
    val selected: Map<String, ArchLibAuthoredArchetype>

    /** Physical ids of all the valid versions of each major version id that has several, most recent first. */
    val versionClashes: Map<String, List<String>>

    init {
        val versions = linkedMapOf<String, MutableList<ArchLibAuthoredArchetype>>()
        library.doAllArchetypes { it ->
            if (it is ArchLibAuthoredArchetype && it.isValid)
                versions.getOrPut(it.id.semanticId) { mutableListOf() }.add(it)
        }
        versions.values.forEach { it -> it.sortWith { a, b -> b.id.compareVersionTo(a.id) } }
        selected = versions.mapValues { (_, alas) -> alas.first() }
        versionClashes = versions.filterValues { it -> it.size > 1 }.mapValues { (_, alas) -> alas.map { it -> it.id.physicalId } }
        versionClashes.forEach { (majorId, ids) ->
            Logger.warn { "knowledge graph: several versions of $majorId; using ${ids.first()}, ignoring ${ids.drop(1)}" }
        }
    }

    /** True if [ala] is in the graph. */
    fun isSelected(ala: ArchLibAuthoredArchetype): Boolean = selected[ala.id.semanticId] === ala

    /** URI of [ala]. */
    fun archetypeUri(ala: ArchLibAuthoredArchetype): String = uriScheme.archetypeUri(ala.id.semanticId)

    /** URI of the archetype with id or reference [ref], or null if it has no major version id. */
    fun archetypeUri(ref: String): String? = majorVersionId(ref)?.let { it -> uriScheme.archetypeUri(it) }

    /** [path], a path in [ala], with the library's native codes: ADL 1.4 codes if restored, else as is. */
    fun nativePath(ala: ArchLibAuthoredArchetype, path: String): String = codeRestorer?.restorePath(path, ala) ?: path

    /** The form of [ala] the graph is generated from. */
    fun archetype(ala: ArchLibAuthoredArchetype): Archetype =
        when (form) {
            KgSourceForm.DIFFERENTIAL -> ala.safeDifferentialArchetype
            KgSourceForm.FLAT -> ala.safeFlatArchetype
        }
}
