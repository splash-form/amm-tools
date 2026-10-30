package org.splashform.aom2.model.terminology

/**
 * Relationship in terminology representing a 1:N value set.
 */
class ValueSet(id: String, targets: List<String>) : TerminologyRelation(id, targets) {

    override fun deepCopy(): ValueSet = ValueSet(id, members)
}
