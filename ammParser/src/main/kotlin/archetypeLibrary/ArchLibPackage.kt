package org.splashform.archetypeLibrary

import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.bmmModel.definitions.BmmSyntaxDefinitions

/**
 * Descriptor of an archetype rm_package grouping node in the semantic tree, e.g. "openEHR-EHR",
 * "openEHR-EHR_EXTRACT", "openEHR-DEMOGRAPHIC" — separate hierarchies for archetypes that share
 * the same root RM class (e.g. `CLUSTER`) but are modelled for use in different compositional
 * hierarchies (an EHR composition vs. an EHR_EXTRACT vs. a DEMOGRAPHIC record). Converted from
 * the Eiffel `ARCH_LIB_PACKAGE`, with one change:
 *
 * Eiffel derives `qualified_name` from a `BMM_MODEL` — in the old BMM format there's exactly one
 * model per rm_package (e.g. `openEHR_EHR_1.0.3`), so the model itself names its rm_package.
 * This toolchain's BMM models are organised by architectural component instead
 * (`representation`, `foundation`, `domain-healthcare`, ...), and "ehr"/"ehr_extract" are just
 * sub-packages of a `domain-healthcare` model (or, eventually, "demographic" moved out of
 * `foundation`) — there's no model boundary corresponding to an rm_package at all (see
 * [ArchLibClass]'s class doc for the related change there). So [rmPublisher]/[rmPackage] here
 * are taken directly from the archetypes' own declared ids
 * ([org.splashform.aom2.model.archetype.ArchetypeHrid.rmPublisher]/`rmPackage`), discovered by
 * scanning the archetypes actually present rather than resolved against any BMM model/package
 * object — this grouping is a pure display/indexing label, not a structural claim about the RM.
 */
class ArchLibPackage(library: ArchetypeLibrary, rmPublisher: String, rmPackage: String) : ArchLibModelItem(library) {

    init {
        require(rmPublisher.isNotEmpty() && rmPackage.isNotEmpty())
        qualifiedName = ArchetypeHrid.makeQualifiedRmClassName(
            rmPublisher.split(BmmSyntaxDefinitions.NAMESPACE_DELIMITER).last(),rmPackage)
        name = rmPackage
        groupName = GROUP_NAME
    }

    companion object {
        private const val GROUP_NAME: String = "model_group"
    }
}
