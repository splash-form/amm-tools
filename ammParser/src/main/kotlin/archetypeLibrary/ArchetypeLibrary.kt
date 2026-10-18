package org.splashform.archetypeLibrary

import org.splashform.aom2.model.archetype.AmmDefinitions
import org.splashform.bmmModel.metaModel.metaClass.BmmClass
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.bmmModel.modelAccess.BmmModelAccess
import org.splashform.grammarUtils.Logger
import java.time.Instant

/**
 * Archetype library — a catalogue of archetypes found via one [ArchetypeLibraryInterface].
 * Converted from the Eiffel `ARCHETYPE_LIBRARY`, trimmed substantially.
 *
 * Also not converted:
 *  - the editing-workflow commands (`addNewNonSpecialisedArchetype`/`addNewSpecialisedArchetype`/
 *    `addNewTemplate`/`putNewArchetype`/`renameArchetype`/`moveArchetype`/`removeArchetype`/
 *    `addAdhocArchetype`) — this is a read-only catalogue (Task03), not an editing session.
 *  - `subsumptionSet`/`matchingArchetypes`/`matchingIds`/`classForDefinition` and `slotFillers`
 *    (needs the EL/Assertion model, deferred per standing instruction to integrate EL separately).
 *  - the "Basic Metrics"/"Statistical Report" feature clauses — reporting, not cataloguing.
 *  - `errors: ERROR_ACCUMULATOR` — not converted; see [ArchetypeMiniParser]'s class doc. An
 *    orphan archetype (no viable semantic parent) is logged via [Logger] and dropped from the
 *    index instead of being recorded as a validation error.
 */
class ArchetypeLibrary(val libraryAccess: ArchetypeLibraryInterface) {

    /**
     * Index of archetype & class nodes, keyed by lower-case [ArchLibItem.qualifiedKey]. For
     * class nodes this is the bare RM class name; for archetypes, the physical archetype id.
     */
    private val itemIndex: MutableMap<String, ArchLibItem> = mutableMapOf()
    private val archetypeRefIndex: MutableMap<String, ArchLibArchetype> = mutableMapOf()
    private val archetypeOpenRefIndex: MutableMap<String, ArchLibArchetype> = mutableMapOf()

    var archetypeCount: Int = 0
        private set

    var templateCount: Int = 0
        private set

    var lastPopulateTimestamp: Instant = Instant.EPOCH
        private set

    /**
     * The logical directory of archetypes, derived from the reference model(s): one
     * [ArchLibPackage] node per distinct rm_publisher/rm_package found among this library's
     * archetypes (e.g. "openEHR-EHR", "openEHR-DEMOGRAPHIC" — kept as separate hierarchies even
     * though they commonly share root RM classes, so e.g. an EHR-composition `CLUSTER` archetype
     * and a DEMOGRAPHIC-record `CLUSTER` archetype don't end up mixed into one tree), each
     * containing a tree of RM class nodes ([ArchLibClass]) with archetypes attached under their
     * root RM class (for non-specialised archetypes) or specialisation parent (for specialised
     * ones). Converted from the Eiffel `ARCHETYPE_LIBRARY.item_tree`, rebuilt by
     * [initialiseItemTree] — see [ArchLibPackage]/[ArchLibClass]'s class docs for how their
     * keying differs from the Eiffel original, which derives this nesting from a `BMM_MODEL`
     * (one per rm_package in the old BMM format) rather than from the archetypes' own ids.
     *
     * The RM class graph itself ([BmmClass.immediateDescendants], found by walking from whichever
     * loaded model defines each distinct `archetypeParentClass` named by a [BmmModel.ammProfile],
     * defaulting to `Any`) is shared/global across every component model — it crosses component
     * boundaries freely (there is exactly one `Any` class, in `representation`, that the rest of
     * the universe descends from) — so the same walk is simply repeated once per [ArchLibPackage].
     *
     * Since [ArchLibClass.qualifiedName] is just the bare class name (not package-qualified —
     * see its class doc), [itemIndex] can't be built generically from every node's own
     * [ArchLibItem.qualifiedKey] the way the Eiffel original does: the same class gets one node
     * per package, and bare names would collide. [initialiseItemTree] indexes each class node
     * explicitly under its *owning package's* qualified key instead, matching
     * [ArchLibArchetype.semanticParentKey].
     */
    var semanticTree: ArchLibArtefactTypeItem = ArchLibArtefactTypeItem(SEMANTIC_CATEGORY)
        private set

