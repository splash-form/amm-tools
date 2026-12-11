package org.splashform.amm2Flattener

import org.splashform.aom2.model.archetype.RmOverlay
import org.splashform.amm2Validator.ArchetypePathAnalyser
import org.splashform.ammUtils.objectGraph.OgPath
import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.archetype.MultiplicityInterval
import org.splashform.aom2.model.archetype.Template
import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CAttributeTuple
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CComplexObjectProxy
import org.splashform.aom2.model.constraint.CIterator
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.constraint.SpecialisationStatus
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.amm2Validator.AmmValidationContext
import org.splashform.bmmModel.metaModel.model.BmmModel

/**
 * Generates a flat archetype from a source differential form archetype and its flat parent.
 * The flattener assumes that the differential archetype is valid according to the rules
 * implemented in the phase 1 and 2 validators ([AmmPhase1Validator], [AmmPhase2Validator]), and
 * defined by the openEHR ADL 2 specification; if it isn't, flattening may fail with an exception
 * (as in the Eiffel original), which the caller reports as an internal compile error.
 * Converted from the Eiffel `ARCHETYPE_FLATTENER`; the flat form of a non-specialised archetype
 * is just a copy of the differential, made by the caller.
 *
 * Differences from the Eiffel original:
 *  - Merge descriptor positions are 1-based, as in the original, to keep the merge-list logic
 *    (see [buildCaMergeList]) identical; they are converted only when indexing child lists.
 *  - The merge-list insert position may be null (it is `detachable` in the original's merge
 *    descriptor, but not in `add_merge_desc`): when the output attribute has no children, e.g.
 *    when the flat parent only constrains the attribute's existence or cardinality, objects are
 *    appended, rather than failing the original's `Non_empty_attribute` precondition.
 *  - A single-valued attribute with no children in the differential (e.g. only its existence is
 *    redefined) skips the primitive-object replacement check, rather than calling `first_child`
 *    on an empty list.
 *  - Tuple (second-order) constraints of a differential object are not copied onto the override
 *    target as shallow copies (the original's `tuple.twin`), which would leave two comparable
 *    tuples there when the target already had one (only the first then being rebuilt by
 *    `process_tuple_objects`); instead they are held pending in [pendingTuples], and rebuilt in
 *    [processTupleObjects] in place of any comparable tuple.
 *  - A use_node (proxy) of the flat parent redefined by an object of the child that is not one
 *    is first expanded, in a copy of the flat parent, into a copy of its target
 *    ([expandRedefinedProxies]), which the object is then overlaid on, as the phase 2 validator
 *    compares it with the target; and a use_node of the child redefining an object, or a use_node
 *    with another target, replaces it (in the original, the object, or the target path, is left).
 *
 * As in the Eiffel original, the flat form of a [Template] is a [Template] (made from the flat
 * parent), and that of a template overlay is an [AuthoredArchetype], like that of its flat
 * parent; the expansion of a flat template into an operational template is done by
 * [OperationalTemplateBuilder].
 */
