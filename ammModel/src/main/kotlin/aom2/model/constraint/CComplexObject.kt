package org.splashform.aom2.model.constraint

import org.splashform.aom2.visitor.CVisitor
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.ammUtils.objectGraph.OgItem
import org.splashform.ammUtils.objectGraph.OgObjectNode

/**
 * Object node representing any non-simple type in an ADL parse tree. Can be any of the
 * following:
 *  - a normal object with child properties
 *  - a constraint referring to other archetype(s) ([CArchetypeRoot])
 *  - a coded reference to a constraint defined elsewhere, usually in the terminology section
 *  - an 'any' node, meaning no constraint other than the type
 *
 * Second-order (tuple) constraints across sibling attributes are in [attributeTuples]; the
 * attributes of each tuple are also ordinary members of [attributes].
 */
open class CComplexObject(rmTypeName: String, private val objectId: String) : CDefinedObject() {

    init {
        require(rmTypeName.isNotEmpty()) { "Rm_type_name_valid" }
        require(Adl2TermCodeTools.isValidIdCode(objectId)) { "Object_id_valid" }
        this.rmTypeName = rmTypeName
    }

    /** This object's attributes, in order of insertion. */
    val attributes: MutableList<CAttribute> = mutableListOf()

    /** Attributes that occur in tuples of 2 or more; empty if none. */
    val attributeTuples: MutableList<CAttributeTuple> = mutableListOf()

    private val objectRepresentation: OgObjectNode
        get() = representation as OgObjectNode

    fun attributeWithName(attrName: String): CAttribute {
        require(hasAttribute(attrName)) { "an_attr_name_valid" }
        return (objectRepresentation.childWithId(attrName).contentItem as CAttribute)
    }

    /** All [CAttribute]s whose paths match [matchPath]. */
    fun attributesAtMatchPath(matchPath: String): List<CAttribute> =
        objectRepresentation.attributeNodesAtPath(matchPath).mapNotNull { it.contentItem as? CAttribute }

    /**
     * All [CObject]s whose paths match [matchPath].
     *
     * Note: the Eiffel original's `objects_at_match_path` calls `attribute_nodes_at_path`
     * (the same OG lookup as `attributes_at_match_path`) rather than `object_nodes_at_path`,
     * which looks like a copy-paste bug — matching an attribute node's content item
     * (always a `C_ATTRIBUTE`) against `{C_OBJECT}` can never succeed, so that method always
     * returns empty. This converts the evidently-intended behaviour instead.
     */
    fun objectsAtMatchPath(matchPath: String): List<CObject> =
        objectRepresentation.objectNodesAtPath(matchPath).mapNotNull { it.contentItem as? CObject }

    /** The [CAttribute] at [path]. */
    fun attributeAtPath(path: String): CAttribute {
        require(hasAttributePath(path)) { "a_path_valid" }
        val ogAttrs = objectRepresentation.attributeNodesAtPath(path)
        return ogAttrs.first().contentItem as CAttribute
    }

    /** The [CObject] at [path]. */
    fun objectAtPath(path: String): CObject {
        require(hasObjectPath(path)) { "a_path_valid" }
        val ogObjs = objectRepresentation.objectNodesAtPath(path)
        return ogObjs.first().contentItem as CObject
    }

    /** All nodes below this point, including this node, keyed by path. */
    val pathMap: Map<String, ArchetypeConstraint>
        get() = buildMap {
            for ((ogPath, ogItem) in objectRepresentation.pathMap) {
                val ac = ogItem.contentItem as? ArchetypeConstraint ?: continue
                put(ogPath.asString(), ac)
            }
        }

    // ------------------------ Status Report ------------------------

    /** True if any value allowed ('*' received in parsed input), i.e. no attributes and not prohibited. */
    override val anyAllowed: Boolean
        get() = attributes.isEmpty() && !isProhibited

    val hasAttributes: Boolean
        get() = attributes.isNotEmpty()

    fun hasPath(path: String): Boolean = objectRepresentation.hasPath(path)

    fun hasObjectPath(path: String): Boolean = objectRepresentation.hasObjectPath(path)

    fun hasAttributePath(path: String): Boolean = objectRepresentation.hasAttributePath(path)

    fun hasAttribute(attrName: String): Boolean {
        require(attrName.isNotEmpty()) { "an_attr_name_valid" }
        return objectRepresentation.hasChildWithId(attrName)
    }

    val hasAttributeTuples: Boolean
        get() = attributeTuples.isNotEmpty()

    /** True if attribute [attrName] is constrained by a tuple constraint in this object. */
    fun attributeIsTupleConstrained(attrName: String): Boolean = attributeTuples.any { it -> it.hasAttribute(attrName) }

    /** True if there is some tuple in this object that could be compared to [tuple], i.e. constrains the same attributes. */
    fun hasComparableAttributeTuple(tuple: CAttributeTuple): Boolean = attributeTuples.any { it -> it.isComparableTo(tuple) }

    /** The tuple in this object that could be compared to [tuple], i.e. constrains the same attributes. */
    fun comparableAttributeTuple(tuple: CAttributeTuple): CAttributeTuple {
        require(hasComparableAttributeTuple(tuple)) { "has_comparable_attribute_tuple" }
        return attributeTuples.first { it -> it.isComparableTo(tuple) }
    }

    /** The objects directly below this node: the children of its attributes. */
    val childObjects: List<CObject>
        get() = attributes.flatMap { it -> it.children }

    /** True if an object directly below this node (see [childObjects]) has an RM type for which [isRmType] is true. */
    fun hasChildRmType(isRmType: (String) -> Boolean): Boolean = childObjects.any { it -> isRmType(it.rmTypeName) }

    /**
     * True if this node is a leaf 'info node', which means it is a constrainer for the info item type of its RM.
     * For example, in openEHR, 'ELEMENT' is this type, and it is a leaf node simply if it has an attribute whose type is of the RM
     * data value type. ELEMENT cannot contain more ELEMENTs below it.
     *
     * In Splash, Info_node can be a leaf, or may contain more Info_nodes below. We treat it as a leaf node if there are no
     * further leaf nodes below.
     *
     * If true, this node's logical 'type' is the type of its contained Data_value_type.
     *
     * The types are tested by [isLeafNodeType] and [isDataValueType], e.g. conformance (in the RM) to
     * the info item class and the data value class of the RM's AMM profile (`ELEMENT` and `DATA_VALUE` in
     * openEHR), as the types of the objects conform to them (`ELEMENT`, `DV_QUANTITY`).
     */
    fun isInfoLeafNode(isLeafNodeType: (String) -> Boolean, isDataValueType: (String) -> Boolean): Boolean {
        return isLeafNodeType(rmTypeName) &&
                !hasChildRmType(isLeafNodeType) &&
                hasChildRmType(isDataValueType)
    }

    // -------- Modification --------

    fun putAttribute(attr: CAttribute) {
        require(!hasAttribute(attr.rmAttributePath)) { "Attribute_valid" }
        objectRepresentation.putChild(attr.attributeRepresentation)
        attributes.add(attr)
        attr.setParent(this)
    }

    fun removeAttribute(attr: CAttribute) {
        require(hasAttribute(attr.rmAttributePath)) { "Attribute_valid" }
        attributes.removeAll { it === attr }
        objectRepresentation.removeChild(attr.attributeRepresentation)
    }

    fun removeAttributeByName(attrName: String) {
        require(hasAttribute(attrName)) { "Attribute_name_valid" }
        val attr = attributeWithName(attrName)
        attributes.removeAll { it === attr }
        objectRepresentation.removeChild(attr.attributeRepresentation)
    }

    fun removeAllAttributes() {
        objectRepresentation.removeAllChildren()
        attributes.clear()
    }

    /** Add [attrTuple]; its member attributes must be added separately via [putAttribute]. */
    fun putAttributeTuple(attrTuple: CAttributeTuple) {
        attributeTuples.add(attrTuple)
    }

    /** Replace the tuple in this object that matches the signature of [attrTuple]. */
    fun replaceComparableAttributeTuple(attrTuple: CAttributeTuple) {
        require(hasComparableAttributeTuple(attrTuple)) { "has_comparable_attribute_tuple" }
        attributeTuples[attributeTuples.indexOfFirst { it -> it.isComparableTo(attrTuple) }] = attrTuple
    }

    /** Used by the (not yet converted) template flattener to write a template-overlay node id. */
    internal fun setTemplateNodeId(archetypeHrid: ArchetypeHrid) {
        representation.setNodeId(archetypeHrid.asString())
    }

    // -------- Source Control --------

    override fun setSubtreeSpecialisationStatus(status: SpecialisationStatus) {
        specialisationStatus = status
        for (attr in attributes) {
            attr.setSubtreeSpecialisationStatus(status)
        }
    }

    // -------- Default value --------

    /**
     * The default value of this object (`.default matches {...}`): a tree of constraints of the
     * attributes of an instance of its RM type, each a single value (a [org.splashform.aom2.model.primitive.CPrimitiveObject])
     * or an object of attributes with single values; not part of the definition (not in its
     * paths, nor visited with it). The defaults of the primitive objects of this object's
     * attributes (`; = value`) may complete it.
     */
    var defaultObject: CComplexObject? = null

    val hasDefaultObject: Boolean
        get() = defaultObject != null

    /** The default value of [other] (a node of a specialised archetype), if any, replaces that of this node (of its flat parent). */
    override fun overlayDefault(other: CObject) {
        val otherDefault = (other as? CComplexObject)?.defaultObject ?: return
        defaultObject = otherDefault.deepCopy()
        specialisationStatus = SpecialisationStatus.REDEFINED
    }

    // -------- Duplication --------

    override fun deepCopy(): CComplexObject = newInstance().also { it -> copyStateTo(it) }

    /** A new, empty instance of the same type as this object, with the same RM type and node id. */
    protected open fun newInstance(): CComplexObject = CComplexObject(rmTypeName, nodeId)

    /** As for [ArchetypeConstraint.copyStateTo], plus copies of all attributes, and the tuples over the copied attributes. */
    override fun copyStateTo(target: ArchetypeConstraint) {
        super.copyStateTo(target)
        target as CComplexObject
        attributes.forEach { attr -> target.putAttribute(attr.deepCopy()) }
        target.defaultObject = defaultObject?.deepCopy()
        attributeTuples.forEach { tuple ->
            target.putAttributeTuple(CAttributeTuple().also { newTuple ->
                tuple.members.forEach { ca -> newTuple.putMember(target.attributeWithName(ca.rmAttributeName)) }
                newTuple.rebuild()
            })
        }
    }

    // -------- Output --------

    open fun out(): String = buildString {
        append(rmTypeName).append('[').append(nodeId).append("] ")
        occurrences?.let { append(it.asString()) }
    }

    // -------- Visitor --------

    override fun enterSubtree(visitor: CVisitor, depth: Int) {
        visitor.startCComplexObject(this, depth)
    }

    override fun exitSubtree(visitor: CVisitor, depth: Int) {
        visitor.endCComplexObject(this, depth)
    }

    // -------- Representation --------

    override fun createDefaultRepresentation(): OgItem = OgObjectNode(objectId)
}
