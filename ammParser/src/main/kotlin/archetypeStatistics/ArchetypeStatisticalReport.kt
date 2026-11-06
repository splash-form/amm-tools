package org.splashform.archetypeStatistics

import org.splashform.bmmModel.definitions.BasicDefinitions
import org.splashform.bmmModel.metaModel.model.BmmModel

/**
 * Statistics of one archetype, or aggregated over the archetypes of a library based on the same
 * reference model: the archetype metrics, and the RM class statistics grouped by major base
 * class. Converted from the Eiffel `ARCHETYPE_STATISTICAL_REPORT`.
 */
class ArchetypeStatisticalReport(refModel: BmmModel) {

    // ---------------- Access ----------------

    val refModel: BmmModel = refModel

    /** Archetype parent class of the RM's AMM profile (e.g. `LOCATABLE`), or empty if none. */
    val archetypeParentClass: String = refModel.ammProfile?.archetypeParentClass ?: ""

    /** Archetype data value parent class of the RM's AMM profile (e.g. `DATA_VALUE`), or empty if none. */
    val archetypeDataValueParentClass: String = refModel.ammProfile?.archetypeDataValueParentClass ?: ""

    /** Archetype metrics (not relating to the RM), keyed by metric name. */
    val archetypeMetrics: MutableMap<String, StatisticalDatum> = linkedMapOf()

    /**
     * Statistics of all RM classes, keyed by class name, grouped by base class name, e.g.
     * `LOCATABLE`, `DATA_VALUE`, [ArchetypeStatisticalDefinitions.RM_PRIMITIVE_GROUP_KEY], or `Any`
     * for all other classes.
     */
    val rmGroupedClassTable: MutableMap<String, MutableMap<String, RmClassStatistics>> = linkedMapOf()

    fun archetypeMetricsItem(key: String): StatisticalDatum {
        require(key in ArchetypeStatisticalDefinitions.ARCHETYPE_METRIC_NAMES) { "Archetype_metric_names.has (a_key)" }
        return archetypeMetrics.getValue(key)
    }

    // ---------------- Initialisation ----------------

    /** The class table of the group of RM classes not otherwise grouped. */
    private val defaultRmClassTable: MutableMap<String, RmClassStatistics> = linkedMapOf()

    init {
        ArchetypeStatisticalDefinitions.ARCHETYPE_METRIC_NAMES.forEach { it -> archetypeMetrics[it] = StatisticalDatum(it) }

        // set up the RM class breakdown tables according to major base class groups, found in the
        // AMM profile ('LOCATABLE' and 'DATA_VALUE' or equivalents), plus a default table for the
        // other classes. Additionally create a primitive types table (for nodes that archetype RM
        // types like String, Integer etc), since this can always be detected. In the Eiffel
        // original, the default table is the archetype parent class table, if there is one, so
        // that e.g. CODE_PHRASE is reported as a LOCATABLE class; here it is always separate.
        if (archetypeParentClass.isNotEmpty())
            rmGroupedClassTable[archetypeParentClass] = linkedMapOf()
        if (archetypeDataValueParentClass.isNotEmpty())
            rmGroupedClassTable[archetypeDataValueParentClass] = linkedMapOf()
        rmGroupedClassTable[ArchetypeStatisticalDefinitions.RM_PRIMITIVE_GROUP_KEY] = linkedMapOf()
        rmGroupedClassTable[BasicDefinitions.ANY_TYPE_NAME] = defaultRmClassTable
    }

    // ---------------- Modification ----------------

    /** Add [statAccum] to the class table of its group, merging it with any statistics already there for its class. */
    fun addRmClassStats(statAccum: RmClassStatistics) {
        val className = statAccum.rmClassName
        val rmClassTable = when {
            ArchetypeStatisticalDefinitions.isPrimitiveType(refModel, className) ->
                rmGroupedClassTable.getValue(ArchetypeStatisticalDefinitions.RM_PRIMITIVE_GROUP_KEY)

            ArchetypeStatisticalDefinitions.conformsTo(refModel, className, archetypeParentClass) ->
                rmGroupedClassTable.getValue(archetypeParentClass)

            ArchetypeStatisticalDefinitions.conformsTo(refModel, className, archetypeDataValueParentClass) ->
                rmGroupedClassTable.getValue(archetypeDataValueParentClass)

            else -> defaultRmClassTable
        }
        val existing = rmClassTable[className]
        if (existing != null)
            existing.merge(statAccum)
        else
            rmClassTable[className] = statAccum
    }

    /** Add [value] to the archetype metric [metricName]. */
    fun incrementArchetypeMetric(value: Int, metricName: String) {
        require(archetypeMetrics.containsKey(metricName)) { "archetype_metrics.has (a_metric_name)" }
        archetypeMetrics.getValue(metricName).update(value)
    }

    /** Merge [other] into this report, creating aggregated statistics. */
    fun merge(other: ArchetypeStatisticalReport) {
        require(other.refModel === refModel) { "other.ref_model = ref_model" }

        // archetype metrics table
        other.archetypeMetrics.forEach { (key, datum) -> archetypeMetrics[key]?.merge(datum) }

        // RM class table
        other.rmGroupedClassTable.forEach { (groupKey, otherTable) ->
            val rmClassTable = rmGroupedClassTable[groupKey]
            if (rmClassTable != null)
                otherTable.forEach { (className, otherStats) ->
                    val existing = rmClassTable[className]
                    rmClassTable[className] = existing?.deepCopy()?.also { it -> it.merge(otherStats) } ?: otherStats.deepCopy()
                }
            else
                rmGroupedClassTable[groupKey] = otherTable.mapValuesTo(linkedMapOf()) { (_, stats) -> stats.deepCopy() }
        }
    }

    // ---------------- Duplication ----------------

    /** Duplicate with full copies of the statistics, but a reference copy of [refModel]. */
    fun duplicate(): ArchetypeStatisticalReport =
        ArchetypeStatisticalReport(refModel).also { it -> it.merge(this) }
}
