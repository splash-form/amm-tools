package org.splashform.amm2Comparator

import org.splashform.amm2Validator.AmmValidationContext
import org.splashform.aom2.common.AdlMessages
import org.splashform.aom2.model.archetype.MultiplicityInterval
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CAttributeTuple
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CComplexObjectProxy
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.constraint.Cardinality
import org.splashform.aom2.model.constraint.SpecialisationStatus
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.bmmModel.metaModel.feature.BmmContainerProperty
import org.splashform.bmmModel.metaModel.model.BmmModel

/**
 * Removes from the definition of a copy of a flat specialised archetype, being made into its
 * differential form, everything that is the same as in the flat parent, leaving what the child
 * adds or redefines, and the objects and attributes on the way to them; and marks the nodes
 * left as [SpecialisationStatus.ADDED] (not in the parent), [SpecialisationStatus.REDEFINED]
 * (constraining more than their counterparts in the parent), or [SpecialisationStatus.INHERITED]
 * (only on the way to such nodes, which [ArchetypeComparator] compresses into differential
 * paths where it can).
 *
 * Converted from Archie's `ConstraintDifferentiator`, working down from the root: the
 * occurrences, existence and cardinality that are the same as the parent's (or, where the parent
 * has none, as the reference model's) are removed; then a tuple the same as the parent's; then
 * an attribute or object left with nothing of its own. Differences from Archie, which removed
 * them: an object is kept if its AOM class or RM type differs from that of its counterpart, or
 * (a slot) its includes or excludes do, or (a proxy) its target does; and a primitive object
 * is compared by its constraint as written ([CPrimitiveObject.asString]), its assumed value
 * included.
 *
 * In [adl14Mode], an object of the parent that the child neither has nor redefines, or an
 * attribute of the parent the child doesn't have, is an error (in [errors]) rather than a
 * prohibition to add: the child is a fork of the parent, not a specialisation made with it.
 *
 * The objects of the parent in [expandedProxies] are expansions of use_nodes (proxies) that the
 * child redefines by objects: those objects are kept, so that the flattener expands the
 * use_nodes again. An object replacing another of a different AOM class (e.g. a use_node
 * replacing an object) keeps its occurrences, since the flattener replaces the other object.
 */
class DefinitionDifferentiator(refModel: BmmModel, parentDepth: Int, adl14Mode: Boolean, expandedProxies: List<CObject>) {

    // ---- Access ----

    private val refModel: BmmModel = refModel

    /** Specialisation depth of the flat parent. */
    private val parentDepth: Int = parentDepth

    /** True if the flat child is an ADL 1.4 fork of its parent, in which nothing of the parent may be missing. */
    private val adl14Mode: Boolean = adl14Mode

    /** The objects of the parent expanded from use_nodes that the child redefines by objects. */
    private val expandedProxies: Set<CObject> = java.util.Collections.newSetFromMap<CObject>(java.util.IdentityHashMap()).also { it -> it.addAll(expandedProxies) }

    /** The errors found (in [adl14Mode]), as messages. */
    val errors: List<String>
        get() = errorList

    /**
     * The objects whose only change is their node id, replacing (not cloning) the object of the
     * parent they redefine, at the depth of the child: they can be passed through in a
     * differential path, which renames the parent's object when flattened (`/items[id2.1]/value`).
     */
    val renamingObjects: Set<CObject>
        get() = renamingObjectSet

    // ---- Commands ----

    /** Differentiate the definition [root] (of the copy of the flat child) against [parentRoot], that of the flat parent. */
    fun differentiate(root: CComplexObject, parentRoot: CComplexObject) {
        differentiateObject(root, parentRoot)
        removeSameOccurrences(root, parentRoot)
        root.specialisationStatus = SpecialisationStatus.REDEFINED
    }

    /**
     * Make the redefinitions left in the attributes (after path compression, which takes renaming
     * redefinitions out of them) flatten to the objects of the child, given how the flattener
     * treats a redefinition of an object of the parent: it clones the object, keeping it, unless
     * the object's occurrences, or the aggregate of those of its redefinitions, are at most one,
     * when it replaces it. So, for an object the child replaces, a prohibition is added if the
     * flattener would clone it; for an object the child keeps beside its redefinitions, if the
     * flattener would replace it, the object (or an empty one with its id, cloning it again) is
     * put after them.
     */
    fun completeRedefinitions() {
        redefinedObjects.forEach { (attr, parentObj, isKept) ->
            val isCloned = !(parentObj.effectiveOccurrences(::rmPropertyObjectMultiplicity).upper == 1 ||
                attr.aggregateOccurrencesUpperIsOne(parentObj.nodeId, ::rmPropertyObjectMultiplicity))
            if (attr.children.any { it -> isRedefinitionOf(it.nodeId, parentObj.nodeId) && it.nodeId !in parentIds(parentObj) })
                when {
                    !isKept && isCloned -> addProhibition(attr, parentObj)
                    isKept && !isCloned -> {
                        val obj = attr.children.firstOrNull { it -> it.nodeId == parentObj.nodeId }
                        if (obj != null) {
                            attr.removeChild(obj)
                            attr.putChild(obj)
                        } else
                            attr.putChild(emptyCopy(parentObj).also { it -> it.specialisationStatus = SpecialisationStatus.INHERITED })
                    }
                }
        }
    }

