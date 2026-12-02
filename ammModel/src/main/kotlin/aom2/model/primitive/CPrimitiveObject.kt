package org.splashform.aom2.model.primitive

import org.splashform.aom2.common.AmmDefinitions
import org.splashform.aom2.model.constraint.CLeafObject
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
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

    /** Same as [path] but with the final object id removed. */
    val matchPath: String
        get() {
            val p = ogPath
            p.last().objectId = ""
            return p.asString()
        }

    /** True if there is an assumed value. */
    abstract val hasAssumedValue: Boolean

    /** True if there is a default value (`; = value` in ADL2 syntax). */
    val hasDefaultValue: Boolean
        get() = defaultValueText != null

    /** The default value in ADL2 syntax (e.g. `50.0`, `"Snus"`, `at6`); null if none. */
    abstract val defaultValueText: String?

    // -------- Comparison --------

    /**
     * True if this node expresses a value constraint that conforms to that of [other]; False if
     * [other] is a different primitive constrainer type. Each subtype dispatches to its own typed
     * `cValueConformsTo`.
     */
    abstract fun cValueConformsTo(other: CPrimitiveObject): Boolean

    /** True if this node's value constraint is the same as that of [other]; False if [other] is a different primitive constrainer type. */
    abstract fun cValueCongruentTo(other: CPrimitiveObject): Boolean

    /**
     * As [CObject.cConformsTo], plus the value constraint must conform; or be the same, with a
     * different default value (a redefinition of only the default value).
     */
    override fun cConformsTo(other: CObject, rmTypeConformanceChecker: (String, String) -> Boolean): Boolean =
        super.cConformsTo(other, rmTypeConformanceChecker) && other is CPrimitiveObject &&
            (cValueConformsTo(other) || cValueCongruentTo(other) && defaultValueText != other.defaultValueText)

    /**
     * True if [other] is the same primitive constrainer type, with the same value constraint
     * (any node id redefinition doesn't matter, since it isn't lost in a compressed path).
     */
    override fun cCongruentTo(other: CObject): Boolean =
        other is CPrimitiveObject && this::class == other::class && cValueCongruentTo(other)

    // -------- Duplication --------

    abstract override fun deepCopy(): CPrimitiveObject

    /** The constraint of this node, including any assumed and default values, in ADL2 syntax. */
    abstract fun asString(): String

    override fun createDefaultRepresentation(): OgItem = OgObjectLeaf(initialNodeId)
}
