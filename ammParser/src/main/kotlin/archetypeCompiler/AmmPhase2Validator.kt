package org.splashform.archetypeCompiler

import org.splashform.aom2.model.archetype.AmmDefinitions
import org.splashform.aom2.model.archetype.MultiplicityInterval
import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CComplexObjectProxy
import org.splashform.aom2.model.constraint.CIterator
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.constraint.SpecialisationStatus
import org.splashform.aom2.model.primitive.CInteger
import org.splashform.aom2.model.primitive.COrdered
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.primitive.CString
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.bmmModel.metaModel.feature.BmmContainerProperty
import org.splashform.bmmModel.metaModel.metaClass.BmmEnumerationInteger
import org.splashform.bmmModel.metaModel.metaClass.BmmEnumerationString

/**
 * Phase 2 validation: validation of the archetype against the reference model (all archetypes),
 * and against its flat parent archetype (specialised archetypes). Converted from the Eiffel
 * `AOM_PHASE_2_VALIDATOR`.
 *
 * Stateless: all per-archetype state is in the [AmmValidationContext] passed to [validate], plus
 * the flat parent's slot-fillers index for specialised archetypes.
 *
 * Differences from the Eiffel original:
 *  - Paths in messages are plain paths; the Eiffel `annotated_path` (path with term texts in the
 *    display language) is not converted (see [org.splashform.aom2.model.archetype.Archetype]).
 *  - `validate_rules` is not converted: rules are still unparsed source text (see
 *    [org.splashform.aom2.model.archetype.Archetype.rulesIndex]), so there are no rule paths to check.
 *  - Computed properties are BMM functions here, not properties marked `is_computed` (see
 *    [computedPropertyDefinition]): an attribute constraint on one gives the WCARMC warning, and
 *    its children are type-checked against the function's result type; existence and
 *    cardinality checks don't apply.
 *  - AMM primitive constrainer types use the AMM built-in type names
 *    ([AmmDefinitions.PRIMITIVE_AOM_CONSTRAINED_TYPES], e.g. `Decimal`, `Duration`), which a
 *    reference model needn't define; [rmNodeValidateTest] therefore accepts them, leaving
 *    [rmNodeValidate] to map them onto the RM type as usual.
 *  - The RM container cardinality used by VCACA/WCACA is the property's object multiplicity
 *    (0..*), since BMM container properties here carry no separate cardinality.
 *  - The info message ICORMTS (type substitution applied) is not emitted, since there is no info
 *    level in [org.splashform.grammarUtils.logger.CompileStatusReporter]; the substitution itself
 *    is still performed.
 *  - `set_enumerated_type_constraint` on an enumeration-typed [CInteger]/[CString] is not
 *    converted (no such flag on the constraint classes); their RM type name is still reset.
 */
object AmmPhase2Validator {

    // ---------------- Validation ----------------

    fun validate(ctx: AmmValidationContext, flatParentSlotFillersIndex: Map<String, Set<String>>) {
        // reference model validation - needed for all archetypes, top-level and specialised,
        // since specialised archetypes can contain new nodes that need to be validated all the
        // way through to the RM
        if (ctx.passed) {
            validateReferenceModel(ctx)
        }

        if (ctx.passed) {
            validateCObjectProxyReferences(ctx)
        }

        // validation requiring valid specialisation ancestor
        if (ctx.passed && ctx.isSpecialised) {
            validateSpecialisedDefinition(ctx, flatParentSlotFillersIndex)
        }
    }

    // ---------------- Implementation ----------------

    /** Validate use_node (proxy) references: each target path must exist in the archetype or its flat parent. */
    private fun validateCObjectProxyReferences(ctx: AmmValidationContext) {
        val diff = ctx.archDiffChild
        diff.useNodeIndex.keys.forEach { targetPath ->
            if (!(diff.definition.hasPath(targetPath) || ctx.isSpecialised && ctx.flatParent.definition.hasPath(targetPath))) {
                ctx.addError("VUNP", targetPath)
            }
        }
    }

