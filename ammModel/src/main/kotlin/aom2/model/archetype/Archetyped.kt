package org.splashform.aom2.model.archetype

import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CComplexObjectProxy
import org.splashform.aom2.model.constraint.CIterator
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.visitor.CObjectVisitorIterator
import org.splashform.aom2.visitor.CRollupBuilder
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.ammUtils.objectGraph.OgPath
import kotlin.collections.iterator

/**
 * Archetype abstraction: an identifier, a constraint-model definition tree, a terminology, and
 * (optionally) archetype-level rules.
 *
 * This is a trimmed conversion of the Eiffel `ARCHETYPE` (1309 lines). Eiffel's `deep_twin` is
 * [deepCopy]. Not converted:
 *  - `convert_to_differential_paths`/`node_set_differential_path` — comparator territory
 *    (generating a differential from a flat archetype), not compilation.
 *  - `import_definition` — an editing operation. `make_from_other` is [deepCopy], plus the
 *    `makeFromOther` functions of [Template] and [OperationalTemplate], which copy into a
 *    different archetype class.
 *  - the whole interface-tag/annotated-path/semantic-path family (`interface_tags`,
 *    `interface_descriptions`, `annotated_path`, `semantic_path`, `all_interface_tags`,
 *    `locatable_descriptions`, `*_annotated`, `rm_type_paths_annotated`) — path-to-text
 *    rendering for UI/codegen, not core structure.
 *
 * [rulesIndex] exists but is always empty, since parsed rule expressions are not converted yet.
 */
