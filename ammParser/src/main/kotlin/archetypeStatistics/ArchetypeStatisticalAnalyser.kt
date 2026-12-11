package org.splashform.archetypeStatistics

import org.splashform.amm2Validator.ArchetypePathAnalyser
import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CIterator
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.bmmModel.metaModel.model.BmmModel

/**
 * Statistical analyser of an archetype: generates an [ArchetypeStatisticalReport] of [target]
 * (normally in differential form), with respect to its flat parent [flatParent] if it is
 * specialised. Converted from the Eiffel `ARCHETYPE_STATISTICAL_ANALYSER` (`make` and
 * `make_specialised` are merged, with a nullable [flatParent]).
 *
 * Not converted: the `C_DOMAIN_TYPE` case of node analysis (`constrained_rm_attributes`), since
 * the AOM here has no domain types.
 */
class ArchetypeStatisticalAnalyser(target: Archetyped, flatParent: Archetyped?, refModel: BmmModel) {

    init {
        require(flatParent == null || flatParent.isFlat) { "a_flat_parent.is_flat" }
    }

    // ---------------- Access ----------------

    /** The archetype analysed, normally in differential form. */
    val target: Archetyped = target

    /** The flat parent of [target], if it is specialised. */
    val flatParent: Archetyped? = flatParent

    /** Reference model of [target]. */
    val refModel: BmmModel = refModel

    val stats: ArchetypeStatisticalReport = ArchetypeStatisticalReport(refModel)

    // ---------------- Commands ----------------

    fun analyse() {
        // add archetype-level counts
        val terminology = target.terminology
        stats.incrementArchetypeMetric(terminology.idCodes.size, ArchetypeStatisticalDefinitions.ID_CODE_COUNT)
        stats.incrementArchetypeMetric(terminology.valueCodes.size, ArchetypeStatisticalDefinitions.AT_CODE_COUNT)
        stats.incrementArchetypeMetric(terminology.valueSetCodes.size, ArchetypeStatisticalDefinitions.AC_CODE_COUNT)
        terminology.termBindings.values.forEach { bindings ->
            bindings.keys.forEach { key ->
                val metricName = when {
                    Adl2TermCodeTools.isIdCode(key) -> ArchetypeStatisticalDefinitions.ID_CODE_BINDINGS_COUNT
                    Adl2TermCodeTools.isValueSetCode(key) -> ArchetypeStatisticalDefinitions.AC_CODE_BINDINGS_COUNT
                    else -> ArchetypeStatisticalDefinitions.AT_CODE_BINDINGS_COUNT
                }
                stats.incrementArchetypeMetric(1, metricName)
            }
        }

        // add node-level counts
        totalNodeCount = 0
        locatableNodeCount = 0
        dataValueNodeCount = 0
        CIterator(target.definition).doAllOnEntry { node, _ -> nodeEnter(node) }
        stats.archetypeMetricsItem(ArchetypeStatisticalDefinitions.ARCHETYPABLE_NODE_COUNT).update(locatableNodeCount)
        stats.archetypeMetricsItem(ArchetypeStatisticalDefinitions.ARCHETYPE_DATA_VALUE_NODE_COUNT).update(dataValueNodeCount)
        stats.archetypeMetricsItem(ArchetypeStatisticalDefinitions.OBJECT_NODE_COUNT).update(totalNodeCount)
    }

    // ---------------- Implementation ----------------

    /** Count of nodes in [target]. */
    private var totalNodeCount: Int = 0

    /** Count of nodes inheriting from the archetype parent class (e.g. `LOCATABLE`). */
    private var locatableNodeCount: Int = 0

    /** Count of nodes inheriting from the archetype data value parent class (e.g. `DATA_VALUE`). */
    private var dataValueNodeCount: Int = 0

    private fun nodeEnter(node: ArchetypeConstraint) {
        if (node is CObject) {
            // capture total node count
            totalNodeCount++

            // capture LOCATABLE / DATA_VALUE node counts
            when {
                ArchetypeStatisticalDefinitions.conformsTo(refModel, node.rmTypeName, stats.archetypeParentClass) ->
                    locatableNodeCount++

                ArchetypeStatisticalDefinitions.conformsTo(refModel, node.rmTypeName, stats.archetypeDataValueParentClass) ->
                    dataValueNodeCount++
            }

            // capture node specific info
            val statAccums = mutableListOf<RmClassStatistics>()
            val classStatAccum = RmClassStatistics(node.rmTypeName, node.isRoot)
            statAccums.add(classStatAccum)
            if (node is CComplexObject)
                node.attributes.forEach { ca ->
                    when {
                        !ca.hasDifferentialPath ->
                            classStatAccum.addRmAttributeOccurrence(ca.rmAttributeName)

                        // a constraint at a path, as found in specialised archetypes: it is an
                        // attribute of a different RM object type
                        flatParent != null ->
                            attributeOwnerInFlatParent(flatParent, ca.rmAttributePath)?.let { (coTypeName, isRoot) ->
                                statAccums.add(RmClassStatistics(coTypeName, isRoot).also { it -> it.addRmAttributeOccurrence(ca.rmAttributeName) })
                            }
                    }
                }
            statAccums.forEach { it -> stats.addRmClassStats(it) }
        }
    }

    /**
     * The RM type name of the object owning the attribute at the differential [attributePath] in
     * [flatParent], and whether it is a root, or null if it can't be determined. The Eiffel
     * original assumes the path is valid at the parent's level, and in the RM.
     */
    private fun attributeOwnerInFlatParent(flatParent: Archetyped, attributePath: String): Pair<String, Boolean>? {
        val apa = ArchetypePathAnalyser.makeFromString(attributePath)
        val parentLevel = flatParent.specialisationDepth
        val pathInFlat = if (apa.isPhantomPathAtLevel(parentLevel)) attributePath else apa.pathAtLevel(parentLevel)
        val result = when {
            flatParent.hasAttributePath(pathInFlat) -> {
                val ownerObject = checkNotNull(flatParent.attributeAtPath(pathInFlat).parent) { "attribute at $pathInFlat has no parent" }
                ownerObject.rmTypeName to ownerObject.isRoot
            }

            refModel.hasPropertyPath(target.definition.rmTypeName, pathInFlat) ->
                refModel.classAtPath(target.definition.rmTypeName, pathInFlat).name to false

            else -> null
        }
        return result
    }
}
