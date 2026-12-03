package org.splashform.adl14Converter

import org.splashform.adl14Coding.Adl14CodeRestorer
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.amm2Comparator.ArchetypeComparator
import org.splashform.aom2.model.archetype.Archetype
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.archetype.MultiplicityInterval
import org.splashform.aom2.model.archetype.RmOverlay
import org.splashform.aom2.model.archetype.RmVisibility
import org.splashform.aom2.model.archetype.Template
import org.splashform.aom2.model.archetype.TemplateOverlay
import org.splashform.aom2.model.archetype.VisibilityType
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.aom2.model.terminology.ArchetypeTerm
import org.splashform.aom2.common.Adl2SyntaxDefinitions
import org.splashform.aom2.serialiser.ArchetypeAdl2Serialiser
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.grammarUtils.logger.CompileStatusReporter
import org.splashform.resource.ResourceDescription
import org.splashform.resource.ResourceDescriptionItem
import org.splashform.terminology.TerminologyAccess

/** The result of converting an OET template: the template and its overlays, with ADL 2 codes, and their code maps. */
class OetConversion(template: Template?, overlays: List<TemplateOverlay>, codeMaps: Map<String, List<Map<String, String>>>,
                    messages: Adl14ConversionMessages) {

    /** The template (differential); null if it could not be converted (see [messages]). */
    val template: Template? = template

    val overlays: List<TemplateOverlay> = overlays

    /** The code maps (ADL 2 to ADL 1.4) of each artefact (template, overlays), with those of their parents. */
    val codeMaps: Map<String, List<Map<String, String>>> = codeMaps

    val messages: Adl14ConversionMessages = messages

    /** The template in legacy ADL 2 (ADL 1.4 codes), followed by its overlays, each after a divider line. */
    fun legacyAdl2(): String? {
        val result = template ?: return null
        val serialiser = ArchetypeAdl2Serialiser()
        val text = buildString {
            append(serialiser.serialise(result))
            overlays.forEach { overlay ->
                append(Adl2SyntaxDefinitions.SOURCE_TEMPLATE_OVERLAY_DIVIDER)
                append(serialiser.serialise(overlay, result.originalLanguage))
            }
        }
        val restorer = Adl14CodeRestorer(null)
        val restored = restorer.restoreAdl(text, codeMaps)
        restorer.unrestoredCodes.values.flatten().takeIf { it -> it.isNotEmpty() }?.let { it ->
            messages.warning("ADL 1.4 codes not restored: ${it.joinToString()}")
        }
        return restored
    }
}

/**
 * Converts OET templates ([OetTemplate]) to ADL 2 templates, with an overlay for each archetype
 * included and constrained by the template (Task17), on the conversions of the archetypes of
 * the repository ([archetypes], by ADL 1.4 id, e.g. `openEHR-EHR-CLUSTER.address.v1`). An
 * overlay is named after the template and the archetype it specialises, both shortened:
 * `openEHR-EHR-EVALUATION.t_heart_failure_clinic-reason_for_encounter.v1.0.0`, numbered (`_2`,
 * `_3`, ...) for the next overlays with the same name in the repository (see [overlayConceptId]).
 *
 * Each artefact (the template, specialising the template's root archetype, and each overlay,
 * specialising an included archetype) is made by applying the template's rules and inclusions
 * to a copy of the saved (flat) form of its archetype, one specialisation level deeper, then
 * differentiating it from that archetype with the comparator:
 *
 *  - an archetype is found by its id, else (an out-of-date version) by the newest major version
 *    of the repository, with a warning; an inclusion of an archetype not found is left out, with
 *    an error (the template is still converted);
 *  - a rule whose path is not found is dropped, with a warning;
 *  - `max`/`min` give the occurrences of the node (`max="0"`: a prohibition);
 *  - a `name` gives the node a specialised node id, with the name as its term; with `clone`, a
 *    copy of the node is added after it, with a specialised node id and the name as its term;
 *    paths with name predicates (`[at0001 and name/value='X']`) refer to these nodes;
 *  - an inclusion becomes a `use_archetype` node in the attribute of the slot at its path (with
 *    an id specialising the slot's), or at the attribute at its path (with a new id), of the
 *    archetype or, if the template constrains it, of its overlay;
 *  - `hide_on_form` gives an `rm_visibility` setting (`hide`) of the template, at the path of
 *    the node from the template's root;
 *  - `default` becomes the default value of the data value of the node: on its primitive
 *    constraint (`; = value`), or of the data value object (`.default matches {...}`) (see
 *    [OetConstraints]); one that fits no data value of the node is dropped, with a warning; one
 *    malformed, or not allowed by its constraint, is dropped, with an error.
 *
 * The template and its overlays are in the template's original language only.
 */
