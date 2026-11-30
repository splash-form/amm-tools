package org.splashform.adl14Converter

import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CIterator
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.aom2.model.terminology.ValueSet

/**
 * Makes the codes of a converted specialised ADL 1.4 archetype ([archetype], in its saved form,
 * with ADL 2 codes) consistent with those of its [parent]: an ADL 1.4 child is a copy of its
 * parent, made by tools that didn't always code it as ADL 2 requires, and either may have
 * changed since the copy was made. Before the comparison with the parent:
 *
 *  - a prohibited object (`occurrences {0}`) with a specialised node id (e.g. `id7.1`) is given
 *    the id it specialises (`id7`), as ADL 2 requires (VSONPI);
 *  - a code at the parent's level that the parent doesn't have is: if not used in the child, an
 *    orphan, whose terms are dropped; else an addition of the child, given a new code at the
 *    child's level (e.g. `ac1` -> `ac0.9001`);
 *  - a node id inherited from the parent (other than the root's, or a slot's, which must stay
 *    the same) whose term in the original language differs from the parent's is taken to be
 *    refined in the child, and is specialised (e.g. `id5` -> `id5.1`), with the child's terms;
 *    the terms of the other inherited codes are the parent's.
 *
 * The changes are reported in [messages].
 */
class Adl14ChildReconciler(archetype: AuthoredArchetype, parent: AuthoredArchetype, codes: Adl14Codes, messages: Adl14ConversionMessages) {

    private val archetype: AuthoredArchetype = archetype

    private val parent: AuthoredArchetype = parent

    private val codes: Adl14Codes = codes

    private val messages: Adl14ConversionMessages = messages

    private val parentDepth: Int = parent.specialisationDepth

    fun run() {
        restoreProhibitedIds()
        fixParentLevelCodes()
        reconcileInheritedTerms()
    }

    // ---- Prohibitions ----

    private fun restoreProhibitedIds() {
        objects().filter { it -> it.occurrences?.let { occ -> !occ.upperUnbounded && occ.upper == 0 } == true }.forEach { obj ->
            val code = obj.nodeId
            if (Adl2TermCodeTools.specialisationDepthFromCode(code) > parentDepth && Adl2TermCodeTools.codeExistsAtLevel(code, parentDepth)) {
                val parentCode = Adl2TermCodeTools.codeAtLevel(code, parentDepth)
                if (obj.parent?.children?.none { it -> it.nodeId == parentCode } == true) {
                    obj.setNodeId(parentCode)
                    archetype.terminology.termDefinitions.values.forEach { it -> it.remove(code) }
                    messages.warning("prohibited object $code given the node id $parentCode it specialises")
                }
            }
        }
    }

    // ---- Codes at the parent's level ----

    private fun fixParentLevelCodes() {
        val terminology = archetype.terminology
        val used = usedCodes()
        val dropped = mutableListOf<String>()
        terminology.termDefinitions.values.flatMap { it -> it.keys }.toSet()
            .filter { it -> Adl2TermCodeTools.isValidCode(it) && Adl2TermCodeTools.specialisationDepthFromCode(it) <= parentDepth && !inParent(it) }
            .forEach { code ->
                if (code !in used) {
                    terminology.termDefinitions.values.forEach { it -> it.remove(code) }
                    dropped.add(code)
                } else {
                    val newCode = when {
                        Adl2TermCodeTools.isIdCode(code) -> codes.newNodeId()
                        Adl2TermCodeTools.isValueSetCode(code) -> codes.newValueSetCode()
                        else -> codes.newValueCode()
                    }
                    renameCode(code, newCode)
                    messages.warning("$code (${codes.codeMap[code]}) added in the child at the parent's level: renamed $newCode")
                }
            }
        if (dropped.isNotEmpty())
            messages.warning("terms of codes not used in the child nor in the parent dropped: ${dropped.joinToString()}")
    }

    /** True if the parent (or an ancestor) has [code]. */
    private fun inParent(code: String): Boolean =
        parent.terminology.termDefinitions.values.any { it -> it.containsKey(code) } || parent.terminology.valueSets.containsKey(code)