    // ---- Implementation ----

    private val renamingObjectSet: MutableSet<CObject> = java.util.Collections.newSetFromMap(java.util.IdentityHashMap())

    private val errorList: MutableList<String> = mutableListOf()

    /**
     * The objects of the parent redefined by objects of the child, with the attribute of the
     * child that has them, and whether the child keeps them too.
     */
    private val redefinedObjects: MutableList<Triple<CAttribute, CObject, Boolean>> = mutableListOf()

    /** The node ids of the objects of the attribute of [parentObj] in the parent. */
    private fun parentIds(parentObj: CObject): Set<String> = parentObj.parent?.children?.map { it -> it.nodeId }?.toSet() ?: emptySet()

    /** Differentiate the attributes and tuples of [obj] against [parentObj], its counterpart in the parent, if any. */
    private fun differentiateObject(obj: CObject, parentObj: CObject?) {
        if (obj !is CComplexObject)
            return
        val parentCco = parentObj as? CComplexObject
        if (adl14Mode && parentCco != null)
            checkAttributesPresent(obj, parentCco)
        removeSameTuples(obj, parentCco)
        // a default value the same as the parent's
        if (parentCco != null && obj.defaultObject?.let { it -> defaultText(it) } == parentCco.defaultObject?.let { it -> defaultText(it) })
            obj.defaultObject = null

        // attributes in tuples are kept or removed with their tuples
        obj.attributes.filter { it -> it.socParent == null }.forEach { attr ->
            val parentAttr = parentCco?.attributes?.firstOrNull { it -> it.rmAttributeName == attr.rmAttributeName && !it.hasDifferentialPath }
            differentiateChildren(attr, parentAttr)
            removeSameExistenceAndCardinality(obj, attr, parentAttr)
            attr.specialisationStatus = when {
                parentAttr == null -> SpecialisationStatus.ADDED
                attr.existence != null || attr.cardinality != null || attr.constraintStatus != null -> SpecialisationStatus.REDEFINED
                else -> SpecialisationStatus.INHERITED
            }
            if (parentAttr != null && !attr.hasChildren && attr.existence == null && attr.cardinality == null && attr.constraintStatus == null)
                obj.removeAttribute(attr)
        }
    }

    /**
     * Differentiate the objects of [attr] against those of [parentAttr], removing those that
     * are the same; and add a prohibition (`occurrences matches {0}`) of each object of the
     * parent not in [attr], unless redefined there; recording the objects of the parent
     * redefined in [attr], for [completeRedefinitions].
     */
    private fun differentiateChildren(attr: CAttribute, parentAttr: CAttribute?) {
        val childIds = attr.children.map { it -> it.nodeId }.toSet()
        val parentIds = parentAttr?.children?.map { it -> it.nodeId }?.toSet() ?: emptySet()
        // the objects of a prohibited attribute are removed with it
        parentAttr?.children?.filter { it -> it !is CPrimitiveObject && !attr.isProhibited }?.forEach { parentObj ->
            // redefinitions made by the child, not those of the parent
            val redefinitions = attr.children.filter { it -> isRedefinitionOf(it.nodeId, parentObj.nodeId) && it.nodeId !in parentIds }
            val isKept = parentObj.nodeId in childIds
            when {
                !isKept && redefinitions.isEmpty() ->
                    if (adl14Mode)
                        errorList.add(AdlMessages.message("compare_e1", parentObj.path))
                    else
                        addProhibition(attr, parentObj)
                redefinitions.isNotEmpty() -> {
                    redefinedObjects.add(Triple(attr, parentObj, isKept))
                    if (!isKept)
                        redefinitions.singleOrNull()?.takeIf { it -> Adl2TermCodeTools.specialisationDepthFromCode(it.nodeId) == parentDepth + 1 }
                            ?.let { it -> renamingCandidates.add(it) }
                }
            }
        }

        // once an object has a sibling order, all those after it are kept, so as to be placed by it
        var isAnchored = false
        attr.children.toList().forEach { child ->
            isAnchored = isAnchored || child.siblingOrder != null
            val parentChild = parentAttr?.let { it -> counterpart(child, it) }
            differentiateObject(child, parentChild)
            if (parentChild != null)
                removeSameOccurrences(child, parentChild)
            val isChanged = parentChild == null || isRedefinition(child, parentChild)
            child.specialisationStatus = when {
                parentChild == null -> SpecialisationStatus.ADDED
                isChanged -> SpecialisationStatus.REDEFINED
                else -> SpecialisationStatus.INHERITED
            }
            if (parentChild != null && child in renamingCandidates && isRenaming(child, parentChild))
                renamingObjectSet.add(child)
            if (!isAnchored && !isChanged && !(child is CComplexObject && (child.hasAttributes || child.hasDefaultObject)) && child.siblingOrder == null)
                attr.removeChild(child)
        }
    }

