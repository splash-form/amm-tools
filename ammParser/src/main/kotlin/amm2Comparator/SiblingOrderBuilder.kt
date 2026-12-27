package org.splashform.amm2Comparator

import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.constraint.SiblingOrder
import org.splashform.aom2.model.constraint.SpecialisationStatus
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.bmmModel.metaModel.feature.BmmContainerProperty
import org.splashform.bmmModel.metaModel.model.BmmModel

/**
 * Adds sibling order markers (`after [idN]`, `before [idN]`) to the objects of the multiple,
 * ordered attributes (by the reference model) of a copy of a flat specialised archetype, being
 * made into its differential form, wherever the order of its objects differs from that in the
 * flat parent; the objects with a marker are moved to the end of their attribute, after the
 * inherited objects (which are later removed), as the flattener expects. Done before inherited
 * objects are removed, while all of them are still there.
 *
 * Converted from Archie's `LCSOrderingDiff`: the order is found from a longest common
 * subsequence of the node ids of the attribute in the flat parent and in the child (in which a
 * redefined id, e.g. `id4.1`, stands for the id it redefines, `id4`, if that is not also there);
 * an object not in the common subsequence is given the marker `after` the nearest preceding
 * object that is, else `before` the first object of the common subsequence; objects redefining
 * the same parent object, following each other, share the marker of the first of them.
 * Differences from Archie: a last `after` marker is kept even if it is after the last object of
 * the parent (the flattener places an object without a marker after the object before it in
 * the differential, not at the end); the multiplicity and ordering of an attribute come from the BMM
 * (the container type of the property: `List` and `Array` are ordered); and the objects are
 * those of the copy being made differential itself, which is the same as the flat child until
 * markers are added.
 */
class SiblingOrderBuilder(refModel: BmmModel, childDepth: Int) {

    // ---- Access ----

    private val refModel: BmmModel = refModel

    /** Specialisation depth of the child archetype. */
    private val childDepth: Int = childDepth

    // ---- Commands ----

    /** Add sibling orders to the objects under [child] (in the copy of the flat child), with respect to [parent], its counterpart in the flat parent. */
    fun addSiblingOrders(child: CComplexObject, parent: CComplexObject) {
        child.attributes.forEach { childAttr ->
            val parentAttr = parent.attributes.firstOrNull { it -> it.rmAttributeName == childAttr.rmAttributeName && !it.hasDifferentialPath }
            if (parentAttr != null && parentAttr.hasChildren) {
                // descend first, into the objects that have a counterpart in the parent
                childAttr.children.filterIsInstance<CComplexObject>().forEach { childObj ->
                    (matchingObject(childObj.nodeId, parentAttr.children) as? CComplexObject)?.let { it -> addSiblingOrders(childObj, it) }
                }
                if (childAttr.children.size > 1 && isOrderedContainer(parent.rmTypeName, parentAttr.rmAttributeName))
                    applySiblingOrders(siblingOrders(parentAttr, childAttr), childAttr)
            }
        }
    }

    // ---- Implementation ----

    /** True if the property [propName] of [typeName] is a container that is ordered, in the reference model. */
    private fun isOrderedContainer(typeName: String, propName: String): Boolean =
        refModel.hasTypeClassDefinition(typeName) && refModel.hasFlatProperty(typeName, propName) &&
            (refModel.propertyDefinition(typeName, propName) as? BmmContainerProperty)?.containerBmmType?.containerClass?.name in ORDERED_CONTAINERS

    /**
     * The node id of the object of [parentAttr] that a sibling order marker placing an object
     * after or before the child's object [nodeId] refers to: that object if it is inherited, else
     * the one it redefines (e.g. `id19` for `id19.1`, which may be expressed only in a compressed
     * path in the differential, not as a sibling).
     */
    private fun parentAnchor(nodeId: String, parentAttr: CAttribute): String =
        matchingObject(nodeId, parentAttr.children)?.nodeId ?: nodeId

    /** The object of [objects] with [nodeId], or else one that [nodeId] redefines. */
    private fun matchingObject(nodeId: String, objects: List<CObject>): CObject? =
        objects.firstOrNull { it -> it.nodeId == nodeId } ?: objects.firstOrNull { it -> isRedefinitionOf(nodeId, it.nodeId) }

    /** True if [code] is a redefinition (at whatever depth) of [parentCode], e.g. `id4.1` of `id4`. */
    private fun isRedefinitionOf(code: String, parentCode: String): Boolean =
        code != parentCode && Adl2TermCodeTools.codesConformant(code, parentCode)

    /**
     * The sibling orders needed for the objects of [childAttr] to have their order with respect
     * to the objects of [parentAttr], each with the objects (in order) placed by it.
     */
    private fun siblingOrders(parentAttr: CAttribute, childAttr: CAttribute): LinkedHashMap<SiblingOrder, MutableList<CObject>> {
        val result = linkedMapOf<SiblingOrder, MutableList<CObject>>()
        val objects = childAttr.children.filter { it -> it !is CPrimitiveObject }
        val childIds = objects.map { it -> it.nodeId }
        val lcs = NodeIdLcs(parentAttr.children.map { it -> it.nodeId }, childIds, childDepth)
        if (lcs.sequence.isEmpty())
            return result

        childIds.forEachIndexed { i, nodeId ->
            if (!lcs.contains(nodeId)) {
                val obj = objects[i]
                when {
                    // after objects redefining the same parent object: its marker, if any
                    followsSameRedefinedObject(childIds, i) ->
                        findOrder(result, firstOfRun(childIds, i))?.let { it -> addToOrder(result, it, obj) }

                    // after the nearest preceding object in the common subsequence
                    (i - 1 downTo 0).any { j -> lcs.contains(childIds[j]) } -> {
                        val previous = (i - 1 downTo 0).first { j -> lcs.contains(childIds[j]) }
                        addToOrder(result, SiblingOrder.makeAfter(parentAnchor(childIds[previous], parentAttr)), obj)
                    }

                    else -> addToOrder(result, SiblingOrder.makeBefore(parentAnchor(lcs.sequence.first(), parentAttr)), obj)
                }
            }
        }
        return result
    }