    fun archetypeWithId(archetypeId: String): ArchLibArchetype {
        require(hasArchetypeWithId(archetypeId))
        return itemIndex.getValue(archetypeId.lowercase()) as ArchLibArchetype
    }

    fun hasArchetypeWithId(archetypeId: String): Boolean = itemIndex[archetypeId.lowercase()] is ArchLibArchetype

    /** True if [id], which may be for a class, archetype or other tree artefact, exists in the semantic index. */
    fun hasItemWithId(id: String): Boolean = itemIndex.containsKey(id.lowercase())

    /** Archetype whose id matches [archetypeRef] (full, major-version-reference, or open-reference form). */
    fun archetypeMatchingRef(archetypeRef: String): ArchLibArchetype? {
        val keyLc = archetypeRef.lowercase()
        archetypeRefIndex[keyLc]?.let { return it }
        archetypeOpenRefIndex[keyLc]?.let { return it }
        (itemIndex[keyLc] as? ArchLibArchetype)?.let { return it }
        return itemIndex.entries
            .firstOrNull { (key, value) -> value is ArchLibArchetype && key.startsWith(keyLc) }
            ?.value as? ArchLibArchetype
    }

    fun hasArchetypeMatchingRef(archetypeRef: String): Boolean = archetypeMatchingRef(archetypeRef) != null

    /** Node under which [ala] should be attached: its root RM class node, or its specialisation parent. */
    fun archetypeParentItem(ala: ArchLibArchetype): ArchLibItem? =
        if (!ala.isSpecialised)
            itemIndex[ala.semanticParentKey.lowercase()]
        else
            archetypeMatchingRef(ala.semanticParentKey)

    /** Reduce to initial (empty) state. */
    fun clear() {
        itemIndex.clear()
        archetypeRefIndex.clear()
        archetypeOpenRefIndex.clear()
        semanticTree = ArchLibArtefactTypeItem(SEMANTIC_CATEGORY)

        archetypeCount = 0
        templateCount = 0

        lastPopulateTimestamp = Instant.EPOCH
    }

    /** Populate all indexes from the library source. */
    fun populate() {
        libraryAccess.source.populate()
        populateItemIndex()
    }

    private fun itemIndexPut(ala: ArchLibArchetype) {
        itemIndex[ala.qualifiedKey] = ala
        archetypeRefIndex[ala.id.semanticId.lowercase()] = ala
        archetypeOpenRefIndex[ala.id.hridRoot.lowercase()] = ala
        archetypeCount++
    }

    private fun itemIndexRemove(ala: ArchLibArchetype) {
        itemIndex.remove(ala.qualifiedKey)
        archetypeRefIndex.remove(ala.id.semanticId.lowercase())
        archetypeOpenRefIndex.remove(ala.id.hridRoot.lowercase())
        archetypeCount--
    }

    private fun populateItemIndex() {
        initialiseItemTree()

        archetypeRefIndex.clear()
        archetypeOpenRefIndex.clear()
        archetypeCount = 0
        templateCount = 0

        // first put every archetype from the file source flatly into the index — this builds
        // the ref/open-ref indexes, needed below to resolve a specialisation parent reference
        for (ala in libraryAccess.source) {
            itemIndexPut(ala)
        }

        // now try to attach each archetype under its parent class or specialisation parent
        val orphans = mutableListOf<ArchLibArchetype>()
        for (ala in libraryAccess.source) {
            val parentItem = archetypeParentItem(ala)
            if (parentItem != null)
                parentItem.putChild(ala)
            else {
                Logger.warn {
                    "no semantic parent '${ala.semanticParentKey}' found for archetype " +
                        "'${ala.id.physicalId}' in ${ala.fileMgr.sourceFilePath}; removing from index"
                }
                orphans.add(ala)
            }
        }
        orphans.forEach { itemIndexRemove(it) }

        lastPopulateTimestamp = Instant.now()
    }

