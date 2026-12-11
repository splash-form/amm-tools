package org.splashform.archetypeLibrary

import org.splashform.aom2.model.archetype.OptFilter
import org.splashform.grammarUtils.LogLevel
import org.splashform.aom2.common.AdlMessages
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeStatistics.ArchetypeStatisticalDefinitions
import org.splashform.archetypeStatistics.ArchetypeStatisticalReport
import org.splashform.bmmModel.definitions.BasicDefinitions
import org.splashform.bmmModel.definitions.BmmSyntaxDefinitions
import org.splashform.bmmModel.metaModel.metaClass.BmmClass
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.bmmCompiler.BmmEnv
import org.splashform.grammarUtils.Logger
import java.time.Instant
import kotlin.String

/**
 * Archetype library — a catalogue of archetypes found via one [ArchetypeLibraryInterface].
 * Converted from the Eiffel `ARCHETYPE_LIBRARY`, trimmed substantially.
 *
 * Also not converted:
 *  - the editing-workflow commands (`addNewNonSpecialisedArchetype`/`addNewSpecialisedArchetype`/
 *    `addNewTemplate`/`putNewArchetype`/`renameArchetype`/`moveArchetype`/`removeArchetype`/
 *    `addAdhocArchetype`) — this is a read-only catalogue (Task03), not an editing session.
 *  - `subsumptionSet`/`classForDefinition` — not used by compilation. ([slotFillers] uses the
 *    slot assertions' raw regex text via [org.splashform.aom2.model.archetype.Assertion.regexConstraint],
 *    pending the EL/Assertion model.)
 *  - the "Basic Metrics"/"Statistical Report" feature clauses — reporting, not cataloguing.
 *  - `errors: ERROR_ACCUMULATOR` — not converted; see [obsolete.ArchetypeMiniParser]'s class doc. An
 *    orphan archetype (no viable semantic parent) is logged via [Logger] and dropped from the
 *    index instead of being recorded as a validation error.
 */
class ArchetypeLibrary(libraryAccess: ArchetypeLibraryInterface) {

    val libraryAccess: ArchetypeLibraryInterface = libraryAccess

    /** Where the messages of this library go (see [ArchetypeLibraryInterface.logger]). */
    val logger: Logger
        get() = libraryAccess.logger

    /** The level of the errors and warnings of the archetypes reported to the [logger]. */
    val reportingLevel: LogLevel
        get() = libraryAccess.reportingLevel

    /**
     * Index of archetype & class nodes, keyed by lower-case [ArchLibItem.qualifiedKey]. For
     * class nodes this is the bare RM class name; for archetypes, the physical archetype id.
     */
    private val itemIndex: MutableMap<String, ArchLibItem> = mutableMapOf()

    /**
     * Index of latest archetypes that match 'Archetype refs' which are ids will partial version info.
     * This is used to find latest arechetype that matches a ref in e.g. specialises or use_archetype
     * statement.
     */
    private val archetypeRefIndex: MutableMap<String, ArchLibArchetype> = mutableMapOf()

    /**
     * Index of latest archetypes that match 'open Archetype refs' which are ids will NO version info.
     * This is used to find latest archetype that matches an open ref in e.g. specialises or use_archetype
     * statement. Typically used for cross domain referencing, e.g. clinical data to device.
     */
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
    var semanticTree: ArchLibArtefactTypeItem = ArchLibArtefactTypeItem(this, SEMANTIC_CATEGORY)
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

    /**
     * Ids of archetypes that could fill [slot], an archetype slot in the archetype [ownerId], by
     * this logic of include/exclude lists:
     *  - IF includes not empty and /= 'any' THEN
     *      - IF excludes not empty THEN (excludes must = any; means not a recommendation) match list = includes constraint
     *      - ELSE (it is just a recommendation; formally it means match all) match list = all archetypes of compatible RM type
     *  - ELSEIF excludes not empty and /= 'any' THEN
     *      - match list = all archetypes of compatible RM type, minus excludes matches if includes not empty
     *        (includes must = any; means not a recommendation)
     *  - ELSE match list = all archetypes of compatible RM type
     */
    fun slotFillers(slot: ArchetypeSlot, ownerId: ArchetypeHrid): Set<String> {
        val result = linkedSetOf<String>()
        val includes = slot.includes
        val excludes = slot.excludes
        if (includes.isNotEmpty() && !includes.first().matchesAny) {
            if (excludes.isNotEmpty())
                // create specific match list from includes constraint
                includes.forEach { inc -> inc.regexConstraint?.let { regex -> result.addAll(matchingIds(regex, slot.rmTypeName, null)) } }
            else
                // excludes = empty ==> includes is just a recommendation => match all archetype ids of RM type
                result.addAll(matchingIds(REGEX_ANY_PATTERN, slot.rmTypeName, ownerId.rmPackage))
        } else if (excludes.isNotEmpty() && !excludes.first().matchesAny) {
            result.addAll(matchingIds(REGEX_ANY_PATTERN, slot.rmTypeName, null))
            // means excludes is not a recommendation; need to actually process it
            if (includes.isNotEmpty())
                excludes.forEach { exc ->
                    exc.regexConstraint?.let { regex -> result.removeAll(matchingIds(regex, slot.rmTypeName, ownerId.rmPackage)) }
                }
        } else
            // everything matches, of the right RM type
            result.addAll(matchingIds(REGEX_ANY_PATTERN, slot.rmTypeName, ownerId.rmPackage))
        return result
    }

