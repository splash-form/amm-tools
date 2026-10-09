package org.splashform.ammModel.aom2.model.archetype

import org.splashform.ammModel.aom2.model.constraint.ArchetypeConstraint
import org.splashform.ammModel.aom2.model.constraint.CAttribute
import org.splashform.ammModel.aom2.model.constraint.CComplexObject
import org.splashform.ammModel.aom2.model.constraint.CIterator
import org.splashform.ammModel.aom2.model.constraint.CObject
import org.splashform.ammModel.aom2.model.primitive.CPrimitiveObject
import org.splashform.ammModel.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.ammModel.aom2.model.terminology.ArchetypeTerminology
import org.splashform.ammUtils.objectGraph.OgPath
import kotlin.collections.iterator

/**
 * Archetype abstraction: an identifier, a constraint-model definition tree, a terminology, and
 * (optionally) archetype-level rules.
 *
 * This is a substantially trimmed conversion of the Eiffel `ARCHETYPE` (1309 lines). Not
 * converted, as flattener/comparator/UI-reporting territory out of this pass's scope:
 * `overlay_differential`/`convert_to_differential_paths`/`node_set_differential_path`
 * (`ARCHETYPE_FLATTENER`-restricted — phase 3); `import_definition`; `rebuild`/
 * `roll_up_inheritance_status`; `reduce_languages_to`/`remove_terminology_unused_codes`;
 * the whole interface-tag/annotated-path/semantic-path family (`interface_tags`,
 * `interface_descriptions`, `annotated_path`, `semantic_path`, `all_interface_tags`,
 * `locatable_descriptions`, `*_annotated`, `rm_type_paths_annotated`) — path-to-text rendering
 * for UI/codegen, not core structure; and the deeper validation indices (`value_codes_index`,
 * `term_constraints_index`, `use_node_index`, `suppliers_index`, `slot_index`,
 * `tuple_parent_index`, `rules_index` — the last needs the deferred EL/assertion model anyway).
 * `make_from_other` (deep-copy duplication) is also not converted, since none of this pass's
 * classes implement Eiffel's `deep_twin` equivalent.
 */