class OetTemplateConverter(archetypes: Map<String, Adl14Conversion>, terminologyAccess: TerminologyAccess?) {

    companion object {
        const val TEMPLATE_VERSION: String = "1.0.0"
        const val TEMPLATE_CONCEPT_PREFIX: String = "t_"

        /** The use of a template whose OET description has none. */
        const val DEFAULT_USE: String = "See purpose"
        private val VERSION_REGEX: Regex = Regex("""\.v([0-9]+)$""")
        private val NAME_PREDICATE_REGEX: Regex = Regex("""^(at[0-9.]+)\s+and\s+name/value\s*=\s*'([^']*)'$""")
        private val SEGMENT_REGEX: Regex = Regex("""/([a-zA-Z_][a-zA-Z0-9_]*)(?:\[([^\]]*)\])?""")

        /** The longest and shortest a part of the concept id of an overlay may be, shortened (see [shortened]). */
        const val SHORTENED_MAX: Int = 20
        const val SHORTENED_MIN: Int = 10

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

        /** The concept id of a template named [name], e.g. `t_vital_signs`. */
        fun conceptId(name: String): String =
            TEMPLATE_CONCEPT_PREFIX + name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
    }

    private val archetypes: Map<String, Adl14Conversion> = archetypes

    private val terminologyAccess: TerminologyAccess? = terminologyAccess

    /** The mapping of the terminology ids of coded terms; its warnings go to a log of its own. */
    private val terminologyIds: Adl14TerminologyIds = Adl14TerminologyIds(terminologyAccess, Adl14ConversionMessages())

    /**
     * The number of overlays made of each archetype (by qualified RM class and concept id), over
     * all the templates converted, so that the ids of overlays are unique in the repository.
     */
    private val overlayCounts: MutableMap<String, Int> = mutableMapOf()

    /** The concept ids of the templates of the repository (see [reserveTemplateNames]), which overlays may not take. */
    private val templateConceptIds: MutableSet<String> = mutableSetOf()

    /**
     * Reserve the concept ids of the templates named [names] (the names of the OET templates of
     * the repository, e.g. `Symptom sign screening`: `t_symptom_sign_screening`), so that no
     * overlay, of any template, has the id of a template.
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
    private fun overlayConceptId(templateConceptId: String, archetypeId: ArchetypeHrid): String {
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

    /** The ADL 1.4 ids of the archetypes, by id without version, newest last. */
    private val versions: Map<String, List<String>> = archetypes.keys.groupBy { it -> it.replace(VERSION_REGEX, "") }
        .mapValues { (_, ids) -> ids.sortedBy { it -> VERSION_REGEX.find(it)?.groupValues?.get(1)?.toInt() ?: 0 } }

    fun convert(oet: OetTemplate): OetConversion {
        val messages = Adl14ConversionMessages()
        val root = resolve(oet.definition.archetypeId, messages)
        if (root?.archetype == null) {
            messages.error("root archetype ${oet.definition.archetypeId} not found in any version")
            return OetConversion(null, emptyList(), emptyMap(), messages)
        }
        return try {
            TemplateBuild(oet, root, messages).run()
        } catch (e: IllegalArgumentException) {
            messages.error("not converted: ${e.message} (${e.stackTrace.firstOrNull()})")
            OetConversion(null, emptyList(), emptyMap(), messages)
        } catch (e: IllegalStateException) {
            messages.error("not converted: ${e.message} (${e.stackTrace.firstOrNull()})")
            OetConversion(null, emptyList(), emptyMap(), messages)
        }
    }

