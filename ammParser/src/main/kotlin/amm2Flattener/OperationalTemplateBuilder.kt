package org.splashform.amm2Flattener

import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.archetype.RmOverlay
import org.splashform.aom2.common.AmmDefinitions
import org.splashform.aom2.model.archetype.Archetype
import org.splashform.aom2.model.archetype.OperationalTemplate
import org.splashform.aom2.model.archetype.Template
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.archetypeLibrary.ArchetypeLibrary

/**
 * Generates an [OperationalTemplate] from a valid flat [Template], by overlaying the flat
 * definitions of the template fillers (the archetypes and template overlays referred to by its
 * `use_archetype` nodes, recursively) onto those nodes.
 *
 * Converted from the Eiffel `TEMPLATE_FLATTENER`.
 *
 * As for [ArchetypeFlattener], each call to [createOpt] uses a new instance, which holds the
 * working state of that one run.
 *
 * When several `use_archetype` nodes refer to the same filler, each node gets its own copies,
 * since an attribute can only have one parent.
 */
class OperationalTemplateBuilder private constructor(template: Template, includeRm: Boolean, library: ArchetypeLibrary) {

    companion object {
        /**
         * The operational template generated from [template], a valid flat template; the flat
         * forms of its fillers come from [library], with RM multiplicities included if [includeRm].
         */
        fun createOpt(template: Template, includeRm: Boolean, library: ArchetypeLibrary): OperationalTemplate {
            require(template.isValid && template.isFlat) { "Template_valid" }

            return OperationalTemplateBuilder(template, includeRm, library).also { it -> it.execute() }.opt
        }
    }

    // ---------------- Access ----------------

    /** The operational template being generated. */
    val opt: OperationalTemplate = OperationalTemplate.makeFromOther(template)

    private val includeRm: Boolean = includeRm

    private val library: ArchetypeLibrary = library

    // ---------------- Implementation ----------------

    private fun execute() {
        fillersOnCurrentPath.clear()
        overlayFillerDefinitions(opt, 0)
        removeProhibited(opt.definition)
        opt.removeTerminologyUnusedCodes()
        opt.rebuild()
    }

    /**
     * Remove the prohibited nodes below [obj], with their subtrees, which the flat forms keep
     * (e.g. the prohibition of a node redefined by a specialised code), but which have no
     * instances: objects with `occurrences matches {0}`, and attributes with `existence matches
     * {0}`, or whose objects are all removed.
     */
    private fun removeProhibited(obj: CComplexObject) {
        obj.attributes.toList().forEach { attr ->
            if (obj.isTupleAttribute(attr)) return@forEach
            val hadChildren = attr.hasChildren
            attr.children.filter { it -> it.isProhibited }.forEach { it -> attr.removeChild(it) }
            if (attr.isProhibited || (hadChildren && !attr.hasChildren))
                obj.removeAttribute(attr)
            else
                attr.children.forEach { it -> (it as? CComplexObject)?.let { child -> removeProhibited(child) } }
        }
    }

    private fun CComplexObject.isTupleAttribute(attr: CAttribute): Boolean =
        attributeTuples.any { it -> it.members.any { m -> m === attr } }

    /**
     * Used to track usage of the same archetype on the current descent path, due to recursive /
     * cyclic refs.
     */
    private val fillersOnCurrentPath: ArrayDeque<String> = ArrayDeque()

    /** Process the suppliers index of [flatArch] to overlay the definitions of its fillers. */
    private fun overlayFillerDefinitions(flatArch: Archetype, depth: Int) {
        require(flatArch.isFlat)
        fillersOnCurrentPath.addLast(flatArch.archetypeId.physicalId)

        // iterate across the {list of C_ARCHETYPE_ROOT, archetype ref} structure, where the keys
        // are archetype refs (usually archetype id to major version)
        flatArch.suppliersIndex.forEach { (archetypeRef, cArchRoots) ->
            // get the definition structure of the flat archetype corresponding to the archetype id in the suppliers list
            val matchedAla = checkNotNull(library.archetypeMatchingRef(archetypeRef)) { "no archetype matching $archetypeRef" }
            val matchedArch = matchedAla.flatArchetypeProcessed(includeRm)

            // make a copy of the supplier archetype (or template), to be fully expanded
            val suppExpandedArch = matchedArch.deepCopy()
            suppExpandedArch.removeTerminologyUnusedCodes()
            val suppExpandedArchId = suppExpandedArch.archetypeId.physicalId
            val suppExpandedArchRootCco = suppExpandedArch.definition

            // add the terminology of this archetype to the OPT component_terminologies
            if (!opt.hasComponentTerminology(suppExpandedArchId))
                opt.addComponentTerminology(suppExpandedArch.terminology, suppExpandedArchId)

            // into each of the C_ARCHETYPE_ROOT nodes in this archetype or template for the
            // supplier archetype ref, copy the flat definition structure of the supplier archetype
            cArchRoots.forEach { cArchRoot ->
                val parentTemplateNodeId = cArchRoot.nodeId

                // first, if the term is defined in the terminology, copy any bindings to the root id
                // node of the used archetype/overlay into the bindings of the owning template, under
                // the id-code of the use_archetype reference
                if (flatArch.terminology.hasCode(parentTemplateNodeId)) {
                    suppExpandedArch.terminology.termBindings.forEach { (terminologyId, bindingsForTerminology) ->
                        // if there is no local binding, see if there is a binding for the supplier
                        // archetype concept id (some id1....1 code) or any parent of that
                        if (!flatArch.terminology.hasTermBinding(terminologyId, parentTemplateNodeId)) {
                            var candSuppIdCodeBinding = ""
                            var candSuppIdCodeBindingKey = ""

                            bindingsForTerminology.forEach { (suppArchBindingIdCode, binding) ->
                                if (Adl2TermCodeTools.isValidRootIdCode(suppArchBindingIdCode) &&
                                    suppExpandedArch.specialisationDepth >= Adl2TermCodeTools.specialisationDepthFromCode(suppArchBindingIdCode)
                                ) {
                                    // no binding found so far, or new supplier binding more specific than the one already found
                                    if (candSuppIdCodeBindingKey.isEmpty() ||
                                        Adl2TermCodeTools.specialisationDepthFromCode(suppArchBindingIdCode) >
                                        Adl2TermCodeTools.specialisationDepthFromCode(candSuppIdCodeBindingKey)
                                    ) {
                                        candSuppIdCodeBindingKey = suppArchBindingIdCode
                                        candSuppIdCodeBinding = binding
                                    }
                                }
                            }

                            if (candSuppIdCodeBinding.isNotEmpty())
                                flatArch.terminology.putTermBinding(candSuppIdCodeBinding, terminologyId, parentTemplateNodeId)
                        }
                    }
                }

                // always convert, to ensure archetype id replaces archetype ref in C_ARCHETYPE_ROOT even if no
                // overlaying takes place
                cArchRoot.convertToFlat(suppExpandedArch.archetypeId)

                // Now decide whether to overlay the referenced supplier archetype: limit depth in case of recursive
                // inclusion, and don't repeat descent into the same archetype on any given descent path (we could
                // be more sophisticated and allow N uses of the same archetype on the same path, if it were needed)
                if (depth <= AmmDefinitions.MAX_TEMPLATE_OVERLAY_DEPTH && suppExpandedArchId !in fillersOnCurrentPath) {
                    // it is empty and needs to be replaced with the supplier structure
                    if (!cArchRoot.hasAttributes && !cArchRoot.isProhibited) {
                        // perform overlays on supplier archetype first
                        overlayFillerDefinitions(suppExpandedArch, depth + 1)
                        suppExpandedArchRootCco.attributes.forEach { attr -> cArchRoot.putAttribute(attr.deepCopy()) }
                        // and the default values of its root, unless the including archetype has its own at the same paths
                        suppExpandedArchRootCco.defaultValues.values.filter { it -> it.path !in cArchRoot.defaultValues }.forEach { it ->
                            cArchRoot.putDefaultValue(it.deepCopy())
                        }

                        // and its rm_overlay settings, under the path of the root (those of the including archetype prevail)
                        suppExpandedArch.rmOverlay?.let { suppOverlay ->
                            (flatArch.rmOverlay ?: RmOverlay().also { it -> flatArch.rmOverlay = it }).mergeFrom(suppOverlay, cArchRoot.path)
                        }
                    }
                }
            }
        }
        fillersOnCurrentPath.removeLast()
    }
}
