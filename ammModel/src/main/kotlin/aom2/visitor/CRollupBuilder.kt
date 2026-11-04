package org.splashform.aom2.visitor

import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CComplexObjectProxy
import org.splashform.aom2.model.constraint.CLeafObject
import org.splashform.aom2.model.constraint.SpecialisationStatus
import org.splashform.aom2.model.primitive.CPrimitiveObject

/**
 * Visitor that sets [org.splashform.aom2.model.constraint.ArchetypeConstraint.rolledUpSpecialisationStatus] on every node of a
 * definition tree: each node's status, taking into consideration the dominant status of all its
 * sub-nodes. Leaf-type nodes just copy their own status; [org.splashform.aom2.model.constraint.CArchetypeRoot] nodes are always
 * [org.splashform.aom2.model.constraint.SpecialisationStatus.ADDED]. Converted from the Eiffel `C_ROLLUP_BUILDER`.
 */
class CRollupBuilder : CVisitor() {

    // ---------------- Visitor ----------------

    override fun startCComplexObject(node: CComplexObject, depth: Int) {}

    override fun endCComplexObject(node: CComplexObject, depth: Int) {
        node.rolledUpSpecialisationStatus = node.attributes.fold(node.specialisationStatus) { status, attr ->
            status.dominantOver(attr.rolledUpSpecialisationStatus)
        }
    }

    override fun startCAttribute(node: CAttribute, depth: Int) {}

    override fun endCAttribute(node: CAttribute, depth: Int) {
        node.rolledUpSpecialisationStatus = node.children.fold(node.specialisationStatus) { status, child ->
            status.dominantOver(child.rolledUpSpecialisationStatus)
        }
    }

    override fun startCLeafObject(node: CLeafObject, depth: Int) {
        node.rolledUpSpecialisationStatus = node.specialisationStatus
    }

    override fun startCArchetypeRoot(node: CArchetypeRoot, depth: Int) {
        node.rolledUpSpecialisationStatus = SpecialisationStatus.ADDED
    }

    override fun startCComplexObjectProxy(node: CComplexObjectProxy, depth: Int) {
        node.rolledUpSpecialisationStatus = node.specialisationStatus
    }

    override fun startArchetypeSlot(node: ArchetypeSlot, depth: Int) {
        node.rolledUpSpecialisationStatus = node.specialisationStatus
    }

    override fun startCPrimitiveObject(node: CPrimitiveObject, depth: Int) {
        node.rolledUpSpecialisationStatus = node.specialisationStatus
    }
}