    /**
     * Ids of archetypes that lexically match [regex], and optionally [rmType] and [rmPackage].
     * If [rmType] is supplied, the regex itself is assumed not to contain an RM type. Matching
     * is case-insensitive. An invalid [regex] matches nothing.
     */
    fun matchingIds(regex: String, rmType: String?, rmPackage: String?): Set<String> =
        matchingArchetypes(regex, rmType, rmPackage).keys

    /** As [matchingIds], but returning the archetype descriptors, keyed by physical id. */
    fun matchingArchetypes(regex: String, rmType: String?, rmPackage: String?): Map<String, ArchLibArchetype> {
        require(regex.isNotEmpty()) { "Regex_valid" }
        val matcher = runCatching { Regex(regex, RegexOption.IGNORE_CASE) }.getOrNull() ?: return emptyMap()
        val result = linkedMapOf<String, ArchLibArchetype>()
        itemIndex.forEach { (key, item) ->
            if (item is ArchLibArchetype && matcher.containsMatchIn(key)) {
                val archId = item.id
                val isCandidate = rmType == null ||
                    rmType.equals(archId.rmClass, ignoreCase = true) && (rmPackage == null || rmPackage.equals(archId.rmPackage, ignoreCase = true))
                if (isCandidate)
                    result[archId.physicalId] = item
            }
        }
        return result
    }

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
        semanticTree = ArchLibArtefactTypeItem(this, SEMANTIC_CATEGORY)

        archetypeCount = 0
        templateCount = 0