    /**
     * True if the object at [i] in [childIds] is a redefinition at the child's depth, and the
     * objects just before it redefine the same parent object (Archie's `id3`, `id3.1`, `id3.2`).
     */
    private fun followsSameRedefinedObject(childIds: List<String>, i: Int): Boolean =
        i > 0 && isSameRedefinedObject(childIds[i - 1], childIds[i])

    /** True if [nodeId], defined at the child's depth, redefines the same parent-level object as [otherId]. */
    private fun isSameRedefinedObject(otherId: String, nodeId: String): Boolean {
        val parentDepth = childDepth - 1
        return parentDepth >= 0 && Adl2TermCodeTools.specialisationDepthFromCode(nodeId) == childDepth &&
            Adl2TermCodeTools.codeExistsAtLevel(nodeId, parentDepth) && Adl2TermCodeTools.codeExistsAtLevel(otherId, parentDepth) &&
            Adl2TermCodeTools.codeAtLevel(otherId, parentDepth) == Adl2TermCodeTools.codeAtLevel(nodeId, parentDepth)
    }

    /** The first id of the run of ids before [i] in [childIds] redefining the same parent object as the id at [i]. */
    private fun firstOfRun(childIds: List<String>, i: Int): String {
        var j = i - 1
        while (j > 0 && isSameRedefinedObject(childIds[j - 1], childIds[i]))
            j--
        return childIds[j]
    }

    /** The order in [orders] placing the object with [nodeId]; null if none. */
    private fun findOrder(orders: Map<SiblingOrder, List<CObject>>, nodeId: String): SiblingOrder? =
        orders.entries.firstOrNull { (_, objects) -> objects.any { it -> it.nodeId == nodeId } }?.key

    /**
     * Add [obj] to the objects placed by [order]; or, if a new order would be after or before an
     * object already placed by another order, to those of that order (just after them).
     */
    private fun addToOrder(orders: LinkedHashMap<SiblingOrder, MutableList<CObject>>, order: SiblingOrder, obj: CObject) {
        val objects = orders[order] ?: findOrder(orders, order.siblingNodeId)?.let { it -> orders.getValue(it) }
        if (objects != null)
            objects.add(obj)
        else
            orders[order] = mutableListOf(obj)
    }

    /** Set each order of [orders] on the first of its objects, and move them to the end of [childAttr], in order. */
    private fun applySiblingOrders(orders: Map<SiblingOrder, List<CObject>>, childAttr: CAttribute) {
        orders.forEach { (order, objects) ->
            objects.first().siblingOrder = order
            objects.forEach { it ->
                childAttr.removeChild(it)
                childAttr.putChild(it)
            }
        }
    }

    companion object {
        /** The container classes whose items are ordered. */
        private val ORDERED_CONTAINERS: Set<String> = setOf("List", "Array")
    }
}

/**
 * A longest common subsequence of the node ids [parentIds] of the objects of an attribute in a
 * flat parent, and [childIds], those in its flat child, at depth [childDepth]; in which a node id
 * redefined at that depth stands for the id it redefines, if that is not also in [childIds]
 * (`id4` replaced by `id4.1`). Converted from Archie's `NodeIdLCS`.
 */
class NodeIdLcs(parentIds: List<String>, childIds: List<String>, childDepth: Int) {

    // ---- Access ----

    /** The ids of the child standing for ids of the parent. */
    private val replacements: Map<String, String> =
        childIds.filter { it ->
            Adl2TermCodeTools.isValidCode(it) && Adl2TermCodeTools.specialisationStatusFromCode(it, childDepth) == SpecialisationStatus.REDEFINED
        }.associateWith { it -> Adl2TermCodeTools.codeAtLevel(it, childDepth - 1) }.filterValues { it -> it !in childIds }

    /** The common subsequence, as ids of the parent. */
    val sequence: List<String> = longestCommonSubsequence(parentIds, childIds)

    /** True if the child id [childId] is (or stands for an id) in the common subsequence. */
    fun contains(childId: String): Boolean = (replacements[childId] ?: childId) in sequence

    // ---- Implementation ----

    private fun matches(parentId: String, childId: String): Boolean = parentId == (replacements[childId] ?: childId)

    private fun longestCommonSubsequence(parent: List<String>, child: List<String>): List<String> {
        val lengths = Array(parent.size + 1) { _ -> IntArray(child.size + 1) }
        for (i in parent.indices)
            for (j in child.indices)
                lengths[i + 1][j + 1] = if (matches(parent[i], child[j])) lengths[i][j] + 1 else maxOf(lengths[i + 1][j], lengths[i][j + 1])

        val result = mutableListOf<String>()
        var i = parent.size
        var j = child.size
        while (i > 0 && j > 0) {
            when {
                matches(parent[i - 1], child[j - 1]) -> {
                    result.add(parent[i - 1])
                    i--
                    j--
                }
                lengths[i - 1][j] >= lengths[i][j - 1] -> i--
                else -> j--
            }
        }
        return result.reversed()
    }
}