    /** Validate the definition of a specialised archetype against its flat parent. */
    private fun validateSpecialisedDefinition(ctx: AmmValidationContext, flatParentSlotFillersIndex: Map<String, Set<String>>) {
        require(ctx.isSpecialised) { "Target_specialised" }
        CIterator(ctx.archDiffChild.definition).doIf(
            { node, _ -> specialisedNodeValidate(ctx, node, flatParentSlotFillersIndex) },
            { node -> specialisedNodeValidateTest(ctx, node) }
        )
    }

    /**
     * True if, for a slot path that is in the ancestor slot-fillers index, [fillerArchetypeId] is
     * a valid filler. Allows for different minor / patch versions, e.g. filler id
     * 'openEHR-EHR-COMPOSITION.discharge.v1' matches 'openEHR-EHR-COMPOSITION.discharge.v1.3.28'.
     */
    private fun slotFillerValid(slotPath: String, fillerArchetypeId: String, flatParentSlotFillersIndex: Map<String, Set<String>>): Boolean {
        val ids = requireNotNull(flatParentSlotFillersIndex[slotPath]) { "flat_parent_slot_fillers_index.has (a_slot_path)" }
        return fillerArchetypeId in ids || ids.any { it -> it.startsWith(fillerArchetypeId) }
    }

