package org.splashform.aom2.model.constraint

import org.splashform.aom2.visitor.CVisitor
import org.splashform.ammUtils.objectGraph.OgItem
import org.splashform.ammUtils.objectGraph.OgObjectLeaf
import org.splashform.bmmModel.definitions.BasicDefinitions

/**
 * A direct reference to an external resource, typically a URI, together with a syntax model
 * identifying how to interpret it. Stands in for the Eiffel original's `DV_PARSABLE` (a
 * reference-model type outside this toolchain's scope).
 */
data class ExternalReference(val value: String, val syntax: String)

/**
 * Object node type representing a reference to a constraint defined in the ontology section of
 * the archetype.
 */
class ConstraintRef(code: String) : CObject() {

    init {
        rmTypeName = BasicDefinitions.ANY_TYPE_NAME
    }

    /**
     * Reference to another constraint object containing the logical constraints for this
     * object, defined outside the archetype, usually in the ontology section of an ADL
     * archetype. (Called 'reference' in the AOM spec, but that is a keyword in Eiffel.)
     */
    val target: String = code

    /**
     * Direct reference to an external resource, typically a URI; the syntax model enables it to
     * be processed within archetype tools.
     */
    var externalReference: ExternalReference? = null
        private set

    val isResolved: Boolean
        get() = externalReference != null

    /** True if this node is a subset, i.e. a redefinition, of [other]. */
    fun isSubsetOf(other: ConstraintRef): Boolean {
        TODO("FIXME - to be implemented (unimplemented in the Eiffel original too)")
    }

    fun asString(): String = "[$target]"

    fun setExternalReferenceFromString(extRef: String, syntax: String) {
        require(extRef.isNotEmpty()) { "Ref_valid" }
        require(syntax.isNotEmpty()) { "Syntax_valid" }
        externalReference = ExternalReference(extRef, syntax)
    }

    override fun deepCopy(): ConstraintRef = ConstraintRef(target).also { cr ->
        copyStateTo(cr)
        cr.externalReference = externalReference
    }

    override fun enterSubtree(visitor: CVisitor, depth: Int) {
        // The Eiffel original leaves this body commented out (no CVisitor dispatch for ConstraintRef).
    }

    override fun exitSubtree(visitor: CVisitor, depth: Int) {
        // As above.
    }

    @Suppress("DEPRECATION")
    override fun createDefaultRepresentation(): OgItem = OgObjectLeaf()
}
