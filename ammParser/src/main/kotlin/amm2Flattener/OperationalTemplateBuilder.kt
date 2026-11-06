package org.splashform.amm2Flattener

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
 * Difference from the Eiffel original: when several `use_archetype` nodes refer to the same
 * filler, the original puts the same attribute objects into each of them; here each node gets
 * its own copies, since an attribute can only have one parent.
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
        opt.removeTerminologyUnusedCodes()
        opt.rebuild()
    }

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
                    }
                }
            }
        }
        fillersOnCurrentPath.removeLast()
    }
}
