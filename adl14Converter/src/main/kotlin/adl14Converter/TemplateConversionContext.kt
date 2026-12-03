package org.splashform.adl14Converter

import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.terminology.TerminologyAccess

/**
 * What the converters of the templates of a repository (OET, [OetTemplateConverter]; Archetype
 * Designer `.t.json`, [AdJsonTemplateConverter]) share: the conversions of the repository's
 * archetypes ([archetypes], by ADL 1.4 id, e.g. `openEHR-EHR-CLUSTER.address.v1`), how an
 * archetype is found by id ([resolve]), and the names of the templates and overlays made, unique
 * in the repository ([reserveTemplateNames], [overlayConceptId]).
 */
class TemplateConversionContext(archetypes: Map<String, Adl14Conversion>, terminologyAccess: TerminologyAccess?) {

    companion object {
        const val TEMPLATE_CONCEPT_PREFIX: String = "t_"

        /** The longest and shortest a part of the concept id of an overlay may be, shortened (see [shortened]). */
        const val SHORTENED_MAX: Int = 20
        const val SHORTENED_MIN: Int = 10

        private val VERSION_REGEX: Regex = Regex("""\.v([0-9]+)$""")

        /**
         * [id] (a concept id) shortened for the concept id of an overlay: whole, if at most
         * [SHORTENED_MAX] characters; else cut before its last underscore or dash that leaves
         * from [SHORTENED_MIN] to [SHORTENED_MAX] characters (`heart_failure_clinic_first_visit_summary`:
         * `heart_failure_clinic`); else cut at [SHORTENED_MAX].
         */
        fun shortened(id: String): String {
            if (id.length <= SHORTENED_MAX) return id
            val cut = (SHORTENED_MAX downTo SHORTENED_MIN).firstOrNull { it -> id[it] == '_' || id[it] == '-' } ?: SHORTENED_MAX
            return id.substring(0, cut)
        }

        /**
         * The concept id of a template named [name], e.g. `t_vital_signs`; letters with accents
         * as their base letters (`å`: `a`), other characters as underscores.
         */
        fun conceptId(name: String): String {
            val ascii = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            return TEMPLATE_CONCEPT_PREFIX + ascii.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
        }
    }

    val archetypes: Map<String, Adl14Conversion> = archetypes

    val terminologyAccess: TerminologyAccess? = terminologyAccess

    /** The mapping of the terminology ids of coded terms; its warnings go to a log of its own. */
    val terminologyIds: Adl14TerminologyIds = Adl14TerminologyIds(terminologyAccess, Adl14ConversionMessages())

    /** The ADL 1.4 ids of the archetypes, by id without version, newest last. */
    private val versions: Map<String, List<String>> = archetypes.keys.groupBy { it -> it.replace(VERSION_REGEX, "") }
        .mapValues { (_, ids) -> ids.sortedBy { it -> VERSION_REGEX.find(it)?.groupValues?.get(1)?.toInt() ?: 0 } }

    /**
     * The number of overlays made with each concept id (by qualified RM class), over all the
     * templates converted, so that the ids of overlays are unique in the repository.
     */
    private val overlayCounts: MutableMap<String, Int> = mutableMapOf()

    /** The concept ids of the templates of the repository (see [reserveTemplateNames]), which overlays may not take. */
    private val templateConceptIds: MutableSet<String> = mutableSetOf()

    /** The conversion of the archetype [id], else of its newest major version (with a warning); null if none. */
    fun resolve(id: String, messages: Adl14ConversionMessages): Adl14Conversion? {
        archetypes[id]?.let { it -> return it.takeIf { c -> c.archetype != null } }
        val newest = versions[id.replace(VERSION_REGEX, "")]?.lastOrNull { it -> archetypes[it]?.archetype != null } ?: return null
        messages.warning("archetype $id not found; using $newest")
        return archetypes[newest]
    }

    /**
     * Reserve the concept ids of the templates named [names] (the names of the templates of the
     * repository, e.g. `Symptom sign screening`: `t_symptom_sign_screening`), so that no overlay,
     * of any template, has the id of a template.
     */
    fun reserveTemplateNames(names: Collection<String>) {
        names.mapTo(templateConceptIds) { it -> conceptId(it) }
    }

    /**
     * The concept id of a new overlay of the archetype [archetypeId] in the template whose concept
     * id is [templateConceptId]: the template prefix, the template's concept id (without its
     * prefix) and the archetype's, each shortened (see [shortened]), joined by a dash, e.g.
     * `t_heart_failure_clinic-reason_for_encounter`; then numbered (`_2`, `_3`, ...) for the next
     * overlays with the same id, in any template; skipping any id of an archetype or a template
     * of the repository.
     */
    fun overlayConceptId(templateConceptId: String, archetypeId: ArchetypeHrid): String {
        val base = TEMPLATE_CONCEPT_PREFIX + shortened(templateConceptId.removePrefix(TEMPLATE_CONCEPT_PREFIX)) + "-" + shortened(archetypeId.conceptId)
        val key = "${archetypeId.qualifiedRmClass}.$base"
        while (true) {
            val n = (overlayCounts[key] ?: 0) + 1
            overlayCounts[key] = n
            val conceptId = base + (if (n > 1) "_$n" else "")
            if (versions["${archetypeId.qualifiedRmClass}.$conceptId"] == null && conceptId !in templateConceptIds)
                return conceptId
        }
    }
}
