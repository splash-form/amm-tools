package org.splashform.archetypeReporting

import org.splashform.aom2.model.terminology.ArchetypeTerminology

/**
 * An external terminology whose bindings are reported on, e.g. by [TerminologyArchetypeMapReport]
 * and [TemplateMissingCodesReport]; this replaces the hard-wired `loinc` terminology of the
 * Eiffel reports. Since terminology ids in archetypes vary (e.g. `SNOMED-CT`, `snomedct`), a
 * binding is looked up under any of [aliases], ignoring case.
 */
class BindingTerminology(name: String, reportIdPrefix: String, aliases: Set<String>) {

    companion object {
        val SNOMED_CT: BindingTerminology = BindingTerminology(
            "SNOMED CT", "Snomed",
            setOf("SNOMED-CT", "SNOMED_CT", "SNOMED CT", "SNOMEDCT", "SNOMED")
        )

        val LOINC: BindingTerminology = BindingTerminology("LOINC", "Loinc", setOf("LOINC", "LNC", "LNC205"))
    }

    // ---------------- Access ----------------

    /** Display name of the terminology. */
    val name: String = name

    /** Prefix of the ids of reports specific to this terminology, e.g. `Snomed`. */
    val reportIdPrefix: String = reportIdPrefix

    /** Terminology ids under which bindings to this terminology are found, in upper case. */
    val aliases: Set<String> = aliases.map { it -> it.uppercase() }.toSet()

    /** The binding of [key] in [terminology] to this terminology, or null if there is none. */
    fun binding(terminology: ArchetypeTerminology, key: String): String? =
        terminology.termBindings.entries
            .firstOrNull { (terminologyId, bindings) -> isAlias(terminologyId) && bindings.containsKey(key) }
            ?.value?.get(key)

    /** True if [key] has a binding in [terminology] to this terminology. */
    fun hasBinding(terminology: ArchetypeTerminology, key: String): Boolean = binding(terminology, key) != null

    /** True if [terminologyId] is an id of this terminology. */
    fun isAlias(terminologyId: String): Boolean = terminologyId.uppercase() in aliases
}
