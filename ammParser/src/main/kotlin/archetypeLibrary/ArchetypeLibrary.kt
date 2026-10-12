package org.splashform.archetypeLibrary

import java.time.Instant

/**
 * Archetype library — a catalogue of archetypes found via one [ArchetypeLibraryInterface].
 * Converted from the Eiffel `ARCHETYPE_LIBRARY`, trimmed substantially.
 *
 * The Eiffel original also builds a SECOND tree (`item_tree`/`initialise_item_tree`), parallel
 * to the physical-directory tree already in `libraryAccess.source.itemTree`: a logical directory
 * grouped by reference-model class, with each archetype attached under its RM class node (for
 * non-specialised archetypes) or its specialisation parent (for specialised ones), built via
 * `AOM_PROFILE`/`archetype_parent_item`. That whole mechanism — `item_tree`, `initialiseItemTree`,
 * `archetypeParentItem`/`hasParentItem`/`validCandidate`, and the orphan-removal step that goes
 * with it in `populateItemIndex` — is not converted: it needs the BMM-class-tree classes
 * (`ArchLibModel`/`ArchLibPackage`/`ArchLibClass`) and `AOM_PROFILE`, neither converted yet.
 * [populateItemIndex] here just indexes every archetype flatly, without attaching any of them
 * anywhere (so [itemIndex] only ever holds archetypes, never class nodes).
 *
 * Also not converted:
 *  - the editing-workflow commands (`addNewNonSpecialisedArchetype`/`addNewSpecialisedArchetype`/
 *    `addNewTemplate`/`putNewArchetype`/`renameArchetype`/`moveArchetype`/`removeArchetype`/
 *    `addAdhocArchetype`) — this is a read-only catalogue (Task03), not an editing session.
 *  - `subsumptionSet`/`matchingArchetypes`/`matchingIds`/`classForDefinition` (need the
 *    BMM-class tree) and `slotFillers` (needs the EL/Assertion model, deferred per standing
 *    instruction to integrate EL separately).
 *  - the "Basic Metrics"/"Statistical Report" feature clauses — reporting, not cataloguing.
 *  - `errors: ERROR_ACCUMULATOR` — not converted; see [ArchetypeMiniParser]'s class doc.
 */
class ArchetypeLibrary(val libraryAccess: ArchetypeLibraryInterface) {

    private val itemIndex: MutableMap<String, ArchLibArchetype> = mutableMapOf()
    private val archetypeRefIndex: MutableMap<String, ArchLibArchetype> = mutableMapOf()
    private val archetypeOpenRefIndex: MutableMap<String, ArchLibArchetype> = mutableMapOf()

    var archetypeCount: Int = 0
        private set

    var templateCount: Int = 0
        private set

    var lastPopulateTimestamp: Instant = Instant.EPOCH
        private set

    fun archetypeWithId(archetypeId: String): ArchLibArchetype {
        require(hasArchetypeWithId(archetypeId))
        return itemIndex.getValue(archetypeId.lowercase())
    }

    fun hasArchetypeWithId(archetypeId: String): Boolean = itemIndex.containsKey(archetypeId.lowercase())

    /** True if [id], which may be for an archetype or other tree artefact, exists in the semantic index. */
    fun hasItemWithId(id: String): Boolean = itemIndex.containsKey(id.lowercase())

    /** Archetype whose id matches [archetypeRef] (full, major-version-reference, or open-reference form). */
    fun archetypeMatchingRef(archetypeRef: String): ArchLibArchetype? {
        val keyLc = archetypeRef.lowercase()
        archetypeRefIndex[keyLc]?.let { return it }
        archetypeOpenRefIndex[keyLc]?.let { return it }
        itemIndex[keyLc]?.let { return it }
        return itemIndex.entries.firstOrNull { (key, _) -> key.startsWith(keyLc) }?.value
    }

    fun hasArchetypeMatchingRef(archetypeRef: String): Boolean = archetypeMatchingRef(archetypeRef) != null

    /** Reduce to initial (empty) state. */
    fun clear() {
        itemIndex.clear()
        archetypeRefIndex.clear()
        archetypeOpenRefIndex.clear()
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

    private fun populateItemIndex() {
        itemIndex.clear()
        archetypeRefIndex.clear()
        archetypeOpenRefIndex.clear()
        archetypeCount = 0
        templateCount = 0
        for (ala in libraryAccess.source) {
            itemIndexPut(ala)
        }
        lastPopulateTimestamp = Instant.now()
    }

    // -------- Traversal --------

    /** On all nodes in the physical-directory tree, run [enterAction], recurse, then [exitAction]. */
    fun doAllSource(enterAction: (ArchLibItem) -> Unit, exitAction: ((ArchLibItem) -> Unit)? = null) {
        doSubtree(libraryAccess.source.itemTree, enterAction, exitAction)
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
}