    /**
     * Validate nodes in a differential specialised archetype; nodes are pre-tested (by
     * [specialisedNodeValidateTest]) and can be assumed to have a matching path in the flat parent.
     */
    private fun specialisedNodeValidate(ctx: AmmValidationContext, node: ArchetypeConstraint, flatParentSlotFillersIndex: Map<String, Set<String>>) {
        val flatParent = ctx.flatParent
        val flatDepth = flatParent.specialisationDepth

        if (node is CAttribute) {
            val caChildDiff = node
            val caPathInFlat = ArchetypePathAnalyser.make(caChildDiff.ogPath).pathAtLevel(flatDepth)
            val caInFlatAnc = flatParent.attributeAtPath(caPathInFlat)

            if (!caChildDiff.cConformsTo(caInFlatAnc)) {
                when {
                    caChildDiff.isSingle && !caInFlatAnc.isSingle ->
                        ctx.addError("VSAM1", caChildDiff.path)

                    !caChildDiff.isSingle && caInFlatAnc.isSingle ->
                        ctx.addError("VSAM2", caChildDiff.path)

                    !caChildDiff.existenceConformsTo(caInFlatAnc) ->
                        ctx.addError("VSANCE", caChildDiff.path, caChildDiff.existence?.asString(), caInFlatAnc.path, caInFlatAnc.existence?.asString())

                    !caChildDiff.cardinalityConformsTo(caInFlatAnc) ->
                        ctx.addError("VSANCC", caChildDiff.path, caChildDiff.cardinality?.asString(), caInFlatAnc.path, caInFlatAnc.cardinality?.asString())
                }
            }

        } else if (node is CObject) {
            val coChildDiff = node
            var coInFlatAnc = flatParent.objectAtPath(ArchetypePathAnalyser.make(coChildDiff.ogPath).pathAtLevel(flatDepth))
            val coChildPath = coChildDiff.path
            val coFlatAncPath = coInFlatAnc.path

            // ----------------------------------------------------------------------------------
            // this block of tests checks conformance for specific cases when the child and parent
            // AOM types are different
            // ----------------------------------------------------------------------------------
            val flatAncAtStart = coInFlatAnc
            when {
                // C_ARCHETYPE_ROOT specialises (i.e. fills) an ARCHETYPE_SLOT
                coChildDiff is CArchetypeRoot && flatAncAtStart is ArchetypeSlot -> {
                    if (flatParentSlotFillersIndex.containsKey(flatAncAtStart.path)) {
                        when {
                            // doesn't match the slot definition
                            !ctx.archetypeRefMatchesSlot(coChildDiff.archetypeRef, flatAncAtStart) ->
                                ctx.addError("VARXS", coChildPath, coChildDiff.archetypeRef)

                            // matches def, but not found in actual list from current repo
                            !slotFillerValid(flatAncAtStart.path, coChildDiff.archetypeRef, flatParentSlotFillersIndex) ->
                                ctx.addError("VARXR", coChildPath, coChildDiff.archetypeRef)

                            // filler id is not specialised
                            Adl2TermCodeTools.specialisationDepthFromCode(coChildDiff.nodeId) != ctx.archDiffChild.specialisationDepth ->
                                ctx.addError("VARXID", coChildDiff.nodeId, coChildPath, flatAncAtStart.nodeId)
                        }
                    } else {
                        ctx.addError("compiler_unexpected_error", "${this::class.simpleName}.specialisedNodeValidate location 3; descriptor does not have slot match list")
                    }
                }

                // ARCHETYPE_SLOT redefines ARCHETYPE_SLOT
                coChildDiff is ArchetypeSlot && flatAncAtStart is ArchetypeSlot -> {
                    if (coChildDiff.nodeId != flatAncAtStart.nodeId) {
                        ctx.addError("VDSSID", coChildDiff.nodeId, coChildPath, flatAncAtStart.nodeId)
                    }
                }

                // C_ARCHETYPE_ROOT redefines C_ARCHETYPE_ROOT
                coChildDiff is CArchetypeRoot && flatAncAtStart is CArchetypeRoot -> {
                    val matchedChild = ctx.library.archetypeMatchingRef(coChildDiff.archetypeRef)
                    if (matchedChild != null) {
                        // matching archetype exists, but not same as or else in lineage of parent archetype
                        if (coChildDiff.archetypeRef != flatAncAtStart.archetypeRef) {
                            // the following lookup has to work, because the parent is already validated
                            val matchedParent = ctx.library.archetypeMatchingRef(flatAncAtStart.archetypeRef)
                            if (matchedParent != null && !matchedChild.hasAncestorDescriptor(matchedParent)) {
                                ctx.addError("VARXAV", coChildPath, coChildDiff.archetypeRef, flatAncAtStart.archetypeRef)
                            }
                        }
                    } else {
                        ctx.addError("VARXRA", coChildPath, coChildDiff.archetypeRef)
                    }
                }

                // where C_COMPLEX_OBJECT redefines a C_COMPLEX_OBJECT_PROXY: if the child is a
                // redefine of a use_node (internal ref), then we have to do the comparison to the
                // use_node target - so we re-assign coInFlatAnc to point to the target structure;
                // unless they both are use_nodes, in which case leave them as is
                coChildDiff is CComplexObject && flatAncAtStart is CComplexObjectProxy -> {
                    if (flatParent.hasObjectPath(flatAncAtStart.path)) {
                        coInFlatAnc = flatParent.objectAtPath(flatAncAtStart.path)
                    } else {
                        ctx.addError("VSUNT", coChildPath, coChildDiff::class.simpleName, coFlatAncPath, flatAncAtStart::class.simpleName)
                    }
                }

                // a C_COMPLEX_OBJECT with any_allowed = True can be redefined into anything
                // (basic conformance - RM type, occurrences - checked below)
                flatAncAtStart is CComplexObject && flatAncAtStart.anyAllowed -> {}

                // else the AOM meta-types must be the same
                coChildDiff::class != flatAncAtStart::class ->
                    ctx.addError("VSONT", coChildDiff.rmTypeName, coChildPath, coChildDiff::class.simpleName, flatAncAtStart.rmTypeName,
                        coFlatAncPath, flatAncAtStart::class.simpleName)
            }

            // ----------------------------------------------------------------------------------
            // now do generic tests that apply to all AOM node types
            // ----------------------------------------------------------------------------------
            if (ctx.passed) {
                val caChild = coChildDiff.parent
                val coAncOcc = coInFlatAnc.occurrences
                // now evaluate cConformsTo()
                if (!coChildDiff.cConformsTo(coInFlatAnc) { desc, anc -> ctx.refModel.typeConformsTo(desc, anc) }) {
                    when {
                        // RM type non-conformance was the reason
                        !ctx.refModel.typeConformsTo(coChildDiff.rmTypeName, coInFlatAnc.rmTypeName) ->
                            ctx.addError("VSONCT", coChildPath, coChildDiff.rmTypeName, coFlatAncPath, coInFlatAnc.rmTypeName)

                        // occurrences non-conformance was the reason
                        !coChildDiff.occurrencesConformsTo(coInFlatAnc) ->
                            ctx.addError("VSONCO", coChildPath, coChildDiff.occurrencesAsString(), coFlatAncPath, coInFlatAnc.occurrences?.asString())

                        // node id non-conformance value mismatch was the reason
                        !coChildDiff.nodeIdConformsTo(coInFlatAnc) ->
                            ctx.addError("VSONI", coChildPath, coChildDiff.nodeId, coFlatAncPath, coInFlatAnc.nodeId)

                        // leaf object value redefinition
                        coChildDiff is CPrimitiveObject && coInFlatAnc is CPrimitiveObject ->
                            ctx.addError("VPOV", coChildDiff.rmTypeName, coChildPath, primitiveAsString(coChildDiff), primitiveAsString(coInFlatAnc),
                                coInFlatAnc.rmTypeName, coFlatAncPath)

                        else ->
                            ctx.addError("VUNK", coChildDiff.rmTypeName, coChildPath, coInFlatAnc.rmTypeName, coFlatAncPath)
                    }

                // process nodes that redefine multiple-occurrence object nodes
                } else if (caChild != null && coAncOcc != null && coAncOcc.isMultiple &&
                    !intersects(caChild.collectiveOccurrencesOf(coInFlatAnc, ctx::rmPropertyObjectMultiplicity), coAncOcc)
                ) {
                    ctx.addError("VSONCOm", coChildPath, caChild.collectiveOccurrencesOf(coInFlatAnc, ctx::rmPropertyObjectMultiplicity).asString(),
                        coFlatAncPath, coAncOcc.asString())

                } else {
                    // deal with any tuples under C_COMPLEX_OBJECTs
                    if (coChildDiff is CComplexObject && coInFlatAnc is CComplexObject) {
                        validateAttributeTuples(ctx, coChildDiff, coChildPath, coInFlatAnc, coFlatAncPath)
                    }

                    // deal with sibling marker on C_OBJECTs that are redefines of nodes in flat parent
                    val siblingOrder = coChildDiff.siblingOrder
                    if (siblingOrder != null && coInFlatAnc.parent?.hasChildWithId(siblingOrder.siblingNodeId) != true) {
                        ctx.addError("VSSM", coChildPath, siblingOrder.siblingNodeId)
                    }
                }
            }
        }
    }