    /** The conversion of the archetype [id], else of its newest major version (with a warning); null if none. */
    private fun resolve(id: String, messages: Adl14ConversionMessages): Adl14Conversion? {
        archetypes[id]?.let { it -> return it.takeIf { c -> c.archetype != null } }
        val newest = versions[id.replace(VERSION_REGEX, "")]?.lastOrNull { it -> archetypes[it]?.archetype != null } ?: return null
        messages.warning("archetype $id not found; using $newest")
        return archetypes[newest]
    }

    // ---- One template ----

    /** The conversion of the template [oet], whose root archetype's conversion is [root]. */
    private inner class TemplateBuild(oet: OetTemplate, root: Adl14Conversion, messages: Adl14ConversionMessages) {

        private val oet: OetTemplate = oet

        private val root: Adl14Conversion = root

        private val messages: Adl14ConversionMessages = messages

        private val language: String = oet.description.otherDetails["original_language"]?.substringAfterLast("::")
            ?: root.archetype!!.originalLanguage

        private val conceptId: String = conceptId(oet.name)

        private val overlays: MutableList<TemplateOverlay> = mutableListOf()

        private val codeMaps: MutableMap<String, List<Map<String, String>>> = linkedMapOf()

        /** The template's rm_overlay, with paths from its root. */
        private val rmOverlay: RmOverlay = RmOverlay()

        /** The counter of the new codes of the template and its overlays, so that no two are the same (e.g. in the OPT). */
        private val codeCounter: Adl14CodeCounter = Adl14CodeCounter()

        fun run(): OetConversion {
            val rootArchetype = root.archetype!!
            val templateId = "${rootArchetype.archetypeId.qualifiedRmClass}.$conceptId.v$TEMPLATE_VERSION"
            val diff = build(oet.definition, root, templateId, "") ?: return OetConversion(null, emptyList(), emptyMap(), messages)
            val template = Template.makeFromOther(diff)
            template.description = description(rootArchetype)
            template.translations.clear()
            template.rmOverlay = rmOverlay.takeIf { it -> !it.isEmpty }
            template.setOverlays(overlays.map { it -> it.archetypeId.physicalId })
            return OetConversion(template, overlays, codeMaps, messages)
        }

        /**
         * The differential form of the artefact [artefactId] for [inclusion] (of the archetype
         * converted in [conversion]), whose root is at [pathPrefix] from the template's root;
         * null (reported) if the comparator found it invalid.
         */
        private fun build(inclusion: OetInclusion, conversion: Adl14Conversion, artefactId: String, pathPrefix: String): AuthoredArchetype? {
            val parent = conversion.archetype!!
            val rmModel = ArchetypeEnv.modelForArchetypeId(parent.archetypeId)
            val depth = parent.specialisationDepth + 1
            val usedCodes = conversion.lineageCodeMaps.flatMap { it -> it.values }.toSet()
            val codes = Adl14Codes(usedCodes, depth, codeCounter)
            val child = parent.deepCopy()
            child.archetypeId = ArchetypeHrid.makeFromString(artefactId)
            child.parentArchetypeId = parent.archetypeId.physicalId
            child.terminology.reduceLanguagesTo(setOf(language))
            child.rmOverlay = null

            // the root, a specialisation of the archetype's
            val rootCode = Adl2TermCodeTools.newRootIdCodeAtLevel(depth)
            val parentConcept = parent.terminology.conceptCode
            val parentRootTerm = parent.terminology.termDefinitions[language]?.get(parentConcept)
            child.definition.setRootNodeId(rootCode)
            child.terminology.setConceptCode(rootCode)
            val rootText = if (artefactId.contains(".$conceptId.")) oet.name else inclusion.name ?: inclusion.conceptName ?: parentRootTerm?.text ?: ""
            child.terminology.termDefinitions.getOrPut(language) { linkedMapOf() }[rootCode] =
                ArchetypeTerm.makeAll(rootCode, rootText, parentRootTerm?.description ?: rootText)
            codes.register(rootCode, "at0000" + ".1".repeat(depth))

            val context = ArtefactContext(child, conversion, codes, rmModel)
            // renames and clones first, since other rules (and inclusions) may refer to the nodes they make by name
            inclusion.rules.filter { it -> it.name != null }.forEach { it -> context.applyName(it) }
            inclusion.rules.forEach { it -> context.applyRule(it) }
            val roots = inclusion.inclusions.mapNotNull { it -> context.include(it)?.let { root -> Pair(it, root) } }

            // the paths from the template's root, now that the nodes have their ids
            context.hidden.forEach { node -> rmOverlay.rmVisibility[pathPrefix + node.path] = RmVisibility(VisibilityType.HIDE, null) }
            roots.forEach { (sub, arRoot) ->
                val subConversion = context.resolved[sub] ?: return@forEach
                if (sub.hasConstraints) {
                    val overlayId = arRoot.archetypeRef.removeSuffix(".v" + TEMPLATE_VERSION.substringBefore(".")) + ".v$TEMPLATE_VERSION"
                    build(sub, subConversion, overlayId, pathPrefix + arRoot.path)?.let { diff ->
                        overlays.add(TemplateOverlay.makeAll(diff.archetypeId, diff.parentArchetypeId, diff.definition, null, diff.terminology))
                    }
                }
                if (sub.hideOnForm)
                    rmOverlay.rmVisibility[pathPrefix + arRoot.path] = RmVisibility(VisibilityType.HIDE, null)
            }

            child.setGeneratedFlat()
            child.isValid = true
            child.rebuild()
            codeMaps[artefactId] = listOf(codes.codeMap) + conversion.lineageCodeMaps
            val reporter = CompileStatusReporter(artefactId)
            val diff = try {
                ArchetypeComparator.differential(parent, child, rmModel, false, reporter)
            } catch (e: IllegalArgumentException) {
                messages.error("$artefactId: not differentiated: ${e.message}")
                null
            }
            reporter.statuses.values.flatten().forEach { it -> messages.error("$artefactId: ${it.message}") }
            return diff
        }

        /** The description of the template, from the OET description; the copyright etc. of the root archetype. */
        private fun description(rootArchetype: AuthoredArchetype): ResourceDescription {
            val d = oet.description
            val result = ResourceDescription(d.originalAuthor["name"] ?: ResourceDescription.DEFAULT_ORIGINAL_AUTHOR, language)
            d.originalAuthor.forEach { (k, v) -> if (v.isNotEmpty()) result.putOriginalAuthorItem(k, v) }
            d.lifecycleState?.let { it -> result.setLifecycleState(it) }
            d.otherDetails.filter { (k, v) -> v.isNotEmpty() && k !in IGNORED_OTHER_DETAILS }.forEach { (k, v) -> result.putOtherDetailsItem(k, v) }
            result.putConversionDetailsItem("source", "OET template ${oet.id} (${oet.name})")
            result.putConversionDetailsItem("tool", Adl14ArchetypeConverter.TOOL_NAME)
            rootArchetype.description.copyright.takeIf { it -> it.isNotEmpty() }?.let { it -> result.setCopyright(it) }
            val item = ResourceDescriptionItem(language, d.purpose ?: oet.name)
            // a template must have a use (VDTE, non-draft version); OET templates often have none
            item.setUse(d.use ?: DEFAULT_USE)
            d.misuse?.let { it -> item.setMisuse(it) }
            d.keywords.distinct().forEach { it -> item.addKeyword(it) }
            result.addDetail(item)
            return result
        }

        /** The application of the rules and inclusions of one inclusion to [child], the flat form of its artefact being made. */
        private inner class ArtefactContext(child: AuthoredArchetype, conversion: Adl14Conversion, codes: Adl14Codes, rmModel: BmmModel) {

            val child: AuthoredArchetype = child

            val conversion: Adl14Conversion = conversion

            val codes: Adl14Codes = codes

            val rmModel: BmmModel = rmModel

            /** The conversion of the value constraints of rules. */
            private val constraints: OetConstraints = OetConstraints(child, codes, rmModel, language, terminologyIds, terminologyAccess,
                { code -> legacyCode(code) }, { code -> adl2ValueCode(code) }, { text -> warn(text) }, { text -> error(text) })

            /** The nodes hidden (`hide_on_form`). */
            val hidden: MutableList<CObject> = mutableListOf()

            /** The conversions of the archetypes of the inclusions made. */
            val resolved: MutableMap<OetInclusion, Adl14Conversion> = mutableMapOf()

            /** The nodes named by renames and clones, by the ADL 2 code of the node renamed or cloned and the name. */
            private val named: MutableMap<Pair<String, String>, CObject> = mutableMapOf()

            private val artefactId: String
                get() = child.archetypeId.physicalId

            // ---- Rules ----

            /** A rename, or with `clone`, a clone, of the node at the path of [rule]. */
            fun applyName(rule: OetRule) {
                val name = rule.name ?: return
                val node = findObject(rule.path) ?: return warnNotFound(rule)
                // a slot redefined in a specialisation keeps its node id (VDSSID), so can't be renamed or cloned
                if (node is ArchetypeSlot)
                    return warn("${rule.path}: slot not ${if (rule.isClone) "cloned" else "renamed"} (\"$name\"): a slot keeps its node id")
                val baseCode = node.nodeId
                val legacy = legacyCode(baseCode) ?: return warn("no ADL 1.4 code for $baseCode; ${rule.path} not renamed")
                val newCode = codes.newSpecialisedNodeId(legacy)
                val target = if (rule.isClone) {
                    val copy = node.deepCopy()
                    copy.setNodeId(newCode)
                    val attr = node.parent ?: return warn("${rule.path}: no attribute to clone into")
                    attr.putChildRight(copy, lastClone(attr, baseCode) ?: node)
                    copy
                } else {
                    node.setNodeId(newCode)
                    node
                }
                val baseTerm = child.terminology.termDefinitions[language]?.get(baseCode)
                child.terminology.termDefinitions.getOrPut(language) { linkedMapOf() }[newCode] =
                    ArchetypeTerm.makeAll(newCode, name, baseTerm?.description ?: name)
                named[Pair(baseCode, name)] = target
            }

            /** The last clone of the node [code] in [attr], so that clones are in the order of the rules. */
            private fun lastClone(attr: CAttribute, code: String): CObject? =
                attr.children.lastOrNull { it -> named.entries.any { (key, node) -> key.first == code && node === it } }

            /** The occurrences, visibility, constraints and default of [rule]. */
            fun applyRule(rule: OetRule) {
                val node = findObject(rule.path)
                if (node == null) {
                    // a rule on an attribute (a path not ending in a node)
                    val attr = if (rule.path.trimEnd().endsWith("]")) null else findAttribute(rule.path)
                    if (attr != null && rule.max == 0) {
                        attr.existence = MultiplicityInterval.makeProhibited()
                        return
                    }
                    if (rule.max != null || rule.min != null || rule.constraint != null || rule.hideOnForm || rule.name == null)
                        warnNotFound(rule)
                    return
                }
                if (rule.max != null || rule.min != null)
                    setOccurrences(node, rule.min, rule.max)
                if (rule.hideOnForm)
                    hidden.add(node)
                if (rule.constraint != null || rule.nameConstraint != null || rule.allowedEventType != null || rule.default != null)
                    constraints.apply(rule, node)
            }

            private fun setOccurrences(node: CObject, min: Int?, max: Int?) {
                val current = node.occurrences ?: node.effectiveOccurrences { type, attr ->
                    org.splashform.amm2Validator.AmmValidationContext.toAmmInterval(rmModel.propertyObjectMultiplicity(type, attr))
                }
                val upperUnbounded = max == null && current.upperUnbounded
                val upper = max ?: current.upper
                val lower = (min ?: current.lower).let { it -> if (!upperUnbounded) minOf(it, upper) else it }
                val occ = MultiplicityInterval(lower, upper, upperUnbounded)
                if (!node.validOccurrences(occ))
                    return warn("${node.path}: occurrences $occ not valid")
                node.setOccurrences(occ)
                // a prohibited node needs no content
                if (occ.upper == 0 && !occ.upperUnbounded)
                    (node as? CComplexObject)?.let { it ->
                        it.removeAllAttributes()
                        it.attributeTuples.clear()
                    }
            }

            // ---- Inclusions ----

            /** The `use_archetype` node made for [inclusion], if its archetype and path are found. */
            fun include(inclusion: OetInclusion): CArchetypeRoot? {
                val path = inclusion.path ?: return null
                // an inclusion prohibited (max 0) includes nothing
                if (inclusion.max == 0) return null
                val conversion = resolve(inclusion.archetypeId, messages)
                if (conversion?.archetype == null) {
                    // an error, since the template is converted without the archetype's content
                    error("included archetype ${inclusion.archetypeId} not found in any version; left out")
                    return null
                }
                val archetype = conversion.archetype!!
                // a slot (or other node) at a path ending in a coded node; else the attribute at the path
                val slot = if (path.trimEnd().endsWith("]")) findObject(path) else null
                val attr = if (slot != null) slot.parent else findOrCreateAttribute(path)
                if (attr == null) {
                    warn("inclusion of ${inclusion.archetypeId}: path $path not found; left out")
                    return null
                }
                val nodeId = slot?.let { it -> legacyCode(it.nodeId)?.let { legacy -> codes.newSpecialisedNodeId(legacy) } } ?: codes.newNodeId()
                val ref = if (inclusion.hasConstraints)
                    "${archetype.archetypeId.qualifiedRmClass}.${overlayConceptId(conceptId, archetype.archetypeId)}.v${TEMPLATE_VERSION.substringBefore(".")}"
                else
                    archetype.archetypeId.semanticId
                val arRoot = CArchetypeRoot(inclusion.rmType ?: archetype.archetypeId.rmClass, nodeId, ref)
                if (slot != null) attr.putChildRight(arRoot, lastAfter(attr, slot)) else attr.putChild(arRoot)
                if (inclusion.max != null || inclusion.min != null)
                    setOccurrences(arRoot, inclusion.min, inclusion.max)
                val text = inclusion.name ?: inclusion.conceptName ?: archetype.terminology.termDefinitions[archetype.originalLanguage]
                    ?.get(archetype.terminology.conceptCode)?.text ?: archetype.archetypeId.conceptId
                child.terminology.termDefinitions.getOrPut(language) { linkedMapOf() }[nodeId] = ArchetypeTerm.makeAll(nodeId, text, text)
                resolved[inclusion] = conversion
                return arRoot
            }

            /** The last archetype root after [slot] in [attr], so that fillers are in the order of the template. */
            private fun lastAfter(attr: CAttribute, slot: CObject): CObject {
                val index = attr.children.indexOf(slot)
                return attr.children.drop(index + 1).takeWhile { it -> it is CArchetypeRoot }.lastOrNull() ?: slot
            }

            // ---- Paths ----

            /** The object at the OET [path], with ADL 1.4 codes and name predicates; null if none. */
            fun findObject(path: String): CObject? {
                val adl2Path = adl2Path(path) ?: return null
                val definition = child.definition
                return if (adl2Path.isNotEmpty() && definition.hasObjectPath(adl2Path)) definition.objectAtPath(adl2Path) else null
            }

            /** The attribute at the OET [path]; null if none. */
            fun findAttribute(path: String): CAttribute? {
                val adl2Path = adl2Path(path) ?: return null
                val definition = child.definition
                return if (adl2Path.isNotEmpty() && definition.hasAttributePath(adl2Path)) definition.attributeAtPath(adl2Path) else null
            }

            /**
             * The attribute at the OET [path]; if the archetype doesn't constrain it (e.g. a
             * composition's `content`), it is added to the object it is of, if the RM has it.
             */
            fun findOrCreateAttribute(path: String): CAttribute? {
                findAttribute(path)?.let { it -> return it }
                val name = path.substringAfterLast("/")
                if (name.contains("[") || name.isEmpty()) return null
                val objectPath = path.substringBeforeLast("/")
                val obj = (if (objectPath.isEmpty()) child.definition else findObject(objectPath)) as? CComplexObject ?: return null
                if (!rmModel.hasTypeClassDefinition(obj.rmTypeName) || !rmModel.hasProperty(obj.rmTypeName, name)) return null
                val attr = if (rmModel.propertyDefinition(obj.rmTypeName, name).isContainer) CAttribute.makeMultiple(name) else CAttribute.makeSingle(name)
                obj.putAttribute(attr)
                return attr
            }

            /**
             * The OET [path] with ADL 2 node ids: the ADL 1.4 codes converted, and a code with a
             * name predicate replaced by that of the node named so (see [applyName]); null if a
             * named node is not found.
             */
            private fun adl2Path(path: String): String? = buildString {
                SEGMENT_REGEX.findAll(path).forEach { m ->
                    append("/").append(m.groupValues[1])
                    val predicate = m.groupValues[2].trim()
                    if (predicate.isEmpty()) return@forEach
                    val named = NAME_PREDICATE_REGEX.matchEntire(predicate)
                    val code = named?.groupValues?.get(1) ?: predicate
                    if (!Adl2TermCodeTools.isAdl14IdCode(code)) return null
                    val adl2Code = adl2NodeId(code)
                    val id = if (named != null) (this@ArtefactContext.named[Pair(adl2Code, named.groupValues[2])]?.nodeId ?: adl2Code) else adl2Code
                    append("[").append(id).append("]")
                }
            }

            /** The ADL 2 node id of the ADL 1.4 code [code] of the archetype: from its code maps, else converted. */
            private fun adl2NodeId(code: String): String =
                conversion.lineageCodeMaps.firstNotNullOfOrNull { map ->
                    map.entries.firstOrNull { it -> it.value == code && Adl2TermCodeTools.isIdCode(it.key) }?.key
                } ?: Adl2TermCodeTools.adl14IdCodeToAdl2IdCode(code)

            /** The ADL 2 value code of the ADL 1.4 code [code] of the archetype: from its code maps, else converted. */
            private fun adl2ValueCode(code: String): String =
                conversion.lineageCodeMaps.firstNotNullOfOrNull { map ->
                    map.entries.firstOrNull { it -> it.value == code && Adl2TermCodeTools.isValueCode(it.key) }?.key
                } ?: if (Adl2TermCodeTools.isAdl14ValueCode(code)) Adl2TermCodeTools.adl14ValueCodeToAdl2ValueCode(code) else code

            /** The ADL 1.4 code of the ADL 2 code [code], of the archetype or made here. */
            private fun legacyCode(code: String): String? =
                codes.codeMap[code] ?: conversion.lineageCodeMaps.firstNotNullOfOrNull { it -> it[code] }

            // ---- Messages ----

            private fun warnNotFound(rule: OetRule) {
                warn("rule path ${rule.path} not found in ${conversion.archetype?.archetypeId?.physicalId}; dropped")
            }

            private fun warn(text: String) {
                messages.warning("$artefactId: $text")
            }

            private fun error(text: String) {
                messages.error("$artefactId: $text")
            }
        }
    }

    private val IGNORED_OTHER_DETAILS: Set<String> = setOf("original_language", "MD5-CAM-1.0.1", "PARENT:MD5-CAM-1.0.1", "build_uid")
}
