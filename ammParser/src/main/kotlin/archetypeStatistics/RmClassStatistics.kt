package org.splashform.archetypeStatistics

/**
 * Statistics of the occurrences of an RM class, and of its attributes, in archetypes. Converted
 * from the Eiffel `RM_CLASS_STATISTICS`.
 */
class RmClassStatistics(rmClassName: String, isArchetypeRootClass: Boolean) {

    // ---------------- Access ----------------

    val rmClassName: String = rmClassName

    /** Number of occurrences of each attribute of this class, keyed by attribute name. */
    val rmAttributes: MutableMap<String, Int> = linkedMapOf()

    /** Occurrences of class [rmClassName] covered by this statistical object. */
    var rmClassCount: Int = 1
        private set

    // ---------------- Status Report ----------------

    /** True if the class occurs as the root class of an archetype. */
    var isArchetypeRootClass: Boolean = isArchetypeRootClass
        private set

    // ---------------- Modification ----------------

    /** Increment [rmClassCount] to indicate a new class is being counted. */
    fun addRmClassOccurrence() {
        rmClassCount++
    }

    fun addRmAttributeOccurrence(attrName: String) {
        rmAttributes[attrName] = (rmAttributes[attrName] ?: 0) + 1
    }

    fun addRmAttributeOccurrences(attrNames: Collection<String>) {
        attrNames.forEach { it -> addRmAttributeOccurrence(it) }
    }

    fun merge(other: RmClassStatistics) {
        require(other.rmClassName == rmClassName) { "other.rm_class_name.same_string (rm_class_name)" }
        rmClassCount += other.rmClassCount
        other.rmAttributes.forEach { (attrName, count) -> rmAttributes[attrName] = (rmAttributes[attrName] ?: 0) + count }
        isArchetypeRootClass = isArchetypeRootClass || other.isArchetypeRootClass
    }

    // ---------------- Duplication ----------------

    fun deepCopy(): RmClassStatistics =
        RmClassStatistics(rmClassName, isArchetypeRootClass).also { it ->
            it.rmClassCount = rmClassCount
            it.rmAttributes.putAll(rmAttributes)
        }
}
