package org.splashform.aom2.model.constraint

import org.splashform.aom2.model.primitive.ConstraintStatus

import org.splashform.aom2.visitor.CVisitor
import org.splashform.aom2.model.archetype.MultiplicityInterval
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.ammUtils.objectGraph.OgAttributeNode
import org.splashform.ammUtils.objectGraph.OgItem
import org.splashform.ammUtils.objectGraph.OgPath

/**
 * Attribute node in an ADL parse tree.
 */
class CAttribute(
    name: String,
    isMultiple: Boolean = false,
    existence: MultiplicityInterval? = null,
    cardinality: Cardinality? = null
) : ArchetypeConstraint() {

    companion object {
        /** Make representing a single-valued attribute with an attribute name and optional existence. */
        fun makeSingle(name: String, existence: MultiplicityInterval? = null): CAttribute =
            CAttribute(name, isMultiple = false, existence = existence)

        /** Make representing a container attribute with an attribute name, optional existence and cardinality. */
        fun makeMultiple(name: String, existence: MultiplicityInterval? = null, cardinality: Cardinality? = null): CAttribute =
            CAttribute(name, isMultiple = true, existence = existence, cardinality = cardinality)
    }

    init {
        require(name.isNotEmpty()) { "a_name_valid" }
    }

    private val attrName: String = name
    private val isMultipleInit: Boolean = isMultiple

    internal val attributeRepresentation: OgAttributeNode
        get() = representation as OgAttributeNode

    override fun createDefaultRepresentation(): OgItem = OgAttributeNode(attrName, isMultipleInit)

    // -------- Access --------

    /** Name of this attribute in the reference model. */
    val rmAttributeName: String
        get() = representation.nodeId

    /** Path of this attribute with respect to the owning [CObject], including differential path where applicable. */
    val rmAttributePath: String
        get() = representation.nodeKey

    override val parent: CComplexObject?
        get() = super.parent as CComplexObject?

    /** This attribute's children, in order of insertion. */
    val children: MutableList<CObject> = mutableListOf()

    var existence: MultiplicityInterval? = existence

    var cardinality: Cardinality? = cardinality

    /**
     * The strength of the constraint on this attribute's values (cADL `matches {preferred ...}`):
     * non-binding (extensible, preferred, example) if set, else (null) binding, i.e. required, or
     * in a specialised archetype, that of the parent.
     */
    var constraintStatus: ConstraintStatus? = null

    /** Takes account of a differential path, if one exists. */
    override val path: String
        get() = if (hasDifferentialPath) rmAttributePath else super.path

    /**
     * If set, the path to this attribute (excluding its own name), allowing this [CAttribute]
     * to stand as a 'path-compressed' replacement for a chain of object/attribute constraints.
     */
    val differentialPath: String?
        get() = attributeRepresentation.differentialPath?.asString()

    /** Sum of all children's occurrences lower bounds; where no occurrences are stated, 0 is assumed. */
    val aggregateOccurrencesLowerSum: Int
        get() = children.sumOf { it.occurrences?.lower ?: 0 }

    /**
     * True if the sum of all occurrences upper bounds of children of [ancestorNodeId] under this
     * node is 1. [rmPropMult] computes effective object multiplicity from the owning RM property.
     */
    fun aggregateOccurrencesUpperIsOne(ancestorNodeId: String, rmPropMult: (String, String) -> MultiplicityInterval): Boolean {
        val matching = childrenMatchingId(ancestorNodeId)
        return matching.size == 1 && matching.first().effectiveOccurrences(rmPropMult).upper == 1
    }

    /**
     * Minimum number of child objects that must occur in the data: count 1 for every mandatory
     * object, and 1 for all optional objects combined.
     */
    val minimumChildCount: Int
        get() {
            var count = 0
            var foundOptObj = false
            for (c in children) {
                val occ = c.occurrences
                if (occ != null && occ.lower > 0) count++ else foundOptObj = true
            }
            if (foundOptObj) count++
            return count
        }

    val childCount: Int
        get() = children.size

    fun firstChild(): CObject {
        require(childCount > 0) { "child_count > 0" }
        return children.first()
    }

    /** The child node before [obj], if there is one. */
    fun childBefore(obj: CObject): CObject? {
        require(hasChild(obj)) { "Object_valid" }
        val pos = children.indexOf(obj)
        return if (pos > 0) children[pos - 1] else null
    }

    /** The child node after [obj], if there is one. */
    fun childAfter(obj: CObject): CObject? {
        require(hasChild(obj)) { "Object_valid" }
        val pos = children.indexOf(obj)
        return if (pos < children.size - 1) children[pos + 1] else null
    }

    fun childWithId(nodeId: String): CObject {
        require(hasChildWithId(nodeId)) { "has_child_with_id" }
        return children.first { it.nodeId == nodeId }
    }

    /** Child nodes with node ids that contain [nodeId], e.g. 'at0013' matches 'at0013.1', 'at0013.1.5', etc. */
    fun childrenMatchingId(nodeId: String): List<CObject> =
        children.filter { Adl2TermCodeTools.codesConformant(it.nodeId, nodeId) }

    fun childWithRmTypeName(rmType: String): CObject {
        require(hasChildWithRmTypeName(rmType)) { "Rm_type_valid" }
        return children.first { it.rmTypeName == rmType }
    }

    /** Number of children with either [nodeId] or specialisations of [nodeId]. */
    fun childReuseCount(nodeId: String): Int = children.count { Adl2TermCodeTools.codesConformant(it.nodeId, nodeId) }

    fun childrenWithRmTypeNameCount(typeName: String): Int {
        require(typeName.isNotEmpty()) { "Type_name_valid" }
        return children.count { it.rmTypeName == typeName }
    }

    /**
     * Compute collective occurrences according to VSONCO, of all object nodes under this
     * attribute node that redefine [parentCo], which is assumed to be an object node within the
     * specialisation parent of this attribute.
     */
    fun collectiveOccurrencesOf(parentCo: CObject, rmPropMult: (String, String) -> MultiplicityInterval): MultiplicityInterval {
        require(parentCo.parent?.isMultiple == true) { "attached a_parent_co.parent as p and then p.is_multiple" }
        val result = MultiplicityInterval.makeProhibited()
        for (childObj in children) {
            if (childObj.nodeIdConformsTo(parentCo)) {
                val childOcc = childObj.effectiveOccurrences(rmPropMult)
                result.setLower(result.lower + childOcc.lower)
                if (childOcc.upperUnbounded) {
                    result.upperUnbounded = true
                } else if (!result.upperUnbounded) {
                    result.setUpper(result.upper + childOcc.upper)
                }
            }
        }
        val card = cardinality
        if (card != null && !card.upperUnbounded) {
            result.setUpper(if (result.upperUnbounded) card.upper else minOf(result.upper, card.upper))
        }
        return result
    }

    // -------- Status Report --------

    /** True if any value is allowed ('*' received in parsed input), i.e. no children and not prohibited. */
    val anyAllowed: Boolean
        get() = children.isEmpty() && !isProhibited

    val hasChildren: Boolean
        get() = children.isNotEmpty()

    /**
     * True if this node represents a container or there are multiple alternative object nodes
     * below it. True implies the id-codes on all child nodes must be defined in the terminology.
     */
    val isConstraintMultiple: Boolean
        get() = isMultiple || children.size > 1

    val isMultiple: Boolean
        get() = attributeRepresentation.isMultiple

    val isSingle: Boolean
        get() = !attributeRepresentation.isMultiple

    /** True if multiple and ordered; if no cardinality, assume ordered. */
    val isOrdered: Boolean
        get() = isMultiple && cardinality?.isOrdered == true

    override val isProhibited: Boolean
        get() = existence?.isProhibited == true

    val isMandatory: Boolean
        get() = existence?.isMandatory == true

    /** True if single-valued and has a leaf child. */
    val isLeafParent: Boolean
        get() = isSingle && hasChildren && children.first().isLeaf

    val hasDifferentialPath: Boolean
        get() = differentialPath != null

    /** True if this node has a compressed path anywhere in its own path. */
    val hasAnyDifferentialPath: Boolean
        get() = hasDifferentialPath || parent?.parent?.hasAnyDifferentialPath == true

    fun hasChildWithId(nodeId: String): Boolean {
        require(nodeId.isNotEmpty()) { "Node_id_valid" }
        return attributeRepresentation.hasChildWithId(nodeId)
    }

    fun hasChildWithRmTypeName(typeName: String): Boolean {
        require(typeName.isNotEmpty()) { "Type_name_valid" }
        return children.any { it.rmTypeName == typeName }
    }

    fun hasChildMatching(predicate: (CObject) -> Boolean): Boolean = children.any(predicate)

    fun hasChild(node: CObject): Boolean = children.any { it === node }

    /** True if there is no existence or cardinality constraint, and [anyAllowed] is true. */
    val isNonConstraining: Boolean
        get() = existence == null && cardinality == null && anyAllowed

    // -------- Comparison --------

    /**
     * True if this node on its own (ignoring any subparts) expresses the same or narrower
     * constraints than [other]: cardinality and existence are compatible.
     */
    fun cConformsTo(other: CAttribute): Boolean =
        existenceConformsTo(other) && ((isSingle && other.isSingle) || (isMultiple && cardinalityConformsTo(other)))

    /** True if this node on its own (ignoring any subparts) expresses no additional constraints than [other]. */
    fun cCongruentTo(other: CAttribute): Boolean =
        existence == null && ((isSingle && other.isSingle) || (isMultiple && other.isMultiple && cardinality == null))

    fun existenceConformsTo(other: CAttribute): Boolean {
        val ex = existence
        val otherEx = other.existence
        return if (ex != null && otherEx != null) otherEx.contains(ex) else true
    }

    /** True if existence is a duplicate of [other]'s, which is non-conformant except in non-strict mode. */
    fun existenceMatches(other: CAttribute): Boolean = existence == other.existence

    fun cardinalityConformsTo(other: CAttribute): Boolean {
        val card = cardinality
        val otherCard = other.cardinality
        return if (card != null && otherCard != null) otherCard.contains(card) else true
    }

    /** True if cardinality is a duplicate of [other]'s, which is non-conformant except in non-strict mode. */
    fun cardinalityMatches(other: CAttribute): Boolean = cardinality == other.cardinality

    // -------- Modification --------

    fun setProhibited() {
        existence = MultiplicityInterval.makeProhibited()
    }

    fun setMandated() {
        existence = MultiplicityInterval.makeMandatory()
    }

    fun setOptional() {
        existence = MultiplicityInterval.makeOptional()
    }

    fun removeCardinality() {
        cardinality = null
    }

    fun removeExistence() {
        existence = null
    }

    fun setDifferentialPath(path: String) {
        require(path.isNotEmpty()) { "Path_valid" }
        attributeRepresentation.setDifferentialPath(OgPath(path))
    }

    fun clearDifferentialPath() {
        attributeRepresentation.clearDifferentialPath()
    }

    fun setDifferentialPathToHere() {
        require(!hasDifferentialPath) { "not has_differential_path" }
        val ogParent = attributeRepresentation.parent
        if (ogParent != null) {
            attributeRepresentation.setDifferentialPath(ogParent.path)
            val p = parent
            if (p != null && !p.isRoot) {
                reparentToRoot()
            }
        }
    }

    fun putChild(obj: CObject) {
        require(validNewChild(obj)) { "Object_valid" }
        attributeRepresentation.putChild(obj.representation)
        children.add(obj)
        obj.setParent(this)
    }

    fun putChildLeft(newObj: CObject, beforeObj: CObject) {
        require(validNewChild(newObj)) { "Object_valid" }
        require(hasChild(beforeObj)) { "Before_obj_valid" }
        attributeRepresentation.putChildLeft(newObj.representation, beforeObj.representation)
        children.add(children.indexOf(beforeObj), newObj)
        newObj.setParent(this)
    }

    fun putChildRight(newObj: CObject, afterObj: CObject) {
        require(validNewChild(newObj)) { "Object_valid" }
        require(hasChild(afterObj)) { "After_obj_valid" }
        attributeRepresentation.putChildRight(newObj.representation, afterObj.representation)
        children.add(children.indexOf(afterObj) + 1, newObj)
        newObj.setParent(this)
    }

    /**
     * Put a new child node after any sibling already there ('sibling' = an object whose node id
     * shares the same specialisation parent as [newObj]'s); put at the end if no sibling is found.
     */
    fun putSiblingChild(newObj: CObject, toRight: Boolean) {
        require(validNewChild(newObj)) { "Object_valid" }
        val parentId = Adl2TermCodeTools.specialisedCodeBase(newObj.nodeId)
        val siblings = childrenMatchingId(parentId)
        when {
            siblings.isEmpty() -> putChild(newObj)
            toRight -> putChildRight(newObj, siblings.last())
            else -> putChildLeft(newObj, siblings.first())
        }
    }

    fun replaceChildById(obj: CObject, id: String) {
        require(validChildObject(obj)) { "Object_valid" }
        require(hasChildWithId(id)) { "Id_valid" }
        val old = childWithId(id)
        children[children.indexOf(old)] = obj
        attributeRepresentation.replaceChildById(obj.representation, id)
        obj.setParent(this)
    }

    fun replaceChildByRmTypeName(obj: CObject) {
        require(isSingle) { "Attribute_validity" }
        require(validChildObject(obj)) { "Object_valid" }
        val old = childWithRmTypeName(obj.rmTypeName)
        attributeRepresentation.replaceChildById(obj.representation, old.representation.nodeKey)
        children[children.indexOf(old)] = obj
        obj.setParent(this)
    }

    fun removeChild(obj: CObject) {
        require(hasChild(obj)) { "Object_valid" }
        attributeRepresentation.removeChildById(obj.nodeId)
        children.removeAll { it === obj }
    }

    fun removeChildById(id: String) {
        require(hasChildWithId(id)) { "Id_valid" }
        val obj = childWithId(id)
        attributeRepresentation.removeChildById(id)
        children.removeAll { it === obj }
    }

    fun removeAllChildren() {
        children.clear()
        attributeRepresentation.removeAllChildren()
    }

    /** Replace [oldId] with [newId] in the relevant child node, and in the attribute's parent list. */
    fun replaceNodeId(oldId: String, newId: String) {
        require(newId.isNotEmpty() && !hasChildWithId(newId)) { "New_id_valid" }
        require(hasChildWithId(oldId)) { "Old_id_valid" }
        // setting the node id of the child's representation also re-keys it in this attribute's representation
        if (oldId != newId) {
            childWithId(oldId).setNodeId(newId)
        }
    }

    /**
     * Apply any differences from [diffObj] to [flatObj], including node_id.
     * Note: does not overlay attribute tuples, which must be done separately.
     */
    fun overlayDifferential(flatObj: CObject, diffObj: CObject) {
        require(hasChild(flatObj)) { "Flat_obj_valid" }
        flatObj.overlayDifferential(diffObj)
    }

    // -------- Duplication --------

    override fun deepCopy(): CAttribute =
        CAttribute(rmAttributeName, isMultiple, existence?.deepCopy(), cardinality?.deepCopy()).also { ca ->
            copyStateTo(ca)
            ca.constraintStatus = constraintStatus
            differentialPath?.let { it -> ca.setDifferentialPath(it) }
            children.forEach { child -> ca.putChild(child.deepCopy()) }
        }

    // -------- Validation --------

    /** Test [obj] for addition as a new child node (including for replacement). */
    fun validNewChild(obj: CObject): Boolean =
        (validChildObject(obj) && !hasChildWithId(obj.nodeId)) || obj is CPrimitiveObject

    /** Test [obj] for validity as a child node. */
    fun validChildObject(obj: CObject): Boolean {
        if (hasChild(obj)) return true
        return if (isSingle) {
            val occ = obj.occurrences
            occ == null || (!occ.upperUnbounded && occ.upper <= 1)
        } else {
            val occ = obj.occurrences
            val card = cardinality
            occ == null || card == null || card.interval.upperUnbounded ||
                occ.upperUnbounded || card.interval.upper >= occ.upper
        }
    }

    // -------- Visitor --------

    override fun enterSubtree(visitor: CVisitor, depth: Int) {
        visitor.startCAttribute(this, depth)
    }

    override fun exitSubtree(visitor: CVisitor, depth: Int) {
        visitor.endCAttribute(this, depth)
    }

    // -------- Source Control --------

    override fun setSubtreeSpecialisationStatus(status: SpecialisationStatus) {
        specialisationStatus = status
        for (child in children) {
            if (child is CComplexObject) {
                child.setSubtreeSpecialisationStatus(status)
            } else {
                child.specialisationStatus = status
            }
        }
    }

    // -------- Implementation --------

    /** Reparent this node to the root node, removing intervening orphaned nodes on the way. */
    private fun reparentToRoot() {
        val p = parent ?: return
        p.removeAttribute(this)
        var csr: ArchetypeConstraint = p
        while (csr.parent != null) {
            val cp = csr.parent!!
            if (csr is CComplexObject && cp is CAttribute) {
                if (!csr.hasAttributes) cp.removeChild(csr)
            } else if (csr is CAttribute && cp is CComplexObject) {
                if (!csr.hasChildren) cp.removeAttribute(csr)
            }
            csr = cp
        }
        (csr as? CComplexObject)?.putAttribute(this)
    }
}