open class Archetyped protected constructor(
    archetypeId: ArchetypeHrid,
    definition: CComplexObject,
    terminology: ArchetypeTerminology
) {
    companion object {
        /** The terminology id of the local codes of an archetype, e.g. in `[local::at12]`. */
        const val LOCAL_TERMINOLOGY_ID: String = "local"

        const val DEFAULT_LANGUAGE: String = "en"

        /** Make from pieces, typically obtained by parsing. */
        fun make(archetypeId: ArchetypeHrid, definition: CComplexObject, terminology: ArchetypeTerminology): Archetyped =
            Archetyped(archetypeId, definition, terminology)

        /** Make from all possible items. */
        fun makeAll(
            archetypeId: ArchetypeHrid,
            parentArchetypeId: String?,
            definition: CComplexObject,
            rules: List<Assertion>?,
            terminology: ArchetypeTerminology
        ): Archetyped {
            require(rules == null || rules.isNotEmpty()) { "Invariants_valid" }
            return Archetyped(archetypeId, definition, terminology).also {
                it.parentArchetypeId = parentArchetypeId
                it.rules = rules?.toMutableList()
            }
        }

        /** Make a new differential-form archetype. */
        fun makeEmptyDifferential(archetypeId: ArchetypeHrid, originalLanguage: String): Archetyped {
            require(originalLanguage.isNotEmpty()) { "Language_valid" }
            val terminology = ArchetypeTerminology.makeDifferentialEmpty(originalLanguage, 0)
            val definition = CComplexObject(archetypeId.rmClass, terminology.conceptCode)
            return Archetyped(archetypeId, definition, terminology).also {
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
        ): Archetyped {
            require(originalLanguage.isNotEmpty()) { "Language_valid" }
            val terminology = ArchetypeTerminology.makeDifferentialEmpty(originalLanguage, specDepth)
            val definition = CComplexObject(archetypeId.rmClass, terminology.conceptCode)
            return Archetyped(archetypeId, definition, terminology).also {
                it.isValid = true
                it.isDifferential = true
                it.parentArchetypeId = parentId
            }
        }

        /** A default, empty differential archetype of RM type ENTRY. */
        fun default(): Archetyped = makeEmptyDifferential(ArchetypeHrid.makeDefault(), DEFAULT_LANGUAGE)
    }

    // -------- Access (Stored) --------

    var archetypeId: ArchetypeHrid = archetypeId

    /** Reference to the specialisation parent of this archetype, typically a semantic id (no minor/patch version). */
    var parentArchetypeId: String? = null

    var definition: CComplexObject = definition

    var rules: MutableList<Assertion>? = null

    /** The `rm_overlay` section, if any: the visibility and aliases of RM attributes and nodes. */
    var rmOverlay: RmOverlay? = null

    var terminology: ArchetypeTerminology = terminology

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

    /** Marker that structure has changed such that cached elements need regenerating / re-validation is needed. */
    var isDirty: Boolean = true

    /** True if this archetype was generated from another one, rather than being an original authored archetype. */
    var isGenerated: Boolean = false

    val hasRules: Boolean
        get() = rules != null

    // -------- Access --------

    /**
     * The language to show or serialise texts in when none is asked for: the original language
     * of its terminology; for an operational template, which has no original language, see
     * [OperationalTemplate.defaultLanguage].
     */
    open val defaultLanguage: String
        get() = terminology.originalLanguage

    open val languagesAvailable: Set<String>
        get() = terminology.languagesAvailable

    /** Infer the number of specialisation levels from the concept code. */
    val specialisationDepth: Int
        get() = Adl2TermCodeTools.specialisationDepthFromCode(conceptId)

    /** The at-code of the concept of the archetype as a whole, and the code of its root node. */
    val conceptId: String
        get() = definition.nodeId

    /** The proximal node above [node] that is identified in the terminology. */
    open fun identifiedParentNode(node: CObject): CComplexObject? {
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
    open val pathMap: Map<String, ArchetypeConstraint>
        get() = pathMapCache ?: definition.pathMap.also { pathMapCache = it }

    /** The entries of [pathMap] whose node satisfies [filter]. */
    fun pathMapFiltered(filter: (ArchetypeConstraint) -> Boolean): Map<String, ArchetypeConstraint> =
        pathMap.filterValues { it -> filter(it) }

    /** The entries of [pathMap] whose node is a [CObject] with an RM type matching [rmTypeMatcher]. */
    fun pathMapMatchingRmType(rmTypeMatcher: (String) -> Boolean): Map<String, ArchetypeConstraint> =
        pathMapFiltered { it -> it is CObject && rmTypeMatcher(it.rmTypeName) }

    // -------- Paths --------

    /**
     * All paths from the definition structure, excluding those of primitive leaf nodes, which are
     * the same as their parent attribute's path, plus the meaningless node id `id9999`.
     */
    val allPaths: List<String>
        get() = allPathsFiltered { it -> it !is CPrimitiveObject }

    /** Paths of [pathMap] whose node is a [CObject] with an RM type matching [rmTypeMatcher]. */
    fun pathsMatchingRmType(rmTypeMatcher: (String) -> Boolean): List<String> =
        pathMapMatchingRmType(rmTypeMatcher).keys.toList()

    /** Paths of the attributes whose children are primitive objects, i.e. the paths to primitive leaf values. */
    val primitivePaths: List<String>
        get() = allPathsFiltered { it -> it is CAttribute && it.isLeafParent }

    /** Paths of [pathMap] whose node satisfies [filter]. */
    fun allPathsFiltered(filter: (ArchetypeConstraint) -> Boolean): List<String> =
        pathMapFiltered(filter).keys.toList()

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

    /**
     * Generate a logical path in [language] from a physical path [physPath]; if [withCodes], use
     * the annotated form of each code, i.e. "code|text|".
     */
    open fun annotatedPath(physPath: String, language: String, withCodes: Boolean): String {
        require(language.isNotEmpty()) { "a_lang_valid" }
        val ogPhysPath = OgPath(physPath)
        val ogLogPath = OgPath(ogPhysPath)
        for (i in 0 until ogPhysPath.count) {
            val physItem = ogPhysPath.itemAt(i)
            if (physItem.isAddressable) {
                val idCode = physItem.objectId
                ogLogPath.itemAt(i).objectId = when {
                    Adl2TermCodeTools.isValidIdCode(idCode) && terminology.hasIdCode(idCode) -> {
                        val text = terminology.termDefinition(language, idCode).text
                        if (withCodes) Adl2TermCodeTools.annotatedCode(idCode, text, "") else text
                    }
                    else -> idCode
                }
            }
        }
        return ogLogPath.asString()
    }

    /**
     * Generate a logical path in [language] from a physical path [physPath]: each addressable
     * segment's object id is replaced by the text of its id-code, or cleared if it has none in
     * the terminology; non-addressable segments' object ids are cleared.
     */
    open fun semanticPath(physPath: String, language: String): OgPath {
        val ogPhysPath = OgPath(physPath)
        val result = OgPath(ogPhysPath)
        for (i in 0 until ogPhysPath.count) {
            val physItem = ogPhysPath.itemAt(i)
            val resultItem = result.itemAt(i)
            resultItem.objectId = when {
                !physItem.isAddressable -> ""

                // it's a code of a child node of a container attribute, so must be in terminology
                Adl2TermCodeTools.isValidIdCode(physItem.objectId) ->
                    if (terminology.hasIdCode(physItem.objectId)) terminology.termDefinition(language, physItem.objectId).text else ""

                // TODO (from the Eiffel original): obsolete, since archetype ids are no longer used in the node_id of C_ARCHETYPE_ROOT
                ArchetypeHrid.isValidAdl2Id(physItem.objectId) -> ArchetypeHrid.makeFromString(physItem.objectId).conceptId

                else -> ""
            }
        }
        return result
    }

    /**
     * Table of descriptions in [language] of [paths], keyed by path: each description is formed
     * from the [semanticPath] of the path, with the segments separated by [delimiter]; a
     * segment is its object id if addressable, else its attribute name. Paths with an empty
     * description (i.e. the root) are not included.
     */
    fun interfaceDescriptions(language: String, paths: List<String>, delimiter: String): Map<String, String> {
        require(language.isNotEmpty()) { "a_lang_valid" }

        val result = linkedMapOf<String, String>()
        paths.forEach { path ->
            val description = semanticPath(path, language)
                .joinToString(delimiter) { it -> if (it.isAddressable) it.objectId else it.attrName }
            if (description.isNotEmpty())
                result[path] = description
        }
        return result
    }

    /**
     * Table of tags in [language] for [paths], keyed by path, suitable as identifiers in XSDs and
     * programming languages: each is the path's description (see [interfaceDescriptions])
     * converted by [InterfaceTags.fromDescription], with [delimiter] (e.g. "_", "-" or empty, to
     * control the lexical style).
     */
    fun interfaceTags(language: String, paths: List<String>, delimiter: String): Map<String, String> =
        interfaceDescriptions(language, paths, delimiter).mapValues { (_, description) -> InterfaceTags.fromDescription(description, delimiter) }

    /** Table of interface tags in [language] for [allPaths] (see [interfaceTags]), keyed by path. */
    fun allInterfaceTags(language: String, delimiter: String): Map<String, String> =
        interfaceTags(language, allPaths, delimiter)

    /**
     * Descriptions in [language] of the paths to objects with an RM type matching
     * [rmTypeMatcher] (see [interfaceDescriptions]), keyed by path.
     */
    fun locatableDescriptions(language: String, delimiter: String, rmTypeMatcher: (String) -> Boolean): Map<String, String> =
        interfaceDescriptions(language, pathsMatchingRmType(rmTypeMatcher), delimiter)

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
                            if (item.isAddressable && Adl2TermCodeTools.isIdCode(item.objectId))
                                result.getOrPut(item.objectId) { mutableListOf() }.add(node)
                        }
                    }
                } else if (node is CObject && Adl2TermCodeTools.isIdCode(node.nodeId) && !node.nodeId.startsWith(Adl2TermCodeTools.PRIMITIVE_NODE_ID))
                    result.getOrPut(node.nodeId) { mutableListOf() }.add(node)
            }
            return result
        }

    /**
     * The complex objects of the definition with a default value (`.default matches {...}`),
     * each with its default value (see [CComplexObject.defaultObject]).
     */
    val defaultObjects: List<Pair<CComplexObject, CComplexObject>>
        get() = buildList {
            CIterator(definition).doAllOnEntry { node, _ ->
                (node as? CComplexObject)?.defaultObject?.let { it -> add(node to it) }
            }
        }

    /**
     * Table of {list of [CTerminologyCode] nodes, code} for term codes which appear in archetype
     * nodes as data. Keys are local value codes, e.g. "at44", including assumed values (which
     * are at-codes that can occur with an ac-code) and default values. Doesn't include id-codes.
     */
    val valueCodesIndex: Map<String, List<CTerminologyCode>>
        get() {
            val result = mutableMapOf<String, MutableList<CTerminologyCode>>()
            CIterator(definition).doAllOnEntry { node, _ ->
                if (node is CTerminologyCode) {
                    if (Adl2TermCodeTools.isValidValueCode(node.constraint)) {
                        val list = result.getOrPut(node.constraint) { mutableListOf() }
                        if (list.none { it -> it === node }) list.add(node)
                    }
                    listOfNotNull(node.assumedValue, node.defaultValue).forEach { av ->
                        val list = result.getOrPut(av) { mutableListOf() }
                        if (list.none { it -> it === node }) list.add(node)
                    }
                }
            }
            return result
        }

    /**
     * Table of {[CTerminologyCode], code} keyed by ac-codes (doesn't include [CTerminologyCode]s
     * containing only an at-code; use [valueCodesIndex] for that).
     */
    val termConstraintsIndex: Map<String, CTerminologyCode>
        get() {
            val result = mutableMapOf<String, CTerminologyCode>()
            CIterator(definition).doAllOnEntry { node, _ ->
                if (node is CTerminologyCode && Adl2TermCodeTools.isValidValueSetCode(node.constraint)) {
                    result[node.constraint] = node
                }
            }
            return result
        }

    /** Table of {list of [CComplexObjectProxy], target path}, i.e. use_nodes keyed by the path they point to. */
    val useNodeIndex: Map<String, List<CComplexObjectProxy>>
        get() {
            val result = mutableMapOf<String, MutableList<CComplexObjectProxy>>()
            CIterator(definition).doAllOnEntry { node, _ ->
                if (node is CComplexObjectProxy) {
                    result.getOrPut(node.targetPath) { mutableListOf() }.add(node)
                }
            }
            return result
        }

    /**
     * Table of {list of [CArchetypeRoot], archetype ref}, i.e. use_archetype nodes keyed by
     * archetype ref. Only the outermost [CArchetypeRoot]s are found (the walk stops at each one).
     */
    val suppliersIndex: Map<String, List<CArchetypeRoot>>
        get() {
            val result = mutableMapOf<String, MutableList<CArchetypeRoot>>()
            CIterator(definition).doAtSurface(
                { node, _ ->
                    if (node is CArchetypeRoot) {
                        result.getOrPut(node.archetypeRef) { mutableListOf() }.add(node)
                    }
                },
                { node -> node is CArchetypeRoot }
            )
            return result
        }

    /** List of archetype slots in this archetype. */
    val slotIndex: List<ArchetypeSlot>
        get() {
            val result = mutableListOf<ArchetypeSlot>()
            CIterator(definition).doAllOnEntry { node, _ ->
                if (node is ArchetypeSlot) result.add(node)
            }
            return result
        }

    /** List of [CComplexObject]s that have attribute tuples (second-order constraints). */
    val tupleParentIndex: List<CComplexObject>
        get() {
            val result = mutableListOf<CComplexObject>()
            CIterator(definition).doAllOnEntry { node, _ ->
                if (node is CComplexObject && node.hasAttributeTuples) result.add(node)
            }
            return result
        }

    /**
     * Table of {list of rule-expression archetype-path references, target path}. Always empty for
     * now: [rules] holds only raw [Assertion] source text pending the EL expression model (see
     * [Assertion]'s class doc), so there are no parsed path references to index.
     */
    val rulesIndex: Map<String, List<Assertion>>
        get() = emptyMap()

    /**
     * List of codes found in the terminology that are not referenced anywhere in the archetype
     * definition, nor as the aliases of the [rmOverlay] (e.g. `[local::at0.1]`).
     */
    val terminologyUnusedTermCodes: List<String>
        get() {
            val result = mutableListOf<String>()

            val idCodes = idCodesIndex
            terminology.idCodes.filterTo(result) { it -> !idCodes.containsKey(it) }

            val valueCodes = mutableSetOf<String>()
            terminology.valueSets.values.forEach { vs -> valueCodes.addAll(vs.members) }
            valueCodes.addAll(valueCodesIndex.keys)
            terminology.valueCodes.filterTo(result) { it -> it !in valueCodes }

            val constraintCodes = termConstraintsIndex
            terminology.valueSetCodes.filterTo(result) { it -> !constraintCodes.containsKey(it) }

            result.remove(conceptId)
            result.removeAll(rmOverlayAliasCodes)
            return result
        }

    /** The local codes used as aliases in the [rmOverlay], e.g. `at0.1` of `[local::at0.1]`. */
    val rmOverlayAliasCodes: Set<String>
        get() = rmOverlay?.rmVisibility?.values?.mapNotNull { it ->
            it.alias?.takeIf { alias -> alias.substringBefore("::").equals(LOCAL_TERMINOLOGY_ID, ignoreCase = true) }?.substringAfter("::")
        }?.toSet() ?: emptySet()

    // -------- Status Setting --------

    fun setDifferential() {
        isDifferential = true
        terminology.isDifferential = true
    }

    fun setFlat() {
        isDifferential = false
        terminology.isDifferential = false
    }

    fun setGeneratedFlat() {
        setFlat()
        isGenerated = true
    }

    fun setGeneratedDifferential() {
        setDifferential()
        isGenerated = true
    }

    // -------- Modification --------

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

    fun addLanguage(languageTag: String) {
        terminology.addLanguage(languageTag)
    }

    fun setOriginalLanguage(language: String) {
        terminology.setOriginalLanguage(language)
    }

    /** Rebuild any cached state after changes to definition or rules structure. */
    open fun rebuild() {
        if (isSpecialised)
            rollUpInheritanceStatus()
        isDirty = false
        pathMapCache = null

        // update highest id code in terminology
        extractHighestAddedIdCodes()
    }

    /** Remove all term and constraint codes from the terminology that the definition doesn't use. */
    fun removeTerminologyUnusedCodes() {
        terminologyUnusedTermCodes.forEach { it ->
            terminology.removeDefinition(it)
            terminology.removeTermBindings(it)
            terminology.removeValueSet(it)
        }
    }

    // -------- Duplication --------

    /** A deep copy of this archetype. Equivalent of the Eiffel `deep_twin`. */
    open fun deepCopy(): Archetyped =
        Archetyped(ArchetypeHrid.makeFromString(archetypeId.physicalId), definition.deepCopy(), terminology.deepCopy())
            .also { it -> copyStateTo(it) }

    /**
     * Copy the state of this archetype other than its id, definition and terminology to [target],
     * a new archetype made by [deepCopy], or by one of the `makeFromOther` functions of
     * [Template]/[OperationalTemplate] (the Eiffel `make_from_other`).
     */
    internal open fun copyStateTo(target: Archetyped) {
        copyArchetypedStateTo(target)
    }

    /**
     * Copy the state of this class (not of a descendant) to [target], as [copyStateTo] does: e.g.
     * of a [Template] to the [OperationalTemplate] made from it, of another class.
     */
    internal fun copyArchetypedStateTo(target: Archetyped) {
        target.parentArchetypeId = parentArchetypeId
        // assertions are immutable, so can be shared with the copy
        target.rules = rules?.toMutableList()
        target.rmOverlay = rmOverlay?.deepCopy()
        target.isDifferential = isDifferential
        target.isValid = isValid
        target.isDirty = isDirty
        target.isGenerated = isGenerated
    }

    // -------- Flattening --------

    /**
     * Overlay specific parts of this (flat) archetype with elements from the differential
     * archetype [diff], as preparation for the full flattening process. The following items from
     * [diff] are used: archetype id, parent archetype id, languages (this archetype's
     * terminology is reduced to [diff]'s languages, and its original language set from it), and
     * the definition root node id.
     */
    open fun overlayDifferential(diff: Archetyped) {
        require(isFlat) { "Is_flat" }
        require(diff.isDifferential) { "Differential_valid" }
        require(diff.specialisationDepth == specialisationDepth + 1) { "Valid_specialisation_relationship" }

        // identifiers
        archetypeId = ArchetypeHrid.makeFromString(diff.archetypeId.physicalId)
        parentArchetypeId = diff.parentArchetypeId

        // adjust languages
        terminology.reduceLanguagesTo(diff.terminology.languagesAvailable)
        setOriginalLanguage(diff.terminology.originalLanguage)

        // set definition root code to the one from `diff`
        definition.setRootNodeId(diff.conceptId)
    }

    // -------- Implementation --------

    /**
     * Set rolled-up specialisation statuses in nodes of [definition]; only useful to call for
     * specialised archetypes. Converted from the Eiffel `roll_up_inheritance_status` plus its
     * `C_ROLLUP_BUILDER` visitor (see [CRollupBuilder]).
     */
    private fun rollUpInheritanceStatus() {
        require(isSpecialised) { "is_specialised" }
        CObjectVisitorIterator(definition, CRollupBuilder()).doAll()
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
                } else
                    highestAddedIdCode = maxOf(highestAddedIdCode, codeIdx)
            }
        }
        highestAddedIdCode = maxOf(highestAddedIdCode, terminology.highestIdCode())
        for ((parentCode, idx) in highestRedefinedIdCodes) {
            val terminologyIdx = terminology.highestRedefinedCodeIndex()[parentCode]
            if (terminologyIdx != null && idx < terminologyIdx)
                highestRedefinedIdCodes[parentCode] = terminologyIdx
        }
    }
}
