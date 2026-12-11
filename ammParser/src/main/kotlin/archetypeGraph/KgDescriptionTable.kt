package org.splashform.archetypeGraph

import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.model.archetype.InterfaceTags
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchLibAuthoredArchetype
import org.splashform.archetypeReporting.TableReport

/** Selector of the nodes of an archetype that are described in a knowledge graph. */
fun interface KgNodeSelector {

    /** The nodes of [archetyped] to describe, keyed by path. */
    fun nodes(archetyped: Archetyped): Map<String, CObject>
}

/**
 * The default [KgNodeSelector]: the terminal object nodes, i.e. the non-primitive object nodes
 * with no non-primitive object nodes below them (e.g. a `DV_QUANTITY` with only primitive
 * constraints, a slot, an `ELEMENT` with no value constraint), other than the root.
 */
object TerminalNodeSelector : KgNodeSelector {

    override fun nodes(archetyped: Archetyped): Map<String, CObject> {
        val result = linkedMapOf<String, CObject>()
        archetyped.pathMap.forEach { (path, node) ->
            if (node is CObject && node !is CPrimitiveObject && !node.isRoot && isTerminal(node))
                result[path] = node
        }
        return result
    }

    private fun isTerminal(node: CObject): Boolean =
        node !is CComplexObject || node.attributes.all { it -> it.children.all { child -> child is CPrimitiveObject } }
}

/**
 * Knowledge graph table describing the nodes chosen by [nodeSelector] of each archetype of
 * [view]: a row per node of `<node URI>, <path>, <RM type>, <description>`, where
 *  - the node URI is made from the archetype URI and the node's interface tag
 *    ([Archetype.interfaceTags], with segments separated by [TAG_DELIMITER]), made unique in
 *    the archetype (see [uniqueTags]);
 *  - the path is the node's path in the archetype, with the library's native codes, i.e. its
 *    ADL 1.4 codes in an ADL 1.4-coded library (see [KgLibraryView.nativePath]);
 *  - the description is that of the deepest identified node on the node's path that has a term
 *    definition, or if empty, its text (see [description]).
 */
class KgDescriptionTable(view: KgLibraryView, nodeSelector: KgNodeSelector = TerminalNodeSelector) : TableReport() {

    companion object {
        const val TAG_DELIMITER: String = "_"

        /** The delimiters of the generic parameters of an RM type name, e.g. `<`, `,`. */
        private val GENERIC_DELIMITERS_REGEX: Regex = Regex("[<>, ]+")
    }

    private val view: KgLibraryView = view

    private val nodeSelector: KgNodeSelector = nodeSelector

    override val id: String = "description"

    override val title: String = "Knowledge graph node descriptions"

    override val columns: List<String> = listOf("node_id", "path", "data_type", "description")

    override fun processArchetype(ala: ArchLibArchetype) {
        if (ala is ArchLibAuthoredArchetype && view.isSelected(ala)) {
            val archetype = view.archetype(ala)
            val language = reportLanguage(archetype.terminology)
            val nodes = nodeSelector.nodes(archetype)
            val tags = uniqueTags(archetype.interfaceTags(language, nodes.keys.toList(), TAG_DELIMITER), nodes)
            val archetypeUri = view.archetypeUri(ala)
            tags.forEach { (path, tag) ->
                val node = nodes.getValue(path)
                addRow(view.uriScheme.nodeUri(archetypeUri, tag), view.nativePath(ala, path), node.rmTypeName, description(archetype, node))
            }
        }
    }

    /**
     * [tags] of [nodes], keyed by path, made unique in the archetype: a tag shared by several
     * nodes has the node's RM type appended (e.g. `..._value_DV_CODED_TEXT`), and if that is
     * still shared, the node id instead (e.g. `..._value_id1076`).
     */
    private fun uniqueTags(tags: Map<String, String>, nodes: Map<String, CObject>): Map<String, String> {
        val tagCounts = tags.values.groupingBy { it -> it }.eachCount()
        val typedTags = tags.mapValues { (path, tag) -> tag + TAG_DELIMITER + rmTypeTag(nodes.getValue(path).rmTypeName) }
        val typedTagCounts = typedTags.filterKeys { it -> tagCounts.getValue(tags.getValue(it)) > 1 }.values.groupingBy { it -> it }.eachCount()
        return tags.mapValues { (path, tag) ->
            val typedTag = typedTags.getValue(path)
            when {
                tagCounts.getValue(tag) == 1 -> tag
                typedTagCounts.getValue(typedTag) == 1 -> typedTag
                else -> tag + TAG_DELIMITER + InterfaceTags.fromDescription(nodes.getValue(path).nodeId, TAG_DELIMITER)
            }
        }
    }

    /** [rmTypeName] as a tag, e.g. `DV_INTERVAL_DV_QUANTITY` for `DV_INTERVAL<DV_QUANTITY>`. */
    private fun rmTypeTag(rmTypeName: String): String = rmTypeName.replace(GENERIC_DELIMITERS_REGEX, TAG_DELIMITER).trim(TAG_DELIMITER.single())

    /**
     * Description of [node] in [archetyped]: the description of the term of the nearest identified
     * node at or above [node] that has a term definition, or if empty, the text of the term; empty
     * if there is no such node.
     */
    private fun description(archetyped: Archetyped, node: CObject): String {
        var csr: CObject? = node
        while (csr != null) {
            val terminology = archetyped.terminology
            if (terminology.hasIdCode(csr.nodeId))
                return termDescription(terminology, csr.nodeId).ifEmpty { termText(terminology, csr.nodeId) }
            csr = csr.parent?.parent
        }
        return ""
    }
}