open class Archetype protected constructor(
    archetypeId: ArchetypeHrid,
    definition: CComplexObject,
    terminology: ArchetypeTerminology
) {
    companion object {
        const val DEFAULT_LANGUAGE: String = "en"

        /** Make from pieces, typically obtained by parsing. */
        fun make(archetypeId: ArchetypeHrid, definition: CComplexObject, terminology: ArchetypeTerminology): Archetype =
            Archetype(archetypeId, definition, terminology)

        /** Make from all possible items. */
        fun makeAll(
            archetypeId: ArchetypeHrid,
            parentArchetypeId: String?,
            definition: CComplexObject,
            rules: List<Assertion>?,
            terminology: ArchetypeTerminology
        ): Archetype {
            require(rules == null || rules.isNotEmpty()) { "Invariants_valid" }
            return Archetype(archetypeId, definition, terminology).also {
                it.parentArchetypeId = parentArchetypeId
                it.rules = rules?.toMutableList()
            }
        }

        /** Make a new differential-form archetype. */
        fun makeEmptyDifferential(archetypeId: ArchetypeHrid, originalLanguage: String): Archetype {
            require(originalLanguage.isNotEmpty()) { "Language_valid" }
            val terminology = ArchetypeTerminology.makeDifferentialEmpty(originalLanguage, 0)
            val definition = CComplexObject(archetypeId.rmClass, terminology.conceptCode)
            return Archetype(archetypeId, definition, terminology).also {
                it.isValid = true
                it.isDifferential = true
            }
        }

        /** Make a new differential-form archetype as a child of [parentId]. */
        fun makeEmptyDifferentialChild(
            specDepth: Int,
            archetypeId: ArchetypeHrid,
            parentId: String,
            originalLanguage: String
        ): Archetype {
            require(originalLanguage.isNotEmpty()) { "Language_valid" }
            val terminology = ArchetypeTerminology.makeDifferentialEmpty(originalLanguage, specDepth)
            val definition = CComplexObject(archetypeId.rmClass, terminology.conceptCode)
            return Archetype(archetypeId, definition, terminology).also {
                it.isValid = true
                it.isDifferential = true
                it.parentArchetypeId = parentId
            }
        }

        /** A default, empty differential archetype of RM type ENTRY. */
        fun default(): Archetype = makeEmptyDifferential(ArchetypeHrid.makeDefault(), DEFAULT_LANGUAGE)
    }

    // -------- Access (Stored) --------

    var archetypeId: ArchetypeHrid = archetypeId
        private set

    /** Reference to the specialisation parent of this archetype, typically a semantic id (no minor/patch version). */
    var parentArchetypeId: String? = null
        private set

    var definition: CComplexObject = definition
        private set

    var rules: MutableList<Assertion>? = null
        private set

    var terminology: ArchetypeTerminology = terminology
        private set

    // -------- Status --------

    /** True if this archetype is differential. */
    var isDifferential: Boolean = terminology.isDifferential
        private set

    val isFlat: Boolean
        get() = !isDifferential

    /** True if this archetype identifies a specialisation parent. */
    val isSpecialised: Boolean
        get() = parentArchetypeId != null

    /** True if the archetype is completely validated, including with respect to specialisation parents. */
    var isValid: Boolean = false
        private set

    /** Marker that structure has changed such that cached elements need regenerating / re-validation is needed. */
    var isDirty: Boolean = true
        private set

    /** True if this archetype was generated from another one, rather than being an original authored archetype. */
    var isGenerated: Boolean = false
        private set

    val hasRules: Boolean
        get() = rules != null

    // -------- Access --------

    val originalLanguage: String
        get() = terminology.originalLanguage

    val languagesAvailable: Set<String>
        get() = terminology.languagesAvailable

    /** Infer the number of specialisation levels from the concept code. */
    val specialisationDepth: Int
        get() = Adl2TermCodeTools.specialisationDepthFromCode(conceptId)

    /** The at-code of the concept of the archetype as a whole, and the code of its root node. */
    val conceptId: String
        get() = definition.nodeId

    /** The proximal node above [node] that is identified in the terminology. */
    fun identifiedParentNode(node: CObject): CComplexObject? {
        var csr: CObject = node
        var sanityCount = 0
        while (!terminology.hasCode(csr.nodeId) && sanityCount != 20) {
            val parentCco = csr.parent?.parent
            if (parentCco != null) csr = parentCco
            sanityCount++
        }
        return if (terminology.hasCode(csr.nodeId)) csr as? CComplexObject else null
    }

    // -------- Path Maps --------

    private var pathMapCache: Map<String, ArchetypeConstraint>? = null

    /** The full path map of the archetype, including paths created by proxy objects. */
    val pathMap: Map<String, ArchetypeConstraint>
        get() = pathMapCache ?: definition.pathMap.also { pathMapCache = it }

    // -------- Paths --------

    /** All paths from the definition structure, excluding primitive leaf nodes (whose parent attribute's path is the same). */
    val allPaths: List<String>
        get() = pathMap.filterValues { it !is CPrimitiveObject }.keys.toList()

    fun objectAtPath(path: String): CObject {
        require(hasObjectPath(path)) { "a_path_valid" }
        return definition.objectAtPath(path)
    }

    fun attributeAtPath(path: String): CAttribute {
        require(hasAttributePath(path)) { "a_path_valid" }
        return definition.attributeAtPath(path)
    }

    /**
     * Find the longest path matching [path] in this archetype. Useful for processing paths to
     * primitive leaf objects, where the path refers to an object/attribute not actually
     * specified within the archetype (only a parent object is).
     */
    fun matchingPath(path: String): String? {
        var result: String? = null
        var matchLen = 1
        for (p in allPaths) {
            if (p.length > matchLen && path.startsWith(p)) {
                result = p
                matchLen = p.length
            }
        }
        return result
    }

    // -------- Status Report --------

    fun hasPath(path: String): Boolean = definition.hasPath(path)

    fun hasObjectPath(path: String): Boolean = definition.hasObjectPath(path)

    fun hasAttributePath(path: String): Boolean = definition.hasAttributePath(path)

    /** True if [node] is in this archetype. */
    fun hasObject(node: CObject): Boolean {
        var csr: CObject = node
        while (csr !== definition) {
            val parentCco = csr.parent?.parent ?: return false
            csr = parentCco
        }
        return true
    }

    /**
     * Table of {list of nodes, code} for id-codes that identify nodes in the archetype, for
     * later checking against the terminology.
     */
    val idCodesIndex: Map<String, List<ArchetypeConstraint>>
        get() {
            val result = mutableMapOf<String, MutableList<ArchetypeConstraint>>()
            CIterator(definition).doAllOnEntry { node, _ ->
                if (node is CAttribute) {
                    node.differentialPath?.let { diffPath ->
                        for (item in OgPath(diffPath)) {
                            if (item.isAddressable && Adl2TermCodeTools.isIdCode(item.objectId)) {
                                result.getOrPut(item.objectId) { mutableListOf() }.add(node)
                            }
                        }
                    }
                } else if (node is CObject && Adl2TermCodeTools.isIdCode(node.nodeId) && node.nodeId != Adl2TermCodeTools.PRIMITIVE_NODE_ID) {
                    result.getOrPut(node.nodeId) { mutableListOf() }.add(node)
                }
            }
            return result
        }

    // -------- Status Setting --------

    fun setDifferential() {
        isDifferential = true
        terminology.setDifferential()
    }

    fun setFlat() {
        isDifferential = false
        terminology.setFlat()
    }

    fun setIsGenerated() {
        isGenerated = true
    }

    fun clearIsGenerated() {
        isGenerated = false
    }

    fun setGeneratedFlat() {
        setFlat()
        isGenerated = true
    }

    fun setGeneratedDifferential() {
        setDifferential()
        isGenerated = true
    }

    fun setIsDirty() {
        isDirty = true
    }

    fun clearIsDirty() {
        isDirty = false
    }

    fun setIsValid() {
        isValid = true
    }

    // -------- Modification --------

    fun setArchetypeId(id: ArchetypeHrid) {
        archetypeId = id
    }

    fun setParentArchetypeId(id: String?) {
        parentArchetypeId = id
    }

    fun setDefinition(node: CComplexObject) {
        definition = node
    }

    fun setRules(assertions: MutableList<Assertion>) {
        rules = assertions
    }

    fun setTerminology(ont: ArchetypeTerminology) {
        terminology = ont
        isDirty = true
    }

    fun addRule(rule: Assertion) {
        val list = rules ?: mutableListOf<Assertion>().also { rules = it }
        list.add(rule)
    }

    /** Integer code value of the highest id code added at this specialisation level. */
    var highestAddedIdCode: Int = 0
        private set

    private val highestRedefinedIdCodes: MutableMap<String, Int> = mutableMapOf()

    init {
        extractHighestAddedIdCodes()
    }

    /** Create a new id code at the specialisation depth of this archetype. */
    fun createNewIdCode(): String {
        val result = Adl2TermCodeTools.newAddedIdCodeAtLevel(specialisationDepth, highestAddedIdCode)
        highestAddedIdCode++
        return result
    }

    /** Create an id code at the specialisation depth of this archetype, as a child of [parentId]. */
    fun createRefinedIdCode(parentId: String): String {
        require(Adl2TermCodeTools.specialisationDepthFromCode(parentId) < specialisationDepth)
        val highCode = highestRedefinedIdCodes.getOrDefault(parentId, 0)
        val result = Adl2TermCodeTools.newRefinedCodeAtLevel(parentId, specialisationDepth, highCode)
        highestRedefinedIdCodes[parentId] = highCode + 1
        return result
    }

    fun setOriginalLanguage(language: String) {
        // Mirrors the Eiffel original delegating straight to the terminology; our terminology
        // has no setter for this (it's set at construction), so this is a placeholder for when
        // ArchetypeTerminology grows one.
    }

    fun addLanguage(languageTag: String) {
        terminology.addLanguage(languageTag)
    }

    /** Set [highestAddedIdCode] and populate [highestRedefinedIdCodes] by walking the definition tree. */
    private fun extractHighestAddedIdCodes() {
        highestAddedIdCode = 0
        CIterator(definition).doAllOnEntry { node, _ ->
            if (node is CObject && node !is CPrimitiveObject &&
                Adl2TermCodeTools.isIdCode(node.nodeId) &&
                Adl2TermCodeTools.specialisationDepthFromCode(node.nodeId) == specialisationDepth
            ) {
                val codeIdx = Adl2TermCodeTools.codeIndexAtLevel(node.nodeId, specialisationDepth)
                if (Adl2TermCodeTools.isRedefinedCode(node.nodeId)) {
                    val parentNodeId = Adl2TermCodeTools.specialisedCodeBase(node.nodeId)
                    val current = highestRedefinedIdCodes[parentNodeId]
                    if (current == null || current < codeIdx) highestRedefinedIdCodes[parentNodeId] = codeIdx
                } else {
                    highestAddedIdCode = maxOf(highestAddedIdCode, codeIdx)
                }
            }
        }
        highestAddedIdCode = maxOf(highestAddedIdCode, terminology.highestIdCode)
        for ((parentCode, idx) in highestRedefinedIdCodes) {
            val terminologyIdx = terminology.highestRedefinedCodeIndex[parentCode]
            if (terminologyIdx != null && idx < terminologyIdx) {
                highestRedefinedIdCodes[parentCode] = terminologyIdx
            }
        }
    }
}