    /**
     * Each attribute tuple of [ccoChild] must conform to its counterpart (same attributes) in
     * [ccoFlat] (VTPNC); a tuple with no counterpart must not include an attribute that is
     * constrained in [ccoFlat] (VTPIN).
     */
    private fun validateAttributeTuples(ctx: AmmValidationContext, ccoChild: CComplexObject, ccoChildPath: String, ccoFlat: CComplexObject, ccoFlatPath: String) {
        if (!ccoFlat.hasAttributeTuples) return
        ccoChild.attributeTuples.forEach { childTuple ->
            if (ccoFlat.hasComparableAttributeTuple(childTuple)) {
                val flatTuple = ccoFlat.comparableAttributeTuple(childTuple)
                if (!childTuple.cConformsTo(flatTuple) { desc, anc -> ctx.refModel.typeConformsTo(desc, anc) }) {
                    ctx.addError("VTPNC", ccoChild.rmTypeName, ccoChildPath, childTuple.signature, ccoFlatPath)
                }
            } else {
                childTuple.filter { ca -> ccoFlat.hasAttribute(ca.rmAttributeName) }.forEach { ca ->
                    ctx.addError("VTPIN", ccoChild.rmTypeName, ccoChildPath, childTuple.signature, ca.rmAttributeName, ccoFlatPath)
                }
            }
        }
    }

