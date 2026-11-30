package org.splashform.amm2Comparator

import org.splashform.amm2Flattener.ArchetypeFlattener
import org.splashform.aom2.common.AdlMessages
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CIterator
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.constraint.SpecialisationStatus
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.grammarUtils.logger.CompileStatusReporter

/**
 * Generates the differential form of a flat specialised archetype, with respect to the flat
 * form of its parent: the inverse of [org.splashform.amm2Flattener.ArchetypeFlattener], such that
 * flattening the result onto the flat parent gives the flat child again. Used to make
 * differential archetypes from archetypes authored or converted in flat form (e.g. from
 * ADL 1.4, Task16).
 *
 * The steps, on a copy of the flat child:
 *  1. sibling order markers, where the order of objects differs from the parent's ([SiblingOrderBuilder]);
 *  2. removal of the constraints, objects and attributes the same as the parent's ([DefinitionDifferentiator]);
 *  3. path compression: the inherited (or only renamed) objects and attributes from the root
 *     down to changes are replaced by differential paths (`/data[id2]/events[id3]/data[id4]/items
 *     matches {...}`, `/items[id2.1]/value matches {...}`); then the prohibitions and repeated
 *     objects needed for the redefinitions left to replace, or keep, the parent's objects as
 *     the child does ([DefinitionDifferentiator.completeRedefinitions]);
 *  4. removal of the terms, term bindings and value sets the same as the parent's, and of the
 *     bindings the flattener copies onto redefined codes from the codes they redefine;
 *  5. removal of the translations of languages the terminology doesn't have (a flat child has
 *     those of the parent), and of the rules and annotations the same as the parent's.
 *
 * Converted from the Eiffel `ARCHETYPE_COMPARATOR`, with the fixes of Archie's `Differentiator`
 * (sibling orders by longest common subsequence; occurrences, existence, cardinality and tuples
 * removed when the same as the parent's or the reference model's; annotations). Differences from
 * both: the terms, bindings and value sets of codes of the parent are removed only if the same
 * as the parent's (a child may redefine their texts, or add translations); those of the child's
 * codes are all kept, used or not; differential paths start at the root, as the flattener
 * expects; and the use_node references of the source, expanded in flat forms, are not restored.
 *
 * There are two modes. By default, the flat child is known to be the result of flattening some
 * differential child onto the parent (e.g. an ADL 2 template and its parent archetype): an object
 * of the parent missing from the child was prohibited by it, and a prohibition is generated.
 * In ADL 1.4 mode, the flat child is the saved form of an ADL 1.4 specialised archetype, a fork
 * of its parent made by copying it, with no control over the changes to either since: an object
 * or attribute of the parent missing from the child, or a language of the child not in the parent
 * (a translation added to the child only), was removed or added after the fork, and is an error,
 * failing the comparison. The flat forms are then the ADL 1.4 saved forms (converted), with the
 * use_node references in them as proxies (not expanded), which the differential keeps where they
 * differ from the parent's. An object of the child where the parent has a use_node is compared
 * with the use_node's target, on which the flattener overlays it
 * ([ArchetypeFlattener.expandRedefinedProxies]), and kept, so that the use_node is expanded.
 */
class ArchetypeComparator private constructor(flatParent: AuthoredArchetype, flatChild: AuthoredArchetype, refModel: BmmModel, adl14Mode: Boolean) {

    companion object {
        /**
         * The differential form of [flatChild], a valid flat specialised archetype, with respect to
         * [flatParent], the valid flat form of its parent; [refModel] is the reference model of
         * both. In [adl14Mode] (see the class description), the errors found are reported to
         * [reporter], and the result is null if there are any.
         */
        fun differential(flatParent: AuthoredArchetype, flatChild: AuthoredArchetype, refModel: BmmModel, adl14Mode: Boolean = false,
                         reporter: CompileStatusReporter = CompileStatusReporter(flatChild.archetypeId.physicalId)): AuthoredArchetype? {
            require(flatParent.isFlat && flatChild.isFlat) { "Archetypes_flat" }
            require(flatChild.specialisationDepth == flatParent.specialisationDepth + 1) { "Specialisation_relationship" }
            val comparator = ArchetypeComparator(flatParent, flatChild, refModel, adl14Mode).also { it -> it.execute() }
            comparator.errors.forEach { it -> reporter.reportError(REPORT_METATYPE, flatChild.archetypeId.physicalId, 0, it) }
            return if (comparator.errors.isEmpty()) comparator.result else null
        }

        /** The kind of artefact in the reports of errors. */
        private const val REPORT_METATYPE: String = "archetype"
    }