    /**
     * Report each attribute of [parentObj] (not one with a differential path) that [obj], its
     * counterpart in the child, doesn't have; unless one of them is a proxy (`use_node`) or an
     * archetype root, which have no attributes of their own.
     */
    private fun checkAttributesPresent(obj: CComplexObject, parentObj: CComplexObject) {
        if (obj is CComplexObjectProxy || parentObj is CComplexObjectProxy || obj is CArchetypeRoot || parentObj is CArchetypeRoot)
            return
        parentObj.attributes.filter { it -> !it.hasDifferentialPath }.forEach { parentAttr ->
            if (obj.attributes.none { it -> it.rmAttributeName == parentAttr.rmAttributeName })
                errorList.add(AdlMessages.message("compare_e2", parentAttr.path))
        }
    }

    /**
     * The object of [parentAttr] that [child] specialises, if any: for a primitive object, the
     * one of the same class and RM type; else the one with the node id of [child] at the depth of
     * the parent.
     */
    private fun counterpart(child: CObject, parentAttr: CAttribute): CObject? =
        if (child is CPrimitiveObject)
            parentAttr.children.firstOrNull { it -> it::class == child::class && it.rmTypeName == child.rmTypeName }
        else if (Adl2TermCodeTools.isValidCode(child.nodeId) && Adl2TermCodeTools.codeExistsAtLevel(child.nodeId, parentDepth)) {
            val parentId = Adl2TermCodeTools.codeAtLevel(child.nodeId, parentDepth)
            parentAttr.children.firstOrNull { it -> it.nodeId == parentId && it !is CPrimitiveObject }
        } else
            null

    /**
     * True if [child] constrains more than [parentChild] on its own (not counting its
     * attributes): its occurrences (if left), node id, AOM class, RM type, slot assertions,
     * archetype reference, proxy target or primitive constraint differ.
     */
    private fun isRedefinition(child: CObject, parentChild: CObject): Boolean =
        child.occurrences != null || child.nodeId != parentChild.nodeId || child::class != parentChild::class || parentChild in expandedProxies ||
            // its default value, if not the same as the parent's (then removed)
            (child as? CComplexObject)?.hasDefaultObject == true ||
            !child.rmTypeName.equals(parentChild.rmTypeName, ignoreCase = true) ||
            when (child) {
                is CPrimitiveObject -> child.asString() != (parentChild as CPrimitiveObject).asString()
                is ArchetypeSlot -> (parentChild as ArchetypeSlot).let { it ->
                    child.isClosed != it.isClosed || assertions(child.includes) != assertions(it.includes) ||
                        assertions(child.excludes) != assertions(it.excludes)
                }
                is CArchetypeRoot -> child.archetypeRef != (parentChild as CArchetypeRoot).archetypeRef
                is CComplexObjectProxy -> child.targetPath != (parentChild as CComplexObjectProxy).targetPath
                else -> false
            }

    /** The text of the default value [obj] (`.default matches {...}`), to compare it: its attributes and values, in order. */
    private fun defaultText(obj: CComplexObject): String =
        obj.rmTypeName + obj.attributes.joinToString(",", "{", "}") { attr ->
            attr.rmAttributeName + ":" + when (val value = attr.children.singleOrNull()) {
                is CPrimitiveObject -> value.asString()
                is CComplexObject -> defaultText(value)
                else -> ""
            }
        }

    /** True if the only change of [child] with respect to [parentChild] is its node id. */
    private fun isRenaming(child: CObject, parentChild: CObject): Boolean =
        child.nodeId != parentChild.nodeId && child.occurrences == null && child.siblingOrder == null &&
            child::class == CComplexObject::class && parentChild::class == CComplexObject::class &&
            child.rmTypeName.equals(parentChild.rmTypeName, ignoreCase = true) && parentChild !in expandedProxies

    private val renamingCandidates: MutableSet<CObject> = java.util.Collections.newSetFromMap(java.util.IdentityHashMap())