    /**
     * True if a conformant path of [node] within the differential archetype is found within the
     * flat parent archetype - i.e. [node] is inherited or redefined from the parent (but not new)
     * and no previous errors were encountered.
     */
    private fun specialisedNodeValidateTest(ctx: AmmValidationContext, node: ArchetypeConstraint): Boolean {
        // if it is a C_ARCHETYPE_ROOT, it is either a slot filler or an external reference. If the
        // former, it is redefining an ARCHETYPE_SLOT node, and needs to be validated; if the latter
        // it is a new node, and will only have been RM-validated. Either way, we need to use the
        // slot path it replaces rather than its literal path, to determine if it has a
        // corresponding node in the flat ancestor.
        if (!ctx.passed) return false

        val flatParent = ctx.flatParent
        val flatDepth = flatParent.specialisationDepth
        var result = false

        // ignore second order constrained object nodes
        if (node is CObject && (node.isRoot || node.parent?.isSecondOrderConstrained != true)) {
            val coChildPath = node.path

            // is it an overlay or new node; if overlay, then check it
            if (Adl2TermCodeTools.specialisationDepthFromCode(node.nodeId) <= flatDepth ||    // node with node_id from previous level OR
                Adl2TermCodeTools.isRedefinedCode(node.nodeId)                               // node id refined (i.e. not new)
            ) {
                // either the path can't in principle exist in the flat ancestor (phantom path) or
                // else it might be possible, but not actually exist. Only if it actually exists is
                // the result True.
                val apa = ArchetypePathAnalyser.make(node.ogPath)
                if (!apa.isPhantomPathAtLevel(flatDepth)) {
                    val flatAncPath = apa.pathAtLevel(flatDepth)
                    result = flatParent.hasObjectPath(flatAncPath)
                    if (result) {
                        val flatAncObj = flatParent.objectAtPath(flatAncPath)
                        if (node.isProhibited) {
                            if (node::class != flatAncObj::class)
                                ctx.addError("VSONPT", coChildPath, node::class.simpleName, flatAncObj::class.simpleName)
                            else if (flatAncObj.nodeId != node.nodeId)
                                ctx.addError("VSONPI", coChildPath, flatAncObj.nodeId)
                        }

                    // FIXME (from the Eiffel original): all C_PRIMITIVE_OBJECTs have code id9999
                    // created by the parser, so they don't obey the proper specialisation level rules
                    } else if (node !is CPrimitiveObject) {
                        // Since we already know above that the node code is either an inherited
                        // code, or else a redefined code, it should have a matching node in flat
                        // ancestor; if it doesn't, it's an error
                        ctx.addError("VSONIN", node.nodeId, node.rmTypeName, coChildPath, flatAncPath)
                    }

                // in this case, check if the node code appears to be a redefine at this level, which would be an error
                } else if (Adl2TermCodeTools.specialisationStatusFromCode(node.nodeId, ctx.archDiffChild.specialisationDepth) == SpecialisationStatus.REDEFINED) {
                    ctx.addError("VSONIN", node.nodeId, node.rmTypeName, coChildPath, "(none)")
                }

            // special checks if it is a non-overlay node...
            } else {
                // if it has a sibling order, check that the sibling order refers to a valid node in the flat ancestor.
                val siblingOrder = node.siblingOrder
                val parentCa = node.parent
                if (siblingOrder != null && parentCa != null) {
                    val caInFlatAnc = flatParent.attributeAtPath(ArchetypePathAnalyser.make(parentCa.ogPath).pathAtLevel(flatDepth))
                    if (!(caInFlatAnc.hasChildWithId(siblingOrder.siblingNodeId) ||
                            caInFlatAnc.hasChildWithId(Adl2TermCodeTools.codeAtLevel(siblingOrder.siblingNodeId, flatDepth)))
                    ) {
                        ctx.addError("VSSM", coChildPath, siblingOrder.siblingNodeId)
                    }
                }

                // if it has occurrences matches {0}, it's an error because this can only make sense for nodes that exist
                if (node.isProhibited) {
                    ctx.addError("VSONPO", coChildPath)
                }
            }

        } else if (node is CAttribute && !node.isSecondOrderConstrained) {
            // consider a C_ATTRIBUTE path to be an overlay path if either it exists in flat
            // ancestor or its C_OBJECT parent path exists in flat ancestor
            val apa = ArchetypePathAnalyser.make(node.ogPath)
            result = !apa.isPhantomPathAtLevel(flatDepth) && flatParent.hasPath(apa.pathAtLevel(flatDepth))
        }
        return result
    }