    // ---- Access ----

    private val flatParent: AuthoredArchetype = flatParent

    private val flatChild: AuthoredArchetype = flatChild

    private val refModel: BmmModel = refModel

    /** True if the flat child is the saved form of an ADL 1.4 specialised archetype (see the class description). */
    private val adl14Mode: Boolean = adl14Mode

    /** The errors found (in [adl14Mode]), as messages. */
    private val errors: MutableList<String> = mutableListOf()

    /** The differential archetype being made, from a copy of [flatChild]. */
    private val result: AuthoredArchetype = flatChild.deepCopy()

    private val childDepth: Int
        get() = flatChild.specialisationDepth

    // ---- Commands ----

    private fun execute() {
        // sibling orders of the flat child are those of the source of the child, not needed
        CIterator(result.definition).doAllOnEntry { node, _ -> (node as? CObject)?.siblingOrder = null }

        // the use_nodes of the parent the child redefines by objects, expanded, as the flattener does
        val expandedParent = ArchetypeFlattener.expandRedefinedProxies(flatParent, flatChild)
        val expandedProxies = ArchetypeFlattener.redefinedProxyPaths(flatParent, flatChild).map { it -> expandedParent.objectAtPath(it) }

        SiblingOrderBuilder(refModel, childDepth).addSiblingOrders(result.definition, expandedParent.definition)
        val differentiator = DefinitionDifferentiator(refModel, flatParent.specialisationDepth, adl14Mode, expandedProxies)
        differentiator.differentiate(result.definition, expandedParent.definition)
        errors.addAll(differentiator.errors)
        if (adl14Mode)
            checkLanguages()
        compressPaths(differentiator.renamingObjects)
        differentiator.completeRedefinitions()

        differentiateTerminology(result.terminology, flatParent.terminology, flatChild.terminology)
        reduceTranslations()
        differentiateRules()
        differentiateAnnotations()
        differentiateRmOverlay()

        result.setGeneratedDifferential()
        result.isValid = false
        result.rebuild()
    }

    // ---- Path compression ----

    /**
     * Compress the paths to the changes in the definition, as in the Eiffel original: the
     * attributes and objects from the root down that are only on the way to changes (inherited,
     * or [renamingObjects]) are passed through, and the attribute of each node where that stops
     * (the attribute itself, or the attribute of an object) is moved to the root, with the path
     * to it as its differential path; objects and attributes left with nothing are removed. An
     * attribute of the root is left where it is.
     */
    private fun compressPaths(renamingObjects: Set<CObject>) {
        val surface = mutableListOf<ArchetypeConstraint>()
        collectSurface(result.definition, renamingObjects, surface)
        surface.forEach { node ->
            val attr = node as? CAttribute ?: (node as CObject).parent
            if (attr != null && !attr.hasDifferentialPath && attr.parent?.isRoot == false)
                attr.setDifferentialPathToHere()
        }
    }

    /** Add to [surface] the first nodes under [obj] that cannot be passed through in a compressed path. */
    private fun collectSurface(obj: CComplexObject, renamingObjects: Set<CObject>, surface: MutableList<ArchetypeConstraint>) {
        obj.attributes.forEach { attr ->
            if (isPassable(attr))
                attr.children.forEach { child ->
                    if (child is CComplexObject && isPassable(child, renamingObjects))
                        collectSurface(child, renamingObjects, surface)
                    else
                        surface.add(child)
                }
            else
                surface.add(attr)
        }
    }

    /** True if [attr] can be passed through in a compressed path: inherited, with no constraints of its own. */
    private fun isPassable(attr: CAttribute): Boolean =
        attr.specialisationStatus == SpecialisationStatus.INHERITED && attr.existence == null && attr.cardinality == null &&
            !attr.hasDifferentialPath && attr.socParent == null

    /**
     * True if [obj] can be passed through in a compressed path: a complex object (not a root or
     * proxy) with attributes, inherited or only renamed, with no constraints of its own.
     */
    private fun isPassable(obj: CComplexObject, renamingObjects: Set<CObject>): Boolean =
        obj::class == CComplexObject::class && obj.hasAttributes &&
            (obj.specialisationStatus == SpecialisationStatus.INHERITED || obj in renamingObjects) &&
            obj.occurrences == null && obj.siblingOrder == null && obj.attributeTuples.isEmpty()

