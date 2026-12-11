package org.splashform.aom2.visitor

import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CComplexObjectProxy
import org.splashform.aom2.model.constraint.CLeafObject
import org.splashform.aom2.model.primitive.CBoolean
import org.splashform.aom2.model.primitive.CDate
import org.splashform.aom2.model.primitive.CDateTime
import org.splashform.aom2.model.primitive.CDuration
import org.splashform.aom2.model.primitive.CInteger
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.primitive.CReal
import org.splashform.aom2.model.primitive.CString
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.model.primitive.CTime
import org.splashform.aom2.model.terminology.ArchetypeTerminology

/**
 * Generic visitor for the C_xxx constraint model classes. Drives dispatch during a tree walk
 * (see [aom2.visitor.CObjectVisitorIterator]); `startXxx` methods must be implemented, `endXxx` default to
 * doing nothing.
 *
 * Visitors that need the archetype being visited (e.g. serialisers) call [initialise] before the
 * walk, which sets [archetyped], [differentialView], [archetypeSpecialisationLevel] and the
 * [terminologies] stack; visitors that don't (e.g. [CRollupBuilder]) need not call it.
 */
abstract class CVisitor {

    // ---------------- Initialisation ----------------

    /** Set up the visitor for a walk of the definition of [archetyped]. */
    open fun initialise(archetyped: Archetyped) {
        archetypedBacking = archetyped
        differentialView = archetyped.isDifferential
        archetypeSpecialisationLevel = archetyped.specialisationDepth
        terminologies.clear()
        terminologies.addLast(archetyped.terminology)
    }

    // ---------------- Access ----------------

    /** The archetype whose definition is being visited. Requires [initialise] to have been called. */
    val archetyped: Archetyped
        get() = checkNotNull(archetypedBacking) { "visitor not initialised" }

    /** True if [archetyped] is in differential form. */
    var differentialView: Boolean = false
        private set

    /** Specialisation depth of [archetyped]. */
    var archetypeSpecialisationLevel: Int = 0
        private set

    /**
     * Stack of terminologies, the top of which is that of the archetype whose part of the
     * definition is being visited; in an operational template, component terminologies are
     * pushed and popped on entry to and exit from each `use_archetype` node.
     */
    val terminologies: ArrayDeque<ArchetypeTerminology> = ArrayDeque()

    /** The current terminology, i.e. the top of [terminologies]. */
    val terminology: ArchetypeTerminology
        get() = terminologies.last()

    private var archetypedBacking: Archetyped? = null

    // ---------------- Visitor ----------------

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