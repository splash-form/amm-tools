package org.splashform.aom2.model.constraint

import org.splashform.aom2.model.primitive.CPrimitiveObject

/**
 * Abstract parent of second-order constraints, i.e. constraints over a group of first-order
 * constraint nodes ([members]), each of which records this object as its
 * [ArchetypeConstraint.socParent]. Converted from the Eiffel `C_2ND_ORDER`.
 */
abstract class C2ndOrder<T : ArchetypeConstraint> : Iterable<T> {

    private val memberList: MutableList<T> = mutableListOf()

    val members: List<T>
        get() = memberList

    /** Member at [index] (0-based). */
    fun member(index: Int): T {
        require(index in memberList.indices) { "i_in_range" }
        return memberList[index]
    }

    val count: Int
        get() = memberList.size

    override fun iterator(): Iterator<T> = memberList.iterator()

    // -------- Comparison --------

    /** True if this constraint is a subset of, or the same as, [other]. */
    abstract fun cConformsTo(other: C2ndOrder<T>, rmTypeConformanceChecker: (String, String) -> Boolean): Boolean

    /** True if this constraint and [other] are semantically the same locally (child objects may differ). */
    abstract fun cCongruentTo(other: C2ndOrder<T>): Boolean

    // -------- Modification --------

    fun putMember(member: T) {
        memberList.add(member)
        member.socParent = this
    }
}

/**
 * Second-order constraint representing a tuple of [CPrimitiveObject] constraints, i.e. one row
 * of a [CAttributeTuple]: member `i` is the constraint on the `i`th attribute of the owning
 * tuple. Converted from the Eiffel `C_PRIMITIVE_TUPLE`.
 */
class CPrimitiveTuple : C2ndOrder<CPrimitiveObject>() {

    override fun cConformsTo(other: C2ndOrder<CPrimitiveObject>, rmTypeConformanceChecker: (String, String) -> Boolean): Boolean =
        count == other.count && members.zip(other.members).all { (cpo, otherCpo) ->
            cpo::class == otherCpo::class && cpo.cConformsTo(otherCpo, rmTypeConformanceChecker)
        }

    override fun cCongruentTo(other: C2ndOrder<CPrimitiveObject>): Boolean =
        count == other.count && members.zip(other.members).all { (cpo, otherCpo) ->
            cpo::class == otherCpo::class && cpo.cCongruentTo(otherCpo)
        }
}

/**
 * Second-order constraint representing a tuple form of a group of sibling [CAttribute]s of a
 * [CComplexObject], e.g.
 *
 * ```
 * [magnitude, units] matches {
 *     [{|0.0..1000.0|}, {"mm[Hg]"}],
 *     [{|0.0..100.0|}, {"cm[H20]"}]
 * }
 * ```
 *
 * The [members] are the tuple's attributes, which are also ordinary attributes of the owning
 * object; each row is a [CPrimitiveTuple] in [tuples], whose `i`th member is also a child of the
 * `i`th attribute. Converted from the Eiffel `C_ATTRIBUTE_TUPLE`.
 */
class CAttributeTuple : C2ndOrder<CAttribute>() {

    private val tupleList: MutableList<CPrimitiveTuple> = mutableListOf()

    val tuples: List<CPrimitiveTuple>
        get() = tupleList

    /** Number of actual tuples (rows). */
    val tupleCount: Int
        get() = tupleList.size

    /** Tuple at [index] (0-based). */
    fun tuple(index: Int): CPrimitiveTuple {
        require(index in tupleList.indices) { "i_in_range" }
        return tupleList[index]
    }

    /** Human-readable signature of this tuple, consisting of the attribute names, e.g. `[magnitude, units]`. */
    val signature: String
        get() = members.joinToString(", ", prefix = TUPLE_LEFT_DELIMITER, postfix = TUPLE_RIGHT_DELIMITER) { it -> it.rmAttributeName }

    // -------- Status Report --------

    /** True if this tuple constrains the same attributes, in the same order, as [other], e.g. its counterpart in a flat parent. */
    fun isComparableTo(other: CAttributeTuple): Boolean =
        count == other.count && members.zip(other.members).all { (ca, otherCa) -> ca.rmAttributeName == otherCa.rmAttributeName }

    /** True if this tuple constrains an attribute called [attrName]. */
    fun hasAttribute(attrName: String): Boolean = members.any { it -> it.rmAttributeName == attrName }

    // -------- Comparison --------

    /**
     * True if every tuple here conforms to some tuple of [other], or else there are fewer tuples
     * here, each of which is congruent to some tuple of [other].
     */
    override fun cConformsTo(other: C2ndOrder<CAttribute>, rmTypeConformanceChecker: (String, String) -> Boolean): Boolean {
        val otherTuples = (other as CAttributeTuple).tuples
        return tuples.all { tuple -> otherTuples.any { otherTuple -> tuple.cConformsTo(otherTuple, rmTypeConformanceChecker) } } ||
            tuples.size < otherTuples.size && tuples.all { tuple -> otherTuples.any { otherTuple -> tuple.cCongruentTo(otherTuple) } }
    }

    /** True if this tuple adds no further constraints with respect to [other]. */
    override fun cCongruentTo(other: C2ndOrder<CAttribute>): Boolean {
        val otherTuples = (other as CAttributeTuple).tuples
        return tuples.all { tuple -> otherTuples.any { otherTuple -> tuple.cCongruentTo(otherTuple) } }
    }

    // -------- Modification --------

    fun putTuple(tuple: CPrimitiveTuple) {
        tupleList.add(tuple)
    }

    /** Add a new empty tuple (row), to be filled via [CPrimitiveTuple.putMember]. */
    fun addTuple() {
        tupleList.add(CPrimitiveTuple())
    }

    // -------- Commands --------

    /**
     * Regenerate [tuples] from [members] (the tuple's attributes): the `i`th tuple consists of
     * the `i`th child of each attribute. Used after the attributes have been built or copied
     * independently of the tuples.
     */
    fun rebuild() {
        tupleList.clear()
        val rowCount = members.firstOrNull()?.children?.size ?: 0
        for (i in 0 until rowCount) {
            addTuple()
            members.forEach { ca -> (ca.children[i] as? CPrimitiveObject)?.let { cpo -> tupleList.last().putMember(cpo) } }
        }
    }

    companion object {
        const val TUPLE_LEFT_DELIMITER: String = "["
        const val TUPLE_RIGHT_DELIMITER: String = "]"
    }
}