    // ---- Terminology ----

    /**
     * Remove from [terminology] (of the result) the terms, term bindings and value sets the same
     * as in [parentTerminology], and the term bindings of redefined codes the same as those of
     * the codes they redefine, in [childTerminology] (which the flattener copies onto them).
     */
    private fun differentiateTerminology(terminology: ArchetypeTerminology, parentTerminology: ArchetypeTerminology, childTerminology: ArchetypeTerminology) {
        terminology.termDefinitions.forEach { (language, terms) ->
            terms.keys.toList().forEach { code ->
                val term = terms.getValue(code)
                val parentTerm = parentTerminology.termDefinitions[language]?.get(code)
                if (isInherited(code) && parentTerm != null && parentTerm.hasSameContent(term))
                    terms.remove(code)
            }
        }

        terminology.termBindings.forEach { (terminologyId, bindings) ->
            bindings.keys.toList().forEach { key ->
                val binding = bindings.getValue(key)
                val isParentBinding = parentTerminology.termBindings[terminologyId]?.get(key) == binding
                val isReplicated = Adl2TermCodeTools.isValidCode(key) && Adl2TermCodeTools.isRedefinedCode(key) &&
                    childTerminology.termBindings[terminologyId]?.get(Adl2TermCodeTools.specialisedCodeParent(key)) == binding
                if (isParentBinding || isReplicated)
                    bindings.remove(key)
            }
        }
        terminology.termBindings.entries.removeAll { (_, bindings) -> bindings.isEmpty() }

        terminology.valueSets.entries.removeAll { (code, valueSet) ->
            parentTerminology.valueSets[code]?.members == valueSet.members
        }
    }

    /** True if [code] is a code of the parent (not defined or redefined by the child). */
    private fun isInherited(code: String): Boolean =
        Adl2TermCodeTools.isValidCode(code) && Adl2TermCodeTools.specialisationDepthFromCode(code) < childDepth

    /** Report the languages (of the terminology or translations) of the child not in the parent. */
    private fun checkLanguages() {
        val parentLanguages = languages(flatParent)
        val added = languages(flatChild) - parentLanguages
        if (added.isNotEmpty())
            errors.add(AdlMessages.message("compare_e3", added.sorted().joinToString(), parentLanguages.sorted().joinToString(prefix = "(", postfix = ")")))
    }

    /** The languages of the terminology and translations of [archetype]. */
    private fun languages(archetype: AuthoredArchetype): Set<String> =
        archetype.terminology.termDefinitions.keys + archetype.translations.keys

    /**
     * Keep only the translations of the languages of the terminology: those of a flat child are
     * the parent's, since the flattener leaves them as they are, while its terminology has the
     * child's languages only.
     */
    private fun reduceTranslations() {
        val languages = result.terminology.termDefinitions.keys
        result.translations.keys.retainAll(languages)
    }

    // ---- Rules and annotations ----

    /** Remove the rules the same as the parent's (which the flattener puts before the child's). */
    private fun differentiateRules() {
        val parentRules = flatParent.rules?.map { it -> it.asString() }?.toMutableList() ?: return
        result.rules?.removeAll { it -> parentRules.remove(it.asString()) }
        if (result.rules?.isEmpty() == true)
            result.rules = null
    }

    /** Remove the rm_overlay settings the same as the parent's. */
    private fun differentiateRmOverlay() {
        val rmOverlay = result.rmOverlay ?: return
        flatParent.rmOverlay?.let { parent -> rmOverlay.rmVisibility.entries.removeAll { (path, v) -> parent.rmVisibility[path] == v } }
        if (rmOverlay.isEmpty)
            result.rmOverlay = null
    }

    /** Remove the annotations the same as the parent's. */
    private fun differentiateAnnotations() {
        val annotations = result.annotations ?: return
        val parentDocumentation = flatParent.annotations?.documentation ?: return
        annotations.documentation.forEach { (language, paths) ->
            val parentPaths = parentDocumentation[language] ?: return@forEach
            paths.forEach { (path, items) ->
                parentPaths[path]?.let { parentItems -> items.entries.removeAll { (key, value) -> parentItems[key] == value } }
            }
            paths.entries.removeAll { (_, items) -> items.isEmpty() }
        }
        annotations.documentation.entries.removeAll { (_, paths) -> paths.isEmpty() }
        if (annotations.isEmpty())
            result.annotations = null
    }
}
