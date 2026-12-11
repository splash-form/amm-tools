package org.splashform.archetypeGraph

import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchLibAuthoredArchetype
import org.splashform.archetypeLibrary.ArchLibTemplateOverlay
import org.splashform.archetypeReporting.TableReport
import org.splashform.bmmModel.definitions.BasicDefinitions
import org.splashform.bmmModel.metaModel.metaClass.BmmClass
import org.splashform.grammarUtils.Logger

/** A relation of a knowledge graph: `<source URI>, <relation>, <target URI>`. */
data class KgRelation(val source: String, val relation: String, val target: String)

/** Extractor of a kind of relation of a knowledge graph. */
interface KgRelationExtractor {

    /** Relations of [ala], whose form used is [archetyped]. */
    fun relations(ala: ArchLibAuthoredArchetype, archetyped: Archetyped, view: KgLibraryView): List<KgRelation>

    /** Relations generated once all the archetypes have been processed. */
    fun finalRelations(view: KgLibraryView): List<KgRelation> = emptyList()

    /** Clear any state of a previous run. */
    fun clear() {}
}

/**
 * Knowledge graph table of the relations found by [extractors] in the archetypes of [view], in
 * the order of the extractors, without duplicates.
 */
class KgRelationTable(view: KgLibraryView, extractors: List<KgRelationExtractor>) : TableReport() {

    private val view: KgLibraryView = view

    private val extractors: List<KgRelationExtractor> = extractors

    /** Relations found, by extractor, in order. */
    private val relations: List<MutableSet<KgRelation>> = extractors.map { _ -> linkedSetOf() }

    override val id: String = "relation"

    override val title: String = "Knowledge graph relations"

    override val columns: List<String> = listOf("source", "relation", "target")

    override fun processArchetype(ala: ArchLibArchetype) {
        if (ala is ArchLibAuthoredArchetype && view.isSelected(ala)) {
            val archetype = view.archetype(ala)
            extractors.forEachIndexed { i, extractor -> relations[i].addAll(extractor.relations(ala, archetype, view)) }
        }
    }

    override fun finalise() {
        extractors.forEachIndexed { i, extractor -> relations[i].addAll(extractor.finalRelations(view)) }
        val seen = mutableSetOf<KgRelation>()
        relations.forEach { it -> it.forEach { relation -> if (seen.add(relation)) addRow(relation.source, relation.relation, relation.target) } }
    }

    override fun clear() {
        super.clear()
        relations.forEach { it -> it.clear() }
        extractors.forEach { it -> it.clear() }
    }
}

// -------------------------------- Extractors --------------------------------

/** `<archetype> specialises <parent archetype>`. */
object SpecialisationRelations : KgRelationExtractor {

    const val RELATION: String = "specialises"

    override fun relations(ala: ArchLibAuthoredArchetype, archetyped: Archetyped, view: KgLibraryView): List<KgRelation> =
        listOfNotNull(ala.parentRef?.let { ref -> view.archetypeUri(ref) }?.let { it -> KgRelation(view.archetypeUri(ala), RELATION, it) })
}

/**
 * `<archetype> uses <archetype>`, for each archetype referenced in the archetype's form used:
 *  - by `use_archetype` (a [org.splashform.aom2.model.constraint.CArchetypeRoot]); a template
 *    overlay stands for the archetype it specialises;
 *  - by the includes of an `allow_archetype` slot, worked out from the regexes ([SlotArchetypeIds]),
 *    keeping, of all the slots of the archetype, only the most recent major version of each
 *    archetype named; regex alternatives that name no archetype (other than `.*`, an open slot)
 *    are logged (debug).
 *
 * The targets are assumed to be in the library of the source archetype.
 */
object UsesRelations : KgRelationExtractor {

    const val RELATION: String = "uses"

    private const val ANY_PATTERN: String = ".*"

    override fun relations(ala: ArchLibAuthoredArchetype, archetyped: Archetyped, view: KgLibraryView): List<KgRelation> {
        val source = view.archetypeUri(ala)
        val targetRefs = linkedSetOf<String>()
        archetyped.suppliersIndex.keys.forEach { ref ->
            val supplier = view.library.archetypeMatchingRef(ref)
            targetRefs.add(if (supplier is ArchLibTemplateOverlay) supplier.parentRef ?: ref else ref)
        }
        val slotTargetIds = linkedSetOf<String>()
        archetyped.slotIndex.forEach { slot ->
            val slotIds = SlotArchetypeIds(slot)
            slotTargetIds.addAll(slotIds.ids)
            slotIds.unresolved.filter { it -> it != ANY_PATTERN }.forEach { it ->
                Logger.debug { "knowledge graph: ${ala.id.physicalId}: slot ${slot.path} include '$it' names no archetype" }
            }
        }
        targetRefs.addAll(SlotArchetypeIds.latestVersions(slotTargetIds))
        return targetRefs.mapNotNull { it -> view.archetypeUri(it) }.filter { it -> it != source }.map { it -> KgRelation(source, RELATION, it) }
    }
}

/** `<archetype> has_rm_type <BMM class>`, for the RM class of the archetype's root node. */
object RmTypeRelations : KgRelationExtractor {

    const val RELATION: String = "has_rm_type"

    override fun relations(ala: ArchLibAuthoredArchetype, archetyped: Archetyped, view: KgLibraryView): List<KgRelation> =
        listOfNotNull(rootClass(ala, archetyped)?.let { it -> KgRelation(view.archetypeUri(ala), RELATION, view.uriScheme.bmmClassUri(it)) })

    /** The BMM class of the root node of [archetyped] (the base class, if generic), if the RM has it. */
    fun rootClass(ala: ArchLibAuthoredArchetype, archetyped: Archetyped): BmmClass? {
        val model = ala.refModel
        val rmTypeName = archetyped.definition.rmTypeName
        return if (model.hasClassDefinition(rmTypeName)) model.classDefinition(rmTypeName) else null
    }
}

/**
 * `<BMM class> is_a <BMM class>`, for each direct inheritance parent (the base class, if generic)
 * of each class reached by [RmTypeRelations], and of each of its ancestors; `Any` is not included.
 */
class BmmIsARelations : KgRelationExtractor {

    companion object {
        const val RELATION: String = "is_a"
    }

    /** Root classes of the archetypes, by URI. */
    private val rootClasses: MutableMap<String, BmmClass> = linkedMapOf()

    override fun relations(ala: ArchLibAuthoredArchetype, archetyped: Archetyped, view: KgLibraryView): List<KgRelation> {
        RmTypeRelations.rootClass(ala, archetyped)?.let { it -> rootClasses.putIfAbsent(view.uriScheme.bmmClassUri(it), it) }
        return emptyList()
    }

    override fun finalRelations(view: KgLibraryView): List<KgRelation> {
        val result = mutableListOf<KgRelation>()
        val done = mutableSetOf<String>()
        val toDo = ArrayDeque(rootClasses.values)
        while (toDo.isNotEmpty()) {
            val bmmClass = toDo.removeFirst()
            val uri = view.uriScheme.bmmClassUri(bmmClass)
            if (done.add(uri))
                bmmClass.inheritanceParents.values.map { it -> it.definingClass }.filter { it -> it.name != BasicDefinitions.ANY_TYPE_NAME }.forEach { parent ->
                    result.add(KgRelation(uri, RELATION, view.uriScheme.bmmClassUri(parent)))
                    toDo.addLast(parent)
                }
        }
        return result
    }

    override fun clear() {
        rootClasses.clear()
    }
}
