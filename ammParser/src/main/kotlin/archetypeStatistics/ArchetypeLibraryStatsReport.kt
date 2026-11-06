package org.splashform.archetypeStatistics

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Statistics of the archetypes of a library based on one reference model (the "component"):
 * the archetype metrics and the RM class breakdown. Converted from the Eiffel
 * `ARCHETYPE_LIBRARY_STATISTICS`, with the addition of [rmClassGroups], which the Eiffel only
 * displayed in the GUI.
 */
@Serializable
data class ArchetypeLibraryStatistics(
    @SerialName("library_name") val libraryName: String,
    /** Id of the RM schema, e.g. `openehr_rm_1.1.0`. */
    @SerialName("component_name") val componentName: String,
    /** Archetype metrics, keyed by metric name. */
    @SerialName("model_statistics") val modelStatistics: Map<String, ReportedStatisticalDatum>,
    /** Statistics of RM classes, keyed by class name, grouped by base class name (see [ArchetypeStatisticalReport.rmGroupedClassTable]). */
    @SerialName("rm_class_groups") val rmClassGroups: Map<String, Map<String, ReportedRmClassStatistics>>
) {
    companion object {
        /** Statistics of the library [libraryName] made from [report]. */
        fun make(libraryName: String, componentName: String, report: ArchetypeStatisticalReport): ArchetypeLibraryStatistics =
            ArchetypeLibraryStatistics(
                libraryName,
                componentName,
                report.archetypeMetrics.mapValues { (_, datum) -> datum.asReportItem() },
                report.rmGroupedClassTable.mapValues { (_, classTable) ->
                    classTable.toSortedMap().mapValues { (_, classStats) -> ReportedRmClassStatistics.make(classStats) }
                }
            )
    }
}

/** Reported form of an [RmClassStatistics]. */
@Serializable
data class ReportedRmClassStatistics(
    /** Occurrences of the class. */
    @SerialName("rm_class_count") val rmClassCount: Int,
    @SerialName("is_archetype_root_class") val isArchetypeRootClass: Boolean,
    /** Occurrences of the constrained attributes of the class, keyed by attribute name. */
    @SerialName("rm_attributes") val rmAttributes: Map<String, Int>
) {
    companion object {
        fun make(stats: RmClassStatistics): ReportedRmClassStatistics =
            ReportedRmClassStatistics(stats.rmClassCount, stats.isArchetypeRootClass, stats.rmAttributes.toSortedMap())
    }
}

/**
 * Statistical report of an archetype library: the compilation statistics, the terminology
 * bindings, and the statistics of each RM ("model") of the library. Converted from the Eiffel
 * `ARCHETYPE_LIBRARY_STATS_REPORT`, with the addition of [terminologyBindings].
 */
@Serializable
data class ArchetypeLibraryStatsReport(
    val id: String,
    @SerialName("library_name") val libraryName: String,
    /** Library metrics, keyed by metric name. */
    @SerialName("compilation_statistics") val compilationStatistics: Map<String, Int>,
    /** Qualified names of archetypes with bindings to each terminology, keyed by terminology id. */
    @SerialName("terminology_bindings") val terminologyBindings: Map<String, List<String>>,
    /** Statistics of each model, keyed by RM schema id. */
    @SerialName("models_reports") val modelsReports: Map<String, ArchetypeLibraryStatistics>
) {
    companion object {
        const val REPORT_ID: String = "Arch_lib_stats_report"
    }
}