    /** True if [code] is a redefinition (at whatever depth) of [parentCode], e.g. `id4.1` of `id4`. */
    private fun isRedefinitionOf(code: String, parentCode: String): Boolean =
        code != parentCode && Adl2TermCodeTools.isValidCode(code) && Adl2TermCodeTools.codesConformant(code, parentCode)

    /** Add to [attr] the prohibition of [parentObj], an object of the parent: an empty object of its class, with its id, of occurrences 0. */
    private fun addProhibition(attr: CAttribute, parentObj: CObject) {
        val prohibition = when (parentObj) {
            is ArchetypeSlot -> ArchetypeSlot(parentObj.rmTypeName, parentObj.nodeId)
            else -> emptyCopy(parentObj)
        }
        attr.putChild(prohibition)
        prohibition.setOccurrences(MultiplicityInterval.makeProhibited())
        prohibition.specialisationStatus = SpecialisationStatus.REDEFINED
    }

    /** An object with the class, RM type and id of [obj], with no constraints (a copy of it, if not a plain complex object). */
    private fun emptyCopy(obj: CObject): CObject =
        when {
            obj::class == CComplexObject::class -> CComplexObject(obj.rmTypeName, obj.nodeId)
            obj is CArchetypeRoot -> CArchetypeRoot(obj.rmTypeName, obj.nodeId, obj.archetypeRef)
            else -> obj.deepCopy().also { it -> it.removeOccurrences() }
        }

    private fun rmPropertyObjectMultiplicity(typeName: String, propPath: String): MultiplicityInterval =
        AmmValidationContext.toAmmInterval(refModel.propertyObjectMultiplicity(typeName, propPath))

    private fun assertions(list: List<org.splashform.aom2.model.archetype.Assertion>): List<String> = list.map { it -> it.asString() }

    private fun removeSameOccurrences(obj: CObject, parentObj: CObject) {
        if (obj.occurrences != null && obj.occurrences == parentObj.occurrences && obj::class == parentObj::class)
            obj.removeOccurrences()
    }

    /**
     * Remove the existence and cardinality of [attr] (of [obj]) that are the same as those of
     * [parentAttr]; or, if it has none, as the reference model's (which the flattener would
     * then not change).
     */
    private fun removeSameExistenceAndCardinality(obj: CComplexObject, attr: CAttribute, parentAttr: CAttribute?) {
        val parentExistence = parentAttr?.existence
        val parentCardinality = parentAttr?.cardinality
        when {
            attr.existence == null -> {}
            parentExistence != null -> if (attr.existence == parentExistence) attr.existence = null
            attr.existence == rmExistence(obj.rmTypeName, attr.rmAttributeName) -> attr.existence = null
        }
        when {
            attr.cardinality == null -> {}
            parentCardinality != null -> if (attr.cardinality == parentCardinality) attr.cardinality = null
            attr.cardinality == rmCardinality(obj.rmTypeName, attr.rmAttributeName) -> attr.cardinality = null
        }
        // the constraint strength, if the same as the parent's (inherited)
        if (attr.constraintStatus == parentAttr?.constraintStatus)
            attr.constraintStatus = null
    }

    /** The existence of the property [propName] of [typeName] in the reference model; null if it has no such property. */
    private fun rmExistence(typeName: String, propName: String): MultiplicityInterval? =
        if (refModel.hasTypeClassDefinition(typeName) && refModel.hasFlatProperty(typeName, propName))
            AmmValidationContext.toAmmInterval(refModel.propertyDefinition(typeName, propName).existence)
        else
            null

    /** The cardinality of the container property [propName] of [typeName] in the reference model; null if none. */
    private fun rmCardinality(typeName: String, propName: String): Cardinality? =
        if (refModel.hasTypeClassDefinition(typeName) && refModel.hasFlatProperty(typeName, propName))
            (refModel.propertyDefinition(typeName, propName) as? BmmContainerProperty)?.let { it ->
                Cardinality(AmmValidationContext.toAmmInterval(it.objectMultiplicity))
            }
        else
            null

    /** Remove the tuples of [obj] that are the same as their counterparts in [parentObj], with their attributes. */
    private fun removeSameTuples(obj: CComplexObject, parentObj: CComplexObject?) {
        if (parentObj == null)
            return
        obj.attributeTuples.toList().forEach { tuple ->
            val parentTuple = parentObj.attributeTuples.firstOrNull { it -> it.isComparableTo(tuple) }
            if (parentTuple != null && tupleRows(tuple) == tupleRows(parentTuple)) {
                obj.attributeTuples.remove(tuple)
                tuple.members.forEach { it -> obj.removeAttribute(it) }
            }
        }
    }

    /** The rows of [tuple], as the classes and constraints of their members. */
    private fun tupleRows(tuple: CAttributeTuple): List<List<String>> =
        tuple.tuples.map { row -> row.members.map { it -> "${it::class.simpleName}:${it.asString()}" } }
}