    /** Rebuild [semanticTree] from the reference model(s) currently loaded in [BmmModelAccess]. */
    private fun initialiseItemTree() {
        semanticTree = ArchLibArtefactTypeItem(SEMANTIC_CATEGORY)
        itemIndex.clear()

        val rootClassNames = archetypeParentClassNames()
        val packageKeys = libraryAccess.source.map { ala -> ala.id.rmPublisher to ala.id.rmPackage }.toSet()

        for ((rmPublisher, rmPackage) in packageKeys) {
            val packageNode = ArchLibPackage(rmPublisher, rmPackage)
            semanticTree.putChild(packageNode)

            for (rootClassName in rootClassNames) {
                val model = modelDefining(rootClassName) ?: continue
                val rootClassDef = model.classDefinition(rootClassName)
                putClassNode(rootClassDef, packageNode, rmPublisher, rmPackage)
            }
        }
    }

    /** Distinct `archetype_parent_class` names named by every currently loaded model's profile, defaulting to `Any`. */
    private fun archetypeParentClassNames(): Set<String> =
        BmmModelAccess.bmmModels.values
            .map { model -> model.ammProfile?.archetypeParentClass?.takeIf { it -> it.isNotEmpty() } ?: AmmDefinitions.ANY_TYPE_NAME }
            .toSet()

    /** The loaded model that actually defines [className], if any. */
    private fun modelDefining(className: String): BmmModel? =
        BmmModelAccess.bmmModels.values.firstOrNull { it -> it.hasClassDefinition(className) }

    /**
     * Create a node for [classDef] under [parentNode], index it under its package-qualified key
     * (`rmPublisher-rmPackage-className`, matching [ArchLibArchetype.semanticParentKey] — see
     * [ArchLibClass]'s class doc for why this key lives here rather than on the node itself),
     * then recurse into its descendants.
     */
    private fun putClassNode(classDef: BmmClass, parentNode: ArchLibModelItem, rmPublisher: String, rmPackage: String) {
        val classNode = ArchLibClass(classDef)
        parentNode.putChild(classNode)
        itemIndex["$rmPublisher$QUALIFIER_SEPARATOR$rmPackage$QUALIFIER_SEPARATOR${classDef.name}".lowercase()] = classNode
        classDef.immediateDescendants.forEach { desc -> putClassNode(desc, classNode, rmPublisher, rmPackage) }
    }

    // -------- Traversal --------

    /** On all nodes in the physical-directory tree, run [enterAction], recurse, then [exitAction]. */
    fun doAllSource(enterAction: (ArchLibItem) -> Unit, exitAction: ((ArchLibItem) -> Unit)? = null) {
        doSubtree(libraryAccess.source.itemTree, enterAction, exitAction)
    }

    /** On all nodes in [semanticTree], run [enterAction], recurse, then [exitAction]. */
    fun doAllSemantic(enterAction: (ArchLibItem) -> Unit, exitAction: ((ArchLibItem) -> Unit)? = null) {
        doSubtree(semanticTree, enterAction, exitAction)
    }

    /** Run [action] on every archetype found at or below [node]. */
    fun doArchetypes(node: ArchLibItem, action: (ArchLibArchetype) -> Unit) {
        doSubtree(node, { it -> if (it is ArchLibArchetype) action(it) }, null)
    }

    /** On all archetype nodes from the top of [aca]'s specialisation lineage down to [aca], run [action]. */
    fun doArchetypeLineage(aca: ArchLibArchetype, action: (ArchLibArchetype) -> Unit) {
        val lineage = mutableListOf<ArchLibArchetype>()
        var csr: ArchLibArchetype? = aca
        while (csr != null) {
            lineage.add(0, csr)
            csr = csr.specialisationParent
        }
        lineage.forEach { it -> action(it) }
    }

    private fun doSubtree(node: ArchLibItem, enterAction: (ArchLibItem) -> Unit, exitAction: ((ArchLibItem) -> Unit)?) {
        enterAction(node)
        if (node.hasChildren) {
            for (child in node) {
                doSubtree(child, enterAction, exitAction)
            }
        }
        exitAction?.invoke(node)
    }

    companion object {
        private const val SEMANTIC_CATEGORY: String = "archetypes"
        private const val QUALIFIER_SEPARATOR: String = "-"
    }
}