    /** Validate the definition of the archetype against the reference model. */
    private fun validateReferenceModel(ctx: AmmValidationContext) {
        val invalidTypes = mutableSetOf<String>()
        CIterator(ctx.archDiffChild.definition).doUntilSurface(
            { node, _ -> rmNodeValidate(ctx, node, invalidTypes) },
            { node -> rmNodeValidateTest(ctx, node, invalidTypes) }
        )
    }

    /**
     * RM type of the object owning attribute [ca]: for a path-compressed (differential path)
     * attribute in a specialised archetype, the type of the object at that path in the flat
     * parent; otherwise the type of the attribute's own parent object (which can be a generic
     * type like `DV_INTERVAL<DV_QUANTITY>`).
     */
    private fun attrRmTypeInFlatAnc(ctx: AmmValidationContext, ca: CAttribute): String {
        val diffPath = ca.differentialPath
        return if (diffPath != null && ctx.isSpecialised) {
            val apa = ArchetypePathAnalyser.makeFromString(diffPath)
            ctx.flatParent.objectAtPath(apa.pathAtLevel(ctx.flatParent.specialisationDepth)).rmTypeName
        } else {
            requireNotNull(ca.parent) { "attribute ${ca.path} has no parent object" }.rmTypeName
        }
    }

    /** True if [aTypeName] has a property [aPropName], treating an unknown type as having none. */
    private fun rmHasProperty(ctx: AmmValidationContext, aTypeName: String, aPropName: String): Boolean =
        ctx.refModel.hasTypeClassDefinition(aTypeName) && ctx.refModel.hasProperty(aTypeName, aPropName)

