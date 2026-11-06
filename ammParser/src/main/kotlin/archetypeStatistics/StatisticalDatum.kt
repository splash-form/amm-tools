package org.splashform.archetypeStatistics

import kotlinx.serialization.Serializable

/**
 * A statistical datum, accumulated over a population of artefacts (e.g. archetypes). Converted
 * from the Eiffel `STATISTICAL_DATUM`.
 */
class StatisticalDatum(name: String) {

    // ---------------- Access ----------------

    /** Name of this datum. */
    val name: String = name

    /** Population of artefacts over which measured. */
    var population: Int = 0
        private set

    /** Total number of occurrences of this datum across the population. */
    var total: Int = 0
        private set

    /** Minimum non-zero number of occurrences of this datum across the population. */
    var minimum: Int = 0
        private set

    /** Maximum number of occurrences of this datum across the population. */
    var maximum: Int = 0
        private set

    /** Average number of occurrences across the population, truncated to an integer as in the Eiffel original. */
    val average: Int
        get() = if (population > 0) total / population else 0

    // ---------------- Modification ----------------

    /** Add a measurement of [aTotal] occurrences in one more artefact of the population. */
    fun update(aTotal: Int) {
        population++
        total += aTotal
        minimum = if (minimum == 0) aTotal else minOf(minimum, aTotal)
        maximum = maxOf(maximum, aTotal)
    }

    /**
     * Merge [other] into this datum. Unlike the Eiffel original, a zero (i.e. unset) [minimum]
     * takes the minimum of [other], rather than staying zero.
     */
    fun merge(other: StatisticalDatum) {
        population += other.population
        total += other.total
        minimum = when {
            minimum == 0 -> other.minimum
            other.minimum == 0 -> minimum
            else -> minOf(minimum, other.minimum)
        }
        maximum = maxOf(maximum, other.maximum)
    }

    // ---------------- Duplication ----------------

    fun deepCopy(): StatisticalDatum =
        StatisticalDatum(name).also { it ->
            it.population = population
            it.total = total
            it.minimum = minimum
            it.maximum = maximum
        }

    // ---------------- Conversion ----------------

    fun asReportItem(): ReportedStatisticalDatum = ReportedStatisticalDatum(name, total, minimum, maximum, average)
}

/** Reported form of a [StatisticalDatum]. Converted from the Eiffel `REPORTED_STATISTICAL_DATUM`. */
@Serializable
data class ReportedStatisticalDatum(
    /** Name of this datum. */
    val name: String,
    /** Total number of occurrences of this datum across the population. */
    val total: Int,
    /** Minimum non-zero number of occurrences of this datum across the population. */
    val minimum: Int,
    /** Maximum number of occurrences of this datum across the population. */
    val maximum: Int,
    /** Average number of occurrences of this datum across the population. */
    val average: Int
)
