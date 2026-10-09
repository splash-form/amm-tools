package org.splashform.ammModel.aom2.model.constraint

import org.splashform.ammModel.aom2.model.primitive.CBoolean
import org.splashform.ammModel.aom2.model.primitive.CDate
import org.splashform.ammModel.aom2.model.primitive.CDateTime
import org.splashform.ammModel.aom2.model.primitive.CDuration
import org.splashform.ammModel.aom2.model.primitive.CInteger
import org.splashform.ammModel.aom2.model.primitive.CPrimitiveObject
import org.splashform.ammModel.aom2.model.primitive.CReal
import org.splashform.ammModel.aom2.model.primitive.CString
import org.splashform.ammModel.aom2.model.primitive.CTerminologyCode
import org.splashform.ammModel.aom2.model.primitive.CTime

/**
 * Generic visitor for the C_xxx constraint model classes. Drives dispatch during a tree walk
 * (see [CObjectVisitorIterator]); `startXxx` methods must be implemented, `endXxx` default to
 * doing nothing.
 *
 * The Eiffel original's `initialise(archetype)`/`finalise` lifecycle hooks (which stash the
 * target archetype and its terminology stack) are not yet converted here, pending the
 * `Archetype`/`ArchetypeTerminology` classes; add them once needed.
 */
abstract class CVisitor {

    abstract fun startCComplexObject(node: CComplexObject, depth: Int)
    open fun endCComplexObject(node: CComplexObject, depth: Int) {}

    abstract fun startArchetypeSlot(node: ArchetypeSlot, depth: Int)
    open fun endArchetypeSlot(node: ArchetypeSlot, depth: Int) {}

    abstract fun startCAttribute(node: CAttribute, depth: Int)
    open fun endCAttribute(node: CAttribute, depth: Int) {}

    abstract fun startCLeafObject(node: CLeafObject, depth: Int)
    open fun endCLeafObject(node: CLeafObject, depth: Int) {}

    abstract fun startCArchetypeRoot(node: CArchetypeRoot, depth: Int)
    open fun endCArchetypeRoot(node: CArchetypeRoot, depth: Int) {}

    abstract fun startCComplexObjectProxy(node: CComplexObjectProxy, depth: Int)
    open fun endCComplexObjectProxy(node: CComplexObjectProxy, depth: Int) {}

    abstract fun startCPrimitiveObject(node: CPrimitiveObject, depth: Int)
    open fun endCPrimitiveObject(node: CPrimitiveObject, depth: Int) {}

    open fun startCBoolean(node: CBoolean, depth: Int) = startCPrimitiveObject(node, depth)
    open fun endCBoolean(node: CBoolean, depth: Int) = endCPrimitiveObject(node, depth)

    open fun startCInteger(node: CInteger, depth: Int) = startCPrimitiveObject(node, depth)
    open fun endCInteger(node: CInteger, depth: Int) = endCPrimitiveObject(node, depth)

    open fun startCReal(node: CReal, depth: Int) = startCPrimitiveObject(node, depth)
    open fun endCReal(node: CReal, depth: Int) = endCPrimitiveObject(node, depth)

    open fun startCDate(node: CDate, depth: Int) = startCPrimitiveObject(node, depth)
    open fun endCDate(node: CDate, depth: Int) = endCPrimitiveObject(node, depth)

    open fun startCDateTime(node: CDateTime, depth: Int) = startCPrimitiveObject(node, depth)
    open fun endCDateTime(node: CDateTime, depth: Int) = endCPrimitiveObject(node, depth)

    open fun startCTime(node: CTime, depth: Int) = startCPrimitiveObject(node, depth)
    open fun endCTime(node: CTime, depth: Int) = endCPrimitiveObject(node, depth)

    open fun startCDuration(node: CDuration, depth: Int) = startCPrimitiveObject(node, depth)
    open fun endCDuration(node: CDuration, depth: Int) = endCPrimitiveObject(node, depth)

    open fun startCString(node: CString, depth: Int) = startCPrimitiveObject(node, depth)
    open fun endCString(node: CString, depth: Int) = endCPrimitiveObject(node, depth)

    open fun startCTerminologyCode(node: CTerminologyCode, depth: Int) = startCPrimitiveObject(node, depth)
    open fun endCTerminologyCode(node: CTerminologyCode, depth: Int) = endCPrimitiveObject(node, depth)

    /** Called after all nodes have been visited; override in descendants, default does nothing. */
    open fun finalise() {}
}