class ArchetypeFlattener private constructor(
    archFlatParent: AuthoredArchetype,
    archDiffChild: Archetyped,
    refModel: BmmModel
) {

    companion object {
        /**
         * The flat form of [diffChild], a valid differential archetype, specialising the
         * archetype whose valid flat form is [flatParent]; [refModel] is the reference model of
         * both.
         */
        fun flatten(flatParent: AuthoredArchetype, diffChild: Archetyped, refModel: BmmModel): AuthoredArchetype {
            require(flatParent.isValid && flatParent.isFlat) { "Parent_valid" }
            require(diffChild.isValid && diffChild.isDifferential) { "Child_valid" }
            require(diffChild.specialisationDepth == flatParent.specialisationDepth + 1) { "Specialisation_relationship" }
            return ArchetypeFlattener(expandRedefinedProxies(flatParent, diffChild), diffChild, refModel).also { it -> it.execute() }.archFlatOut
        }

        /**
         * The paths in [flatParent] of its use_nodes (proxies) that objects of [child] redefine
         * with objects that are not use_nodes (nor archetype roots); [child] may be differential
         * or flat.
         */
        fun redefinedProxyPaths(flatParent: Archetyped, child: Archetyped): List<String> {
            val result = mutableListOf<String>()
            CIterator(child.definition).doAllOnEntry { node, _ ->
                if (node is CComplexObject && node !is CComplexObjectProxy && node !is CArchetypeRoot && !node.isRoot) {
                    val apa = ArchetypePathAnalyser.make(node.ogPath)
                    if (!apa.isPhantomPathAtLevel(flatParent.specialisationDepth)) {
                        val parentPath = apa.pathAtLevel(flatParent.specialisationDepth)
                        if (flatParent.hasObjectPath(parentPath) && flatParent.objectAtPath(parentPath) is CComplexObjectProxy && parentPath !in result)
                            result.add(parentPath)
                    }
                }
            }
            return result
        }

        /**
         * [flatParent], or, if [child] redefines any of its use_nodes ([redefinedProxyPaths]), a
         * copy of it with each of them replaced by a copy of its target, with the use_node's node
         * id, and occurrences if set (as use_nodes are expanded in the flat forms of a library).
         */
        fun expandRedefinedProxies(flatParent: AuthoredArchetype, child: Archetyped): AuthoredArchetype {
            val paths = redefinedProxyPaths(flatParent, child)
            if (paths.isEmpty())
                return flatParent
            val result = flatParent.deepCopy()
            paths.forEach { path ->
                val proxy = result.objectAtPath(path) as CComplexObjectProxy
                val copy = result.objectAtPath(proxy.targetPath).deepCopy()
                copy.setRootNodeId(proxy.nodeId)
                proxy.occurrences?.let { it -> copy.setOccurrences(it.deepCopy()) }
                requireNotNull(proxy.parent).replaceChildById(copy, proxy.nodeId)
                result.rebuild()
            }
            return result
        }
    }

    // ---------------- Access ----------------

    /** Flat archetype of the parent. */
    val archFlatParent: AuthoredArchetype = archFlatParent

    /** Archetype for which the flat form is being generated. */
    val archDiffChild: Archetyped = archDiffChild

    /**
     * Generated flat archetype: logically an overlay of [archDiffChild] on [archFlatParent]; a
     * [Template] if [archDiffChild] is one.
     */
    val archFlatOut: AuthoredArchetype =
        if (archDiffChild is Template) Template.makeFromOther(archFlatParent) else archFlatParent.deepCopy()

    /** Reference model used for flattening. */
    private val refModel: BmmModel = refModel

    // ---------------- Commands ----------------

    private fun execute() {
        // overlay various identification and meta-data elements, and adjust languages and translations
        archFlatOut.overlayDifferential(archDiffChild)

        // core definitional parts
        flattenDefinition()
        flattenRules()
        archFlatOut.terminology.merge(archDiffChild.terminology)

        // any parts that rely on paths have to be done after definition flattening: annotations
        if (archDiffChild is AuthoredArchetype) {
            archFlatOut.mergeAnnotationsFromResource(archDiffChild)
        }

        // rm_overlay: the parent's settings, with the child's added or overriding them
        archDiffChild.rmOverlay?.let { childOverlay ->
            (archFlatOut.rmOverlay ?: RmOverlay().also { it -> archFlatOut.rmOverlay = it }).mergeFrom(childOverlay, overriding = true)
        }

        archFlatOut.isValid = true
        archFlatOut.rebuild()
    }

    // ---------------- Implementation ----------------

    private val flatParentDepth: Int
        get() = archFlatParent.specialisationDepth

    /**
     * Build the flat archetype definition by traversing [archDiffChild] and determining what
     * nodes from the flat parent to add; make the changes to the output archetype.
     */
    private fun flattenDefinition() {
        // traverse flat output and mark every node as inherited
        archFlatOut.definition.setSubtreeSpecialisationStatus(SpecialisationStatus.INHERITED)

        // initialise tuple post-processing lists
        tupleObjects.clear()
        pendingTuples.clear()

        // do all nodes
        CIterator(archDiffChild.definition).doUntilSurface({ node, _ -> overlayAcNode(node) }, { node -> overlayAcNodeTest(node) })

        // do root node
        archFlatOut.definition.overlayDifferentialRoot(archDiffChild.definition)

        // now graft in any 'ADD' C_ATTRIBUTEs on root node
        archDiffChild.definition.attributes.forEach { diffAttr ->
            when {
                // non-differential path top level attribute to be added
                !diffAttr.hasDifferentialPath -> {
                    if (!archFlatOut.definition.hasAttribute(diffAttr.rmAttributeName))
                        archFlatOut.definition.putAttribute(diffAttr.deepCopy())
                }

                // differential path attribute to be added deeper down
                !archFlatOut.definition.hasPath(diffAttr.ogPath.asString()) -> {
                    val ogCoParentPathInDiff = diffAttr.ogPath.parentPath()
                    val coParentPathInDiff = ogCoParentPathInDiff.asString()

                    // if parent path not findable, overlay it, it must contain some id overrides
                    if (!archFlatOut.definition.hasObjectPath(coParentPathInDiff))
                        overlayDifferentialPath(ogCoParentPathInDiff)

                    if (archFlatOut.definition.hasObjectPath(coParentPathInDiff)) {
                        val caClone = diffAttr.deepCopy()
                        caClone.clearDifferentialPath()
                        (archFlatOut.definition.objectAtPath(coParentPathInDiff) as? CComplexObject)?.putAttribute(caClone)
                    } else
                        error("flatten_definition location #1 - can't find overlay location for C_COMPLEX_OBJECT at $coParentPathInDiff")
                }
            }
        }

        // perform tuple post processing
        processTupleObjects()
    }

    /** Perform overlays of a C_ATTRIBUTE node from the differential archetype on the corresponding node in the flat output. */
    private fun overlayAcNode(acDiffNode: ArchetypeConstraint) {
        val caDiff = acDiffNode as? CAttribute ?: return

        // --------------------- STEP 1: locate node in flat output -------------------------
        // First we have to figure out the path of the overlay location in the output flat. It could be:
        //  * the exact path of the differential C_ATTRIBUTE (including any differential path)
        //  * the flat parent form of this path, if no previous overlays have overridden any
        //    object nodes in the path.
        val caPathInOutput = caDiff.path
        if (!archFlatOut.hasPath(caPathInOutput)) {
            // --------------------- STEP 2: perform any differential path node_id overrides -------------------------
            // this supports the ability of a differential path to contain an override of an id code in it.
            if (caDiff.hasDifferentialPath)
                // there must be id-code overrides in some differential path in the path; we need to overlay these
                // into the output archetype structure
                overlayDifferentialPath(caDiff.ogPath)
            else
                error("overlay_ac_node location #1 - can't find overlay location for C_ATTRIBUTE at $caPathInOutput")
        }
        val caOutput = archFlatOut.attributeAtPath(caPathInOutput)

        // figure out the corresponding C_ATTRIBUTE node in the flat ancestor
        val caInFlatParent = archFlatParent.attributeAtPath(ArchetypePathAnalyser.make(caDiff.ogPath).pathAtLevel(flatParentDepth))

        // --------------------- STEP 3: perform C_ATTRIBUTE overrides -------------------------
        if (caDiff.isProhibited) {
            // existence = {0}; for correct data validation we need the attribute marked as
            // prohibited, otherwise it appears that the attribute is allowed; it is kept in the
            // flat form, with its objects (shown as removed), and removed in operational
            // templates (see OperationalTemplateBuilder)
            caOutput.setProhibited()
            caOutput.specialisationStatus = SpecialisationStatus.REDEFINED
        } else {
            // all attributes: overlay the attribute existence if that has been changed
            caDiff.existence?.let { ex ->
                caOutput.existence = ex.deepCopy()
                caOutput.specialisationStatus = SpecialisationStatus.REDEFINED
            }

            // and its constraint strength
            caDiff.constraintStatus?.let { it ->
                caOutput.constraintStatus = it
                caOutput.specialisationStatus = SpecialisationStatus.REDEFINED
            }

            // --------------------- STEP 4: process C_ATTRIBUTE children -------------------------
            when {
                // attribute in a tuple constraint: remove all child C_OBJECTs and do a complete replacement
                caDiff.isSecondOrderConstrained -> {
                    caOutput.removeAllChildren()
                    caDiff.children.forEach { cpo ->
                        val coCopy = cpo.deepCopy()
                        coCopy.specialisationStatus = SpecialisationStatus.REDEFINED
                        caOutput.putChild(coCopy)
                    }

                    // record the parent object in the output flat in the tuple post-processing list
                    caOutput.parent?.let { it -> addTupleObject(it) }
                }

                // if a container attribute then do a merge
                caDiff.isMultiple -> {
                    // overlay the cardinality if that was changed
                    caDiff.cardinality?.let { card ->
                        caOutput.cardinality = card.deepCopy()
                        caOutput.specialisationStatus = SpecialisationStatus.REDEFINED
                    }
                    // for container attributes in the source archetype, we build a merge list to
                    // properly deal with 'after' and 'before' keywords in the differential archetype
                    buildCaMergeList(caOutput, caDiff)
                    caMergeList.forEach { mergeDesc -> doCaMerge(caOutput, caDiff, caInFlatParent, mergeDesc) }
                }

                // single-valued attribute, C_PRIMITIVE_OBJECT replacing a C_COMPLEX_OBJECT: replace
                caDiff.hasChildren && caDiff.firstChild() is CPrimitiveObject && caOutput.hasChildren && caOutput.firstChild() is CComplexObject ->
                    caOutput.replaceChildById(caDiff.firstChild().deepCopy(), caOutput.firstChild().nodeId)

                // single-valued attribute: do a merge of alternates, with a synthesised merge
                // descriptor that just says merge everything to the end
                else -> doCaMerge(caOutput, caDiff, caInFlatParent, MergeDesc(1, caDiff.childCount, null, false))
            }
        }
    }

    /**
     * True if a conformant path of [cNode] in the differential archetype is found within the flat
     * parent archetype, i.e. [cNode] is inherited or redefined from the parent (but not new).
     */
    private fun overlayAcNodeTest(cNode: ArchetypeConstraint): Boolean {
        val apa = ArchetypePathAnalyser.make(cNode.ogPath)
        return !apa.isPhantomPathAtLevel(flatParentDepth) && archFlatParent.hasPath(apa.pathAtLevel(flatParentDepth))
    }

    /**
     * Overlay a differential path onto the flat output structure. Only call for paths that are
     * not findable in the output: it means that the path contains a specialised id-code that
     * needs to be written into the output; the path will then be findable.
     */
    private fun overlayDifferentialPath(ogDiffPath: OgPath) {
        require(!archFlatOut.definition.hasPath(ogDiffPath.asString())) { "not arch_flat_out.definition.has_path (an_og_diff_path)" }
        var ccoCsr: CComplexObject = archFlatOut.definition
        ogDiffPath.forEach { pathItem ->
            // navigate to C_ATTRIBUTE
            val caCsr = ccoCsr.attributeWithName(pathItem.attrName)
            val coDiffNodeId = pathItem.objectId

            // navigate to C_COMPLEX_OBJECT & adjust id if needed
            when {
                pathItem.isAddressable -> {
                    var setSpecSts = false
                    if (Adl2TermCodeTools.specialisationDepthFromCode(coDiffNodeId) == archDiffChild.specialisationDepth &&
                        !caCsr.hasChildWithId(coDiffNodeId)
                    ) {
                        caCsr.replaceNodeId(Adl2TermCodeTools.codeAtLevel(coDiffNodeId, flatParentDepth), coDiffNodeId)
                        setSpecSts = true
                    }
                    ccoCsr = checkNotNull(caCsr.childWithId(coDiffNodeId) as? CComplexObject) {
                        "overlay_differential_path: object $coDiffNodeId in ${ogDiffPath.asString()} is not a C_COMPLEX_OBJECT"
                    }
                    if (setSpecSts)
                        ccoCsr.specialisationStatus = SpecialisationStatus.REDEFINED
                }

                caCsr.hasChildren -> (caCsr.firstChild() as? CComplexObject)?.let { it -> ccoCsr = it }
            }
        }
        check(archFlatOut.definition.hasPath(ogDiffPath.asString())) { "arch_flat_out.definition.has_path (an_og_diff_path)" }
    }

    // ---------------- Merging ----------------

    /**
     * Merge descriptor: objects [startPos]..[endPos] (1-based, inclusive) of the differential
     * attribute's children are to be merged into the output attribute's children, before (if
     * [beforeFlag]) or after [coOutputInsertPos] (an object, rather than an index, because
     * insertions make the list change), or at the end if that is null.
     */
    private class MergeDesc(startPos: Int, endPos: Int, coOutputInsertPos: CObject?, beforeFlag: Boolean) {
        val startPos: Int = startPos
        val endPos: Int = endPos
        val coOutputInsertPos: CObject? = coOutputInsertPos
        val beforeFlag: Boolean = beforeFlag
    }

    /** Merge descriptor list, used like a set of transactions by [doCaMerge]. */
    private val caMergeList: MutableList<MergeDesc> = mutableListOf()

    /** Create a merge descriptor for use in later merging. */
    private fun addMergeDesc(srcStartPos: Int, srcEndPos: Int, tgtCoOutputInsertPos: CObject?, beforeFlag: Boolean) {
        require(srcStartPos <= srcEndPos) { "Index_validity" }
        caMergeList.add(MergeDesc(srcStartPos, srcEndPos, tgtCoOutputInsertPos, beforeFlag))
    }

    /**
     * Build the merge list for merging objects in container attribute [caDiff] into the
     * corresponding container attribute [caOutput] in the output structure, using ordering
     * information in the source attribute objects, and replacing or inserting as appropriate.
     * Positions in the differential child list ([coList]) are 1-based, as in the Eiffel original.
     */
    private fun buildCaMergeList(caOutput: CAttribute, caDiff: CAttribute) {
        caMergeList.clear()
        var startPos = 1
        var endPos: Int
        var afterPending = false
        var coOutputCsr: CObject? = caOutput.children.firstOrNull()
        val coList = caDiff.children
        var index = 1
        while (index <= coList.size) {
            // find the next ordering marker, or end of list
            while (index <= coList.size && coList[index - 1].siblingOrder == null) {
                index++
            }

            if (index <= coList.size) {
                val siblingAnchor = checkNotNull(coList[index - 1].siblingOrder)

                // grab pending series from startPos to here - 1 and make a merge record for it
                if (afterPending) {
                    endPos = index - 1
                    addMergeDesc(startPos, endPos, coOutputCsr, false)
                    afterPending = false
                    startPos = endPos + 1
                }

                // obtain the sibling anchor in the output flat: if overlay has already occurred,
                // we look for the sibling anchor using the child level node id, otherwise the
                // flat parent level id
                coOutputCsr = if (caOutput.hasChildWithId(siblingAnchor.siblingNodeId))
                    caOutput.childWithId(siblingAnchor.siblingNodeId)
                else
                    caOutput.childWithId(Adl2TermCodeTools.codeAtLevel(siblingAnchor.siblingNodeId, flatParentDepth))

                if (siblingAnchor.isBefore) {
                    // marker is 'before': the merge list is from the last point already taken
                    // care of + 1, until the current object, and the merge target in the output
                    // structure is the object with the same id as the one carrying the marker
                    endPos = index
                    addMergeDesc(startPos, endPos, coOutputCsr, true)
                    startPos = endPos + 1
                } else {
                    // marker is 'after': all the objects from the last position dealt with, up
                    // until the one with the marker on it (but not including it), have to be
                    // merged before the cursor object in the output list; then the source list
                    // start position is reset to the item with the 'after' marker
                    if (index != 1 && index > startPos)
                        addMergeDesc(startPos, index - 1, coOutputCsr, true)

                    // now take care of series starting with current 'after' marker
                    startPos = index
                    afterPending = true
                }
                index++
            }
        }

        if (afterPending) {
            // if there is a last 'after' section, create a merge record for it
            addMergeDesc(startPos, coList.size, coOutputCsr, false)
        } else {
            // deal with whatever is left in the list (could be everything)
            coOutputCsr = null
            endPos = startPos
            for (coCsrPos in startPos..coList.size) {
                val coNodeId = coList[coCsrPos - 1].nodeId
                if (Adl2TermCodeTools.codeExistsAtLevel(coNodeId, flatParentDepth)) {
                    val coParentNodeId = Adl2TermCodeTools.codeAtLevel(coNodeId, flatParentDepth)

                    // try to find redefinition parent of node
                    when {
                        caOutput.hasChildWithId(coParentNodeId) && caOutput.childWithId(coParentNodeId) !== coOutputCsr -> {
                            // create a merge record for objects so far
                            if (coOutputCsr != null) {
                                addMergeDesc(startPos, endPos, coOutputCsr, false)
                                startPos = endPos + 1
                                endPos = startPos
                            }
                            coOutputCsr = caOutput.childWithId(coParentNodeId)
                        }
                        else -> endPos++
                    }
                } else
                    endPos++
            }

            // if there is anything left, create a merge record for it
            if (startPos <= coList.size)
                addMergeDesc(startPos, coList.size, coOutputCsr ?: caOutput.children.lastOrNull(), false)
        }
    }

    /**
     * Merge [caDiff]'s children described by [mergeDesc] into [caOutput]. [caFlatParent] is the
     * corresponding node in the flat parent, needed where cloning occurs.
     */
    private fun doCaMerge(caOutput: CAttribute, caDiff: CAttribute, caFlatParent: CAttribute, mergeDesc: MergeDesc) {
        // the insert position, if replaced in the output by an earlier merge (by a complete
        // replace in overlayCoNode), is its replacement, with the same id (not in Eiffel original)
        var coOutputInsertPos = mergeDesc.coOutputInsertPos?.let { pos ->
            if (caOutput.hasChild(pos)) pos else caOutput.children.firstOrNull { it -> it.nodeId == pos.nodeId }
        }
        for (i in mergeDesc.startPos..mergeDesc.endPos) {
            val coChildDiff = caDiff.children[i - 1]
            var coOverrideTarget: CObject? = null

            if (Adl2TermCodeTools.specialisationStatusFromCode(coChildDiff.nodeId, archDiffChild.specialisationDepth) == SpecialisationStatus.ADDED) {
                // ===================== ADD new: detect via node id =====================
                // if the node id indicates it is to be added new in this level, e.g. something
                // like id0.3 in level 2, add the node
                val newObj = coChildDiff.deepCopy()
                newObj.deepSetSpecialisationStatusAdded()
                coOutputInsertPos = insertChild(caOutput, newObj, coOutputInsertPos, mergeDesc.beforeFlag)

            } else {
                val nodeIdInFlatAnc = Adl2TermCodeTools.codeAtLevel(coChildDiff.nodeId, flatParentDepth)

                when {
                    // ================== Direct REPLACE: child node id is same as that of object in ancestor ================
                    caOutput.hasChildWithId(coChildDiff.nodeId) -> {
                        val target = caOutput.childWithId(coChildDiff.nodeId)
                        coOverrideTarget = target

                        if (coChildDiff.isProhibited) {
                            // ------ REMOVE: the node is kept in the flat form, prohibited (occurrences {0}), with
                            // its subtree (shown as removed); it is removed in operational templates (see
                            // OperationalTemplateBuilder) --------
                            target.setOccurrences(MultiplicityInterval.makeProhibited())
                            target.specialisationStatus = SpecialisationStatus.REDEFINED
                            coOutputInsertPos = target
                        } else {
                            overlayCoNode(caOutput, target, coChildDiff)

                            // reset the insert pos marker object in case the above call caused a new object creation
                            coOutputInsertPos = caOutput.childWithId(coChildDiff.nodeId)
                        }
                    }

                    // ===================== Logical REDEFINE: child node id is specialised in this level ========================
                    caFlatParent.hasChildWithId(nodeIdInFlatAnc) -> {
                        // set to true if a clone of the subtree of the corresponding node in the flat
                        // parent is to be created in the output, prior to overlay by the diff child structure
                        var cloneNeeded = false

                        if (caOutput.hasChildWithId(nodeIdInFlatAnc)) {
                            // REDEFINE: node with parent node_id still available in flat output
                            val coOverrideCandidate = caOutput.childWithId(nodeIdInFlatAnc)

                            if (coChildDiff is CArchetypeRoot && (coOverrideCandidate is ArchetypeSlot ||
                                    coOverrideCandidate is CComplexObject && coOverrideCandidate !is CArchetypeRoot)
                            ) {
                                // --------- REDEFINE of ARCHETYPE_SLOT by C_ARCHETYPE_ROOT: ALWAYS add --------
                                // --------- REDEFINE of empty C_COMPLEX_OBJECT by C_ARCHETYPE_ROOT: ALWAYS add --------
                                // no override target is set: the slot-filling is done here, and we
                                // don't (of course) override the slot with the filler
                                val newObj = coChildDiff.deepCopy()
                                newObj.specialisationStatus = SpecialisationStatus.REDEFINED
                                caOutput.putChildLeft(newObj, coOverrideCandidate)
                            } else {
                                coOverrideTarget = coOverrideCandidate

                                // determine if clone needed: we don't clone if:
                                //  * override target has max occurrences = 1 set OR
                                //  * child diff obj being processed is sole child of its parent, and has max occurrences = 1
                                cloneNeeded = !(coOverrideCandidate.effectiveOccurrences(::rmPropertyObjectMultiplicity).upper == 1 ||
                                    caDiff.aggregateOccurrencesUpperIsOne(nodeIdInFlatAnc, ::rmPropertyObjectMultiplicity))
                            }
                        } else
                            // REDEFINE: node with parent node_id only available in flat ancestor - this means
                            // that in the flat output, an object with the parent node id has already been
                            // overridden - cloning is unavoidable
                            cloneNeeded = true

                        if (cloneNeeded) {
                            val clone = caFlatParent.childWithId(nodeIdInFlatAnc).deepCopy()
                            clone.setRootNodeId(coChildDiff.nodeId)
                            clone.setSubtreeSpecialisationStatus(SpecialisationStatus.INHERITED)
                            clone.specialisationStatus = SpecialisationStatus.REDEFINED
                            coOverrideTarget = clone
                            coOutputInsertPos = insertChild(caOutput, clone, coOutputInsertPos, mergeDesc.beforeFlag)
                        } else
                            // if there is an override target set, perform an id override
                            coOverrideTarget?.parent?.replaceNodeId(nodeIdInFlatAnc, coChildDiff.nodeId)

                        coOverrideTarget?.let { target ->
                            overlayCoNode(caOutput, target, coChildDiff)

                            // reset the insert pos marker object in case the above call caused a new object creation
                            coOutputInsertPos = caOutput.childWithId(coChildDiff.nodeId)
                        }
                    }

                    else -> error("do_ca_merge location #1 - child archetype node with path ${coChildDiff.path} can't be flattened")
                }
            }

            // -------- Deal with C_COMPLEX_OBJECT sub-structure in override cases ------------
            // graft in any C_ATTRIBUTEs under the differential C_COMPLEX_OBJECT which are new (ADDs)
            // with respect to the flat output C_ATTRIBUTE, and have not yet been cloned or copied
            // above, and don't have a differential path (the latter are dealt with in flattenDefinition).
            val outputCco = coOverrideTarget as? CComplexObject
            if (outputCco != null && coChildDiff is CComplexObject) {
                coChildDiff.attributes.forEach { childCa ->
                    if (!childCa.hasDifferentialPath && !outputCco.hasAttribute(childCa.rmAttributeName)) {
                        outputCco.putAttribute(childCa.deepCopy())

                        // if the attribute is part of a tuple of this C_OBJECT, record the parent
                        // object in the output flat in the tuple post-processing list
                        if (childCa.isSecondOrderConstrained)
                            outputCco.attributeWithName(childCa.rmAttributeName).parent?.let { it -> addTupleObject(it) }
                    }
                }
            }
        }
    }

    /**
     * Put [newObj] into [caOutput] before (if [beforeFlag]) or after [insertPos], or at the end if
     * [insertPos] is null, and return the insert position for any following object: [newObj] if it
     * was put after [insertPos], else [insertPos].
     */
    private fun insertChild(caOutput: CAttribute, newObj: CObject, insertPos: CObject?, beforeFlag: Boolean): CObject? =
        when {
            insertPos == null -> {
                caOutput.putChild(newObj)
                null
            }
            beforeFlag -> {
                caOutput.putChildLeft(newObj, insertPos)
                insertPos
            }
            else -> {
                caOutput.putChildRight(newObj, insertPos)
                newObj
            }
        }

    /**
     * Perform a node-level overlay with a target output node and a source child node. This might
     * create a new copy of [coChildDiff] if [coOverrideTarget] is any-allowed (no children); if
     * this happens, the replaced object in the output won't be the insert position any more.
     */
    private fun overlayCoNode(caOutput: CAttribute, coOverrideTarget: CObject, coChildDiff: CObject) {
        require(caOutput.hasChild(coOverrideTarget)) { "Target_is_child_of_attr_node" }
        require(coOverrideTarget.nodeId == coChildDiff.nodeId) { "Nodes_have_same_id" }

        when {
            // ------ REPLACE C_COMPLEX_OBJECT - any_allowed - complete replace, regardless of AOM subtype -----
            // ------ REPLACE C_PRIMITIVE_OBJECT - complete replace, regardless of AOM subtype -----
            // ------ REPLACE by C_COMPLEX_OBJECT_PROXY, of an object or of a proxy with another target - complete replace -----
            coOverrideTarget is CComplexObject && coOverrideTarget.anyAllowed && coChildDiff !is CComplexObject ||
                coChildDiff is CPrimitiveObject ||
                coChildDiff is CComplexObjectProxy && (coOverrideTarget !is CComplexObjectProxy || coOverrideTarget.targetPath != coChildDiff.targetPath) -> {
                val newObj = coChildDiff.deepCopy()
                caOutput.replaceChildById(newObj, newObj.nodeId)
                newObj.specialisationStatus = SpecialisationStatus.REDEFINED
            }

            // ------ Any other REPLACE: just do local node override ---------
            else -> {
                caOutput.overlayDifferential(coOverrideTarget, coChildDiff)

                // deal with any second-order constraint on the C_OBJECT
                if (coChildDiff is CComplexObject && coChildDiff.hasAttributeTuples) {
                    val ccoOvd = coOverrideTarget as CComplexObject
                    coChildDiff.attributeTuples.forEach { tuple -> pendingTuples.add(ccoOvd to tuple) }
                    addTupleObject(ccoOvd)
                }
            }
        }
    }

    // ---------------- Tuples ----------------

    /** [CComplexObject]s of the output whose attribute tuples need rebuilding; each appears once. */
    private val tupleObjects: MutableList<CComplexObject> = mutableListOf()

    /** Tuples of differential objects to be put on (or to replace comparable tuples of) their output counterparts. */
    private val pendingTuples: MutableList<Pair<CComplexObject, CAttributeTuple>> = mutableListOf()

    private fun addTupleObject(cco: CComplexObject) {
        if (tupleObjects.none { it -> it === cco }) {
            tupleObjects.add(cco)
        }
    }

    /**
     * Tuples refer to the [CAttribute]s and [CPrimitiveObject]s they constrain; when parts of an
     * object structure are copied, as occurs in flattening, a tuple can end up referring to the
     * wrong (e.g. differential) attributes and objects. This can usually only be rectified when
     * the whole definition structure is done, in this post-processing step: each tuple of each
     * recorded object (and each pending differential tuple) is rebuilt over the same-named
     * attributes of that object, replacing any comparable tuple there.
     */
    private fun processTupleObjects() {
        tupleObjects.forEach { cco ->
            val tuples = cco.attributeTuples.toList() + pendingTuples.filter { it -> it.first === cco }.map { it -> it.second }
            tuples.forEach { caTuple ->
                val newCaTuple = CAttributeTuple()
                caTuple.members.forEach { ca -> newCaTuple.putMember(cco.attributeWithName(ca.rmAttributeName)) }
                newCaTuple.rebuild()
                if (cco.hasComparableAttributeTuple(newCaTuple))
                    cco.replaceComparableAttributeTuple(newCaTuple)
                else
                    cco.putAttributeTuple(newCaTuple)
            }
        }
    }

    // ---------------- Rules ----------------

    /** Build the flat archetype rules as the sum of the parent and source rules; assertions are immutable, so are shared. */
    private fun flattenRules() {
        archDiffChild.rules?.forEach { rule -> archFlatOut.addRule(rule) }
    }

    private fun rmPropertyObjectMultiplicity(aTypeName: String, aPropPath: String): MultiplicityInterval =
        AmmValidationContext.toAmmInterval(refModel.propertyObjectMultiplicity(aTypeName, aPropPath))
}