    /** Validate [node] against the reference model. */
    private fun rmNodeValidate(ctx: AmmValidationContext, node: ArchetypeConstraint, invalidTypes: MutableSet<String>) {
        val refModel = ctx.refModel

        if (node is CObject) {
            // check if this object is a valid type of its owning attribute
            val parentCa = node.parent ?: return
            val attrRmType = attrRmTypeInFlatAnc(ctx, parentCa)
            if (attrRmType in invalidTypes) return

            var vcormtFail = false
            var rmAttrType: String = ""
            if (rmHasProperty(ctx, attrRmType, parentCa.rmAttributeName)) {
                rmAttrType = refModel.effectivePropertyType(attrRmType, parentCa.rmAttributeName)
                val conformant = refModel.msConformantPropertyType(attrRmType,
                    parentCa.rmAttributeName, node.rmTypeName)

                // check for exact conformance; if not, check for various kinds of exceptions on C_PRIMITIVE_OBJECTs
                if (!conformant) {
                    if (node is CPrimitiveObject) {
                        when {
                            // check for type equivalence, which occurs with primitive types, e.g. the
                            // AMM 'Real' type will match RM 'Real', 'Real32', 'Real64', and 'Double'
                            // types if these equivalences are encoded into the AMM profile. If one is
                            // found, that type is written into the C_PRIMITIVE_OBJECT.rmTypeName
                            ctx.hasRmAmmTypeMapping(rmAttrType, node) ->
                                node.rmTypeName = rmAttrType

                            // check if the property type is an enumeration and if the archetype node
                            // rmTypeName is a compatible primitive type
                            refModel.hasClassDefinition(rmAttrType) && refModel.isEnumeratedType(rmAttrType) ->
                                validateEnumeratedNode(ctx, node, parentCa, attrRmType, rmAttrType)

                            // check for type substitutions e.g. ISO8601_DATE appears in the archetype
                            // but the RM has a String field (possibly within some other kind of DATE class)
                            ctx.hasTypeSubstitution(node.rmTypeName, rmAttrType) ->
                                node.rmTypeName = rmAttrType

                            else -> vcormtFail = true
                        }
                    } else
                        vcormtFail = true
                }
            } else {
                //
                // TODO: in the near future, we will remove 'computed property' checking
                //
                val computedProperty = (refModel.computedPropertyDefinition(attrRmType, parentCa.rmAttributeName))
                if (computedProperty != null) {
                    rmAttrType = computedProperty.bmmType.effectiveType.typeName
                    val conformant =
                        refModel.hasTypeClassDefinition(node.rmTypeName) && refModel.typeConformsTo(
                            node.rmTypeName,
                            rmAttrType
                        )
                    if (!conformant)
                        vcormtFail = true
                } else
                    ctx.addError("VCARM", parentCa.rmAttributeName, node.path, attrRmType)
            }
            if (vcormtFail) {
                ctx.addError(
                    "VCORMT",
                    node.rmTypeName,
                    node.path,
                    rmAttrType,
                    attrRmType,
                    parentCa.rmAttributeName
                )
                invalidTypes.add(node.rmTypeName)
            }

        } else if (node is CAttribute) {
            val attrRmType = attrRmTypeInFlatAnc(ctx, node)
            if (!rmHasProperty(ctx, attrRmType, node.rmAttributeName)) {
                //
                // TODO: remove computed property checking in the near future
                //
                if (refModel.computedPropertyDefinition(attrRmType, node.rmAttributeName) != null)
                    // flag if this is a computed property constraint (i.e. a constraint on a function from the RM)
                    ctx.addWarning("WCARMC", node.rmAttributeName, node.path, attrRmType)
                else
                    ctx.addError("VCARM", node.rmAttributeName, node.path, attrRmType)

            } else {
                val rmPropDef = refModel.propertyDefinition(attrRmType, node.rmAttributeName)
                val caExistence = node.existence
                if (caExistence != null) {
                    val caEx = AmmValidationContext.toBmmInterval(caExistence)
                    if (!rmPropDef.existence.contains(caEx)) {
                        if (!ctx.isSpecialised && rmPropDef.existence == caEx) {
                            ctx.addWarning("WCAEX", node.rmAttributeName, node.path, caExistence.asString())
                            if (!AmmValidationContext.VALIDATION_STRICT)
                                node.removeExistence()
                        } else
                            ctx.addError("VCAEX", node.rmAttributeName, node.path, caExistence.asString(), rmPropDef.existence.asString())
                    }
                }

                if (node.isMultiple) {
                    // RM also has container property here
                    val caCard = node.cardinality
                    if (caCard != null) {
                        if (rmPropDef is BmmContainerProperty) {
                            val rmCard = rmPropDef.objectMultiplicity
                            val caCardInterval = AmmValidationContext.toBmmInterval(caCard.interval)
                            if (!rmCard.contains(caCardInterval)) {
                                if (rmCard == caCardInterval) {
                                    if (AmmValidationContext.VALIDATION_STRICT)
                                        ctx.addError("VCACA", node.rmAttributeName, node.path, caCard.interval.asString(), rmCard.asString())
                                    else {
                                        ctx.addWarning("WCACA", node.rmAttributeName, node.path, caCard.interval.asString())
                                        node.removeCardinality()
                                    }
                                } else
                                    ctx.addError("VCACA", node.rmAttributeName, node.path, caCard.interval.asString(), rmCard.asString())
                            }
                        } else
                            // archetype has multiple attribute but RM does not
                            ctx.addError("VCAMm", node.path, caCard.asString())
                    }

                // archetype attribute is single-valued, but RM has a container attribute
                } else if (rmPropDef is BmmContainerProperty)
                    ctx.addError("VCAMs", node.path, rmPropDef.objectMultiplicity.asString())
            }
        }
    }

    /**
     * Validate primitive [cpo], under [parentCa] (of RM type [attrRmType]), against the
     * enumeration type [rmAttrType] of the corresponding RM property.
     */
    private fun validateEnumeratedNode(ctx: AmmValidationContext, cpo: CPrimitiveObject, parentCa: CAttribute, attrRmType: String, rmAttrType: String) {
        val bmmEnum = ctx.refModel.enumerationDefinition(rmAttrType)

        // if the enumerated type was parsed in short form of a primitive (i.e. no class name) then
        // its type in the C_PRIMITIVE_OBJECT will just be Integer or String. This can be reset
        // from the RM.
        if (bmmEnum.underlyingTypeName.equals(cpo.rmTypeName, ignoreCase = true)) {
            when {
                cpo is CInteger && bmmEnum is BmmEnumerationInteger -> {
                    cpo.rmTypeName = rmAttrType
                    val invalidValue = cpo.intervals.filter { it -> it.isPoint }.mapNotNull { it -> it.lower }
                        .firstOrNull { it -> it !in bmmEnum.itemValueLiterals }
                    if (invalidValue != null)
                        ctx.addError("VCORMENV", cpo.rmTypeName, cpo.path, rmAttrType, attrRmType, parentCa.rmAttributeName, invalidValue)
                }

                cpo is CString && bmmEnum is BmmEnumerationString -> {
                    cpo.rmTypeName = rmAttrType
                    val invalidValue = cpo.values.firstOrNull { it -> it !in bmmEnum.itemValueLiterals }
                    if (invalidValue != null)
                        ctx.addError("VCORMENV", cpo.rmTypeName, cpo.path, rmAttrType, attrRmType, parentCa.rmAttributeName, invalidValue)
                }

                // error - unsupported subtype of BMM_ENUMERATION
                else ->
                    ctx.addError("VCORMEN", cpo.rmTypeName, cpo.path, rmAttrType, attrRmType, parentCa.rmAttributeName)
            }

        // otherwise the enum was parsed in regular form, and its type name was included; here we
        // check that the type name matches that in the RM.
        } else if (!rmAttrType.equals(cpo.rmTypeName, ignoreCase = true))
            ctx.addError("VCORMENU", cpo.rmTypeName, cpo.path, rmAttrType, attrRmType, parentCa.rmAttributeName)
    }

    /** True if [node] is a C_OBJECT whose class is known in the RM (or substitutable), or is a C_ATTRIBUTE. */
    private fun rmNodeValidateTest(ctx: AmmValidationContext, node: ArchetypeConstraint, invalidTypes: MutableSet<String>): Boolean {
        if (node is CObject && !ctx.refModel.hasClassDefinition(node.rmTypeName) &&
            node.rmTypeName !in invalidTypes && !ctx.hasAnyTypeSubstitution(node.rmTypeName) &&
            !(node is CPrimitiveObject && node.rmTypeName == AmmDefinitions.PRIMITIVE_AOM_CONSTRAINED_TYPES[node::class.simpleName])
        ) {
            ctx.addError("VCORM", node.rmTypeName, node.path)
            invalidTypes.add(node.rmTypeName)
            return false
        }
        return true
    }

    /** True if [a] and [b] overlap. */
    private fun intersects(a: MultiplicityInterval, b: MultiplicityInterval): Boolean =
        (a.upperUnbounded || b.lower <= a.upper) && (b.upperUnbounded || a.lower <= b.upper)

    private fun primitiveAsString(cpo: CPrimitiveObject): String = when (cpo) {
        is COrdered<*> -> cpo.asString()
        is CString -> cpo.asString()
        is CTerminologyCode -> cpo.asString()
        else -> cpo.rmTypeName
    }
}