    /** The codes used in the definition: node ids, terminology constraints and their value sets' members. */
    private fun usedCodes(): Set<String> {
        val result = mutableSetOf<String>()
        CIterator(archetype.definition).doAllOnEntry { node, _ ->
            when (node) {
                is CTerminologyCode -> {
                    result.add(node.constraint)
                    node.assumedValue?.let { it -> result.add(it) }
                    archetype.terminology.valueSets[node.constraint]?.members?.let { it -> result.addAll(it) }
                }
                is CObject -> result.add(node.nodeId)
            }
        }
        return result
    }

    /** Rename [code] to [newCode] throughout: the definition, terms, bindings and value sets. */
    private fun renameCode(code: String, newCode: String) {
        objects().forEach { obj ->
            if (obj !is CTerminologyCode && obj.nodeId == code) obj.setNodeId(newCode)
            if (obj is CTerminologyCode) {
                if (obj.constraint == code) obj.constraint = newCode
                if (obj.assumedValue == code) obj.assumedValue = newCode
            }
        }
        val terminology = archetype.terminology
        terminology.termDefinitions.values.forEach { terms -> terms.remove(code)?.let { it -> terms[newCode] = it.copyWithCode(newCode) } }
        terminology.termBindings.values.forEach { bindings -> bindings.remove(code)?.let { it -> bindings[newCode] = it } }
        terminology.valueSets.remove(code)?.let { it -> terminology.valueSets[newCode] = ValueSet(newCode, it.members) }
        terminology.valueSets.entries.toList().forEach { (id, valueSet) ->
            if (code in valueSet.members)
                terminology.valueSets[id] = ValueSet(id, valueSet.members.map { it -> if (it == code) newCode else it })
        }
    }

    // ---- Inherited terms ----

    private fun reconcileInheritedTerms() {
        val terminology = archetype.terminology
        val parentTerminology = parent.terminology
        val originalLanguage = terminology.originalLanguage
        val nodes = objects().filter { it -> it !is CTerminologyCode }.groupBy { it -> it.nodeId }

        val inheritedCodes = terminology.termDefinitions.values.flatMap { it -> it.keys }.toSet()
            .filter { it -> Adl2TermCodeTools.isValidCode(it) && Adl2TermCodeTools.specialisationDepthFromCode(it) <= parentDepth && inParent(it) }
        val replaced = mutableListOf<String>()
        inheritedCodes.forEach { code ->
            val term = terminology.termDefinitions[originalLanguage]?.get(code)
            val parentTerm = parentTerminology.termDefinitions[originalLanguage]?.get(code)
            val isRefined = term != null && parentTerm != null && (term.text != parentTerm.text || term.description != parentTerm.description)
            val objects = nodes[code]
            val legacy = codes.codeMap[code]
            if (isRefined && Adl2TermCodeTools.isIdCode(code) && code != parentTerminology.conceptCode &&
                !objects.isNullOrEmpty() && objects.none { it -> it is ArchetypeSlot } && legacy != null) {
                val newCode = codes.newSpecialisedNodeId(legacy)
                objects.forEach { it -> it.setNodeId(newCode) }
                terminology.termDefinitions.values.forEach { terms -> terms.remove(code)?.let { it -> terms[newCode] = it.copyWithCode(newCode) } }
                messages.warning("$code ($legacy) refined in the child (term \"${parentTerm?.text}\" -> \"${term?.text}\"): specialised to $newCode")
            } else {
                var changed = false
                terminology.termDefinitions.forEach { (language, terms) ->
                    val childTerm = terms[code]
                    val parentLanguageTerm = parentTerminology.termDefinitions[language]?.get(code)
                    when {
                        childTerm == null -> {}
                        parentLanguageTerm == null -> {
                            terms.remove(code)
                            changed = true
                        }
                        !childTerm.hasSameContent(parentLanguageTerm) -> {
                            terms[code] = parentLanguageTerm.deepCopy()
                            changed = true
                        }
                    }
                }
                if (changed) replaced.add(code)
            }
        }
        if (replaced.isNotEmpty())
            messages.warning("terms of inherited codes different from the parent's replaced by the parent's: ${replaced.joinToString()}")
    }

    /** The objects of the definition (including primitive objects), in pre-order. */
    private fun objects(): List<CObject> {
        val result = mutableListOf<CObject>()
        CIterator(archetype.definition).doAllOnEntry { node, _ -> (node as? CObject)?.let { it -> result.add(it) } }
        return result
    }
}