        lastPopulateTimestamp = Instant.EPOCH
    }

    /** Populate all indexes from the shredded file area. */
    fun populate() {
        libraryAccess.source.populate(this)
        populateItemIndex()
    }

    private fun itemIndexPut(ala: ArchLibArchetype) {
        itemIndex[ala.qualifiedKey] = ala
        archetypeRefIndex[ala.id.semanticId.lowercase()] = ala
        archetypeOpenRefIndex[ala.id.hridRoot.lowercase()] = ala
        archetypeCount++
        if (ala is ArchLibTemplate)
            templateCount++
    }

    private fun itemIndexRemove(ala: ArchLibArchetype) {
        if (ala is ArchLibTemplate)
            templateCount--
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
        libraryAccess.source.forEach { ala ->
            itemIndexPut(ala)
        }

        // now try to attach each archetype under its parent class or specialisation parent
        val orphans = mutableListOf<ArchLibArchetype>()
        libraryAccess.source.forEach { ala ->
            val parentItem = archetypeParentItem(ala)
            if (parentItem != null)
                parentItem.putChild(ala)
            else {
                if (ala is ArchLibTemplateOverlay)
                    logger.error { AdlMessages.message("VTPIOV", ala.template.id.physicalId, ala.id.physicalId) }
                else
                    logger.warn {
                        "no semantic parent '${ala.semanticParentKey}' found for archetype " +
                            "'${ala.id.physicalId}'; removing from index"
                    }
                orphans.add(ala)
            }
        }
        orphans.forEach { it -> itemIndexRemove(it) }
        // also out of the tree of folders
        if (orphans.isNotEmpty()) removeFromFolders(libraryAccess.source.itemTree, orphans.toSet())

        lastPopulateTimestamp = Instant.now()
    }

    /** Remove [archetypes] from the folders of the tree of folders under [folder]. */
    private fun removeFromFolders(folder: ArchLibItem, archetypes: Set<ArchLibArchetype>) {
        folder.children.toList().forEach { child ->
            when (child) {
                is ArchLibArchetype -> if (child in archetypes) folder.removeChild(child)
                else -> removeFromFolders(child, archetypes)
            }
        }
    }

    /** Rebuild [semanticTree] from the reference model(s) compiled in the [BmmEnv]. */
    private fun initialiseItemTree() {
        semanticTree = ArchLibArtefactTypeItem(this, SEMANTIC_CATEGORY)
        itemIndex.clear()

        //
        // Iterate through the map of archetypes indexed by physical Id, and generate a map
        // of {publisher, package}, typical entry: {"openEHR", "EHR"}
        // val topPackageKeys = libraryAccess.source.map { ala -> ala.id.rmPublisher to ala.id.rmPackage }.toSet()

        // Iterate through the models (domain-xxx), and generate a top level of hierarchy built of model / topPackage,
        // where topPackage is the packages found directly under the model level. Typical result:
        //      healthcare
        //          +--- org.openEHR
        //          +--- org.xyz
        //      crm
        //          +--- uk.gov
        //
        BmmEnv.bmmModels.forEach { model ->
            var domainNode = ArchLibDomain(this, "")
            val domain = model.modelName
            if (!semanticTree.hasChildWithName(domain)) {
                domainNode = ArchLibDomain(this, domain)
                semanticTree.putChild(domainNode)
            } else
                domainNode = semanticTree.childWithName(domain) as ArchLibDomain

            // ancClass will be something like LOCATABLE, or even just ANY, depending on the model
            val ancClassName = model.ammProfile?.archetypeParentClass?.takeIf { it -> it.isNotEmpty() } ?: BasicDefinitions.ANY_TYPE_NAME
            val ancClassDef = model.classDefinition(ancClassName)

            // we bypass the top package because it's the same as the model id, i.e. publisher:domain, and we
            // get the packages under that, which will be things like ehr, ehr_extract, and so on. Each of these
            // will function as the model space for some collection of archetypes, i.e. it is the package name
            // "ehr" that the "EHR" in "openEHR-EHR-CLUSTER" is matched to.
            //
            // Here what we are doing is generating the whole inheritance hierarchy of ancClassName (Locatable, for
            // example); we only take descendants that are also in the merged suppliers list of the classes in
            // each top package
            model.packages.values.first().packages.forEach { (key, pkg) ->
                // Inspect the classes in this package; generate the total supplier closure, plus the origin classes
                val compClosure: MutableSet<String> = mutableSetOf()
                pkg.doAllClasses { cl ->
                    compClosure.addAll(model.supplierClosure(cl.name, true, ancClassName))
                    compClosure.add(cl.name)
                }

                val topPkgNode = ArchLibPackage(this, model.issuer, key.uppercase())
                domainNode.putChild(topPkgNode)
                putClassNode(ancClassDef, topPkgNode, model.issuer, topPkgNode.name, compClosure)
            }
        }
    }

    /**
     * Create a node for [classDef] under [parentNode], index it under its package-qualified key
     * (`rmPublisher-rmPackage-className`, matching [ArchLibArchetype.semanticParentKey] — see
     * [ArchLibClass]'s class doc for why this key lives here rather than on the node itself),
     * then recurse into its descendants.
     */
    private fun putClassNode(classDef: BmmClass, parentNode: ArchLibModelItem, rmPublisher: String, rmPackage: String, compClosure: Set<String>) {
        val classNode = ArchLibClass(this, classDef)
        parentNode.putChild(classNode)
        val publisherShortId = rmPublisher.split(BmmSyntaxDefinitions.PACKAGE_NAME_DELIMITER).last()
        val classNodeKey: String = ArchetypeHrid.makeQualifiedRmClassName(publisherShortId, rmPackage, classDef.name)
        itemIndex[classNodeKey.lowercase()] = classNode

        classDef.immediateDescendants.forEach { desc ->
            if (desc.name in compClosure)
                putClassNode(desc, classNode, rmPublisher, rmPackage, compClosure)
        }
    }

    // -------- Statistical Report --------

    /** True if a compile has been attempted on all archetypes, so that statistics can be built. */
    val canBuildStatistics: Boolean
        get() {
            var result = true
            doAllArchetypes { ala -> result = result && ala.compileAttempted }
            return result
        }

    /**
     * Aggregated statistics of the valid archetypes, keyed by the id of the RM schema they are
     * based on (a single library can contain archetypes of multiple RMs); set by [buildStatistics].
     */
    val archetypeStatistics: MutableMap<String, ArchetypeStatisticalReport> = linkedMapOf()

    /**
     * Library metrics, keyed by the names in [ArchetypeStatisticalDefinitions.LIBRARY_METRIC_NAMES],
     * plus [ArchetypeStatisticalDefinitions.TOTAL_ARCHETYPE_COUNT]; set by [buildStatistics].
     */
    val compilationStatistics: MutableMap<String, Int> = linkedMapOf()

    /**
     * Qualified names of the valid archetypes containing terminology bindings, keyed by
     * terminology id; an archetype with bindings to more than one terminology appears in more
     * than one list. Set by [buildStatistics].
     */
    val terminologyBindingsStatistics: MutableMap<String, MutableList<String>> = linkedMapOf()

    /**
     * Build [archetypeStatistics], [compilationStatistics] and [terminologyBindingsStatistics].
     * Unlike the Eiffel original, these are not rebuilt on access after further compile activity.
     */
    fun buildStatistics() {
        require(canBuildStatistics) { "can_build_statistics" }
        resetStatistics()

        // the slot owners of each archetype (see ArchLibArchetype.isSupplier) are only posted
        // when the slot fillers of the slot owner are computed, which is otherwise done on demand
        doAllArchetypes { ala ->
            if (ala.compilationState.atLeast(CompilationState.VALIDATED_PHASE_1))
                ala.slotFillersIndex
        }
        doAllArchetypes { ala -> gatherStatistics(ala) }
        compilationStatistics[ArchetypeStatisticalDefinitions.TOTAL_ARCHETYPE_COUNT] = archetypeCount
    }

    private fun resetStatistics() {
        terminologyBindingsStatistics.clear()
        archetypeStatistics.clear()
        compilationStatistics.clear()
        ArchetypeStatisticalDefinitions.LIBRARY_METRIC_NAMES.forEach { it -> compilationStatistics[it] = 0 }
    }

    /** Update the statistics from [ala]. */
    private fun gatherStatistics(ala: ArchLibArchetype) {
        if (ala.isSpecialised)
            incrementCompilationStatistic(ArchetypeStatisticalDefinitions.SPECIALISED_ARCHETYPE_COUNT)
        if (ala.differentialHasSlots)
            incrementCompilationStatistic(ArchetypeStatisticalDefinitions.CLIENT_ARCHETYPE_COUNT)
        if (ala.isSupplier)
            incrementCompilationStatistic(ArchetypeStatisticalDefinitions.SUPPLIER_ARCHETYPE_COUNT)

        // RM stats
        if (ala.isValid) {
            incrementCompilationStatistic(ArchetypeStatisticalDefinitions.VALID_ARCHETYPE_COUNT)
            ala.safeDifferentialArchetyped.terminology.termBindings.keys.forEach { terminologyId ->
                terminologyBindingsStatistics.getOrPut(terminologyId) { mutableListOf() }.add(ala.qualifiedName)
            }

            ala.generateStatistics(true)
            ala.statisticalAnalyser?.let { sa ->
                val modelId = ala.refModel.modelId
                val existing = archetypeStatistics[modelId]
                if (existing != null)
                    existing.merge(sa.stats)
                else
                    archetypeStatistics[modelId] = sa.stats.duplicate()
            }
        }
    }

    private fun incrementCompilationStatistic(metricName: String) {
        compilationStatistics[metricName] = (compilationStatistics[metricName] ?: 0) + 1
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

    /**
     * Run [action] on every archetype in [semanticTree], parents before their specialised
     * children. (The physical-directory tree isn't suitable for this: it doesn't contain
     * specialised archetypes, which are only attached under their parents in [semanticTree].)
     */
    fun doAllArchetypes(action: (ArchLibArchetype) -> Unit) {
        doArchetypes(semanticTree, action)
    }

    /**
     * All the languages and term binding terminologies of the library's artefacts (archetypes,
     * templates and their overlays), read from their shredded forms, without compiling them: the
     * items offered by the OPT filters (Task24), as a filter keeping all of them.
     */
    fun optFilterItems(): OptFilter {
        val languages = sortedSetOf<String>()
        val terminologies = sortedSetOf<String>()
        doAllArchetypes { ara ->
            val materializers = when (ara) {
                is ArchLibTemplate -> listOf(ara.materializer) + ara.overlays.map { it -> it.materializer }
                is ArchLibAuthoredArchetype -> listOf(ara.materializer)
                is ArchLibTemplateOverlay -> listOf(ara.materializer)
                else -> emptyList()
            }
            materializers.forEach { it ->
                languages.addAll(it.readLanguages())
                terminologies.addAll(it.readBindingTerminologies())
            }
        }
        return OptFilter(languages, terminologies)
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
        private const val REGEX_ANY_PATTERN: String = ".*"
    }
}
