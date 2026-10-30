package org.splashform.aom2.model.terminology

/**
 * General concept of a terminology relationship: an id plus a list of member codes.
 */
open class TerminologyRelation(id: String, members: List<String>) {

    init {
        require(id.isNotEmpty()) { "Id_valid" }
        require(members.all { it.isNotEmpty() }) { "Members_valid" }
    }

    var id: String = id
        private set

    val members: MutableList<String> = members.toMutableList()

    fun hasMemberCode(code: String): Boolean = members.contains(code)

    fun setId(newId: String) {
        require(newId.isNotEmpty()) { "Id_valid" }
        id = newId
    }

    /** An independent copy of this relation. */
    open fun deepCopy(): TerminologyRelation = TerminologyRelation(id, members)

    internal fun replaceMemberCode(oldCode: String, newCode: String) {
        require(hasMemberCode(oldCode)) { "has_member_code" }
        members[members.indexOf(oldCode)] = newCode
    }
}
