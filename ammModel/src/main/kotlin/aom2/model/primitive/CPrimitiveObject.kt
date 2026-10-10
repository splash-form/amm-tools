package org.splashform.ammModel.aom2.model.primitive

import org.splashform.ammModel.aom2.model.archetype.AmmDefinitions
import org.splashform.ammModel.aom2.model.constraint.CLeafObject
import org.splashform.ammModel.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.ammUtils.objectGraph.OgItem
import org.splashform.ammUtils.objectGraph.OgObjectLeaf

/**
 * Abstract parent type for primitive types in the Archetype Object Model.
 *
 * The Eiffel original infers `rmTypeName` by reflection on the class name (`generating_type`);
 * here each concrete subclass passes it explicitly instead.
 */
abstract class CPrimitiveObject protected constructor(
    nodeId: String = Adl2TermCodeTools.PRIMITIVE_NODE_ID
) : CLeafObject() {

    init {
        require(nodeId == Adl2TermCodeTools.PRIMITIVE_NODE_ID || Adl2TermCodeTools.isValidIdCode(nodeId)) { "Object_id_valid" }
        this.rmTypeName = AmmDefinitions.PRIMITIVE_AOM_CONSTRAINED_TYPES[this::class.simpleName!!]!!
    }

    private val initialNodeId: String = nodeId

    /**
     * True if an explicit node id was set on this node, as it would be to constrain just the
     * type, or to override such a node with a particular constraint (the parent node id must
     * be mentioned).
     */
    val isIdentified: Boolean
        get() = nodeId != Adl2TermCodeTools.PRIMITIVE_NODE_ID

    /** Same as [path] but with the final object id removed. */
    val matchPath: String
        get() {
            val p = ogPath
            p.last().objectId = ""
            return p.asString()
        }

    /** True if there is an assumed value. */
    abstract val hasAssumedValue: Boolean

    override fun createDefaultRepresentation(): OgItem = OgObjectLeaf(initialNodeId)
}
