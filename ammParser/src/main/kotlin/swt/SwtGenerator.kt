package org.splashform.swt

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.splashform.aom2.model.archetype.OperationalTemplate
import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.primitive.CBoolean
import org.splashform.aom2.model.primitive.CDate
import org.splashform.aom2.model.primitive.CDateTime
import org.splashform.aom2.model.primitive.CDuration
import org.splashform.aom2.model.primitive.CInteger
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.primitive.CReal
import org.splashform.aom2.model.primitive.CString
import org.splashform.aom2.model.primitive.CTemporal
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.model.primitive.CTime
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.bmmModel.metaModel.feature.BmmProperty
import org.splashform.bmmModel.metaModel.metaClass.BmmClass
import org.splashform.bmmModel.metaModel.metaClass.BmmEnumeration
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.bmmModel.metaModel.type.BmmModelType
import org.splashform.stringEvaluator.BmmStringEvaluator
import kotlin.random.Random

/** Which RM attributes not constrained in an OPT are generated (see [SwtGenerator]). */
enum class SwtRmAttributes(val title: String) {
    MANDATORY("Mandatory"),
    SOME_OPTIONAL("Mandatory + some optional"),
    ALL("All")
}

/**
 * A path element of a SPLASH web template (swt): its [name] (with `:n` if [isIndexed]), the
 * values of its builtin attributes, by suffix (`_type` for the type of its object, where it
 * differs from that of its RM attribute), and its [children]; [depth]: the number of segments
 * of its path (1 for the root).
 */
class SwtNode(name: String, isIndexed: Boolean, depth: Int) {

    val name: String = name

    val isIndexed: Boolean = isIndexed

    val depth: Int = depth

    val values: MutableMap<String, JsonElement> = linkedMapOf()

    val children: MutableList<SwtNode> = mutableListOf()

    /** True if its value is that of the path element itself (a single value, no children): no suffix. */
    val isBare: Boolean
        get() = values.size == 1 && children.isEmpty() && !values.containsKey(SwtGenerator.TYPE_SUFFIX)

    val isEmpty: Boolean
        get() = values.isEmpty() && children.isEmpty()
}

/**
 * Generator of the SPLASH web template (swt) of an operational template [opt] of the RM
 * [refModel]: a tree of [SwtNode]s ([generate]), written in flat or structured form by
 * [SwtWriter]. The rules use only the facts of the BMM model of the RM (whether a class or type
 * is builtin, an enumeration, abstract, a container; the mandatory properties; the feature
 * groups), never the names of RM classes:
 *
 * - each object of the OPT, or RM-only object, is a path element, named from the text of its
 *   term (in [language], else `en`, else the original language) if it has one, else from its RM
 *   attribute; indexed (`:0`) if its attribute is a container;
 * - except an object of a container type ([isContainerType]) of a single-valued attribute, or of a
 *   container attribute with at most one item: its constrained attributes are those of its
 *   parent's element (its RM-only ones, having no element, are not generated);
 * - the attributes of builtin or enumerated types are values of the element of their object, by
 *   their names (suffixes, after [SUFFIX_SEPARATOR]): the atom of an atomic builtin type; else the
 *   string computed by the `as_string` function of the type in the BMM ([BmmStringEvaluator]), if it
 *   has one; else an object of the values of its properties; `_type` giving the type of the
 *   object where it differs from the type of its attribute;
 * - of the alternative objects of a single-valued attribute, the first is named as above, the
 *   next ones from their terms, else their RM types;
 * - the properties of the feature group [INFRASTRUCTURE_GROUP] are excluded;
 * - no path has more than [maxPathDepth] segments (by default [MAX_PATH_DEPTH]): deeper elements
 *   are left out (counted in [pathsTruncated]);
 * - the mandatory RM attributes not constrained in the OPT are generated, recursively, and those
 *   of the objects of the OPT that are optional, prefixed by [OPTIONAL_PREFIX] (none for now), as [rmAttributes] says; an
 *   abstract type as its first concrete descendant.
 *
 * [codeShown] gives the form in which to show a code of the archetype with the given id (e.g. in
 * ADL 1.4 coding).
 */
class SwtGenerator(opt: OperationalTemplate, refModel: BmmModel, language: String?,
                   rmAttributes: SwtRmAttributes = SwtRmAttributes.MANDATORY,
                   codeShown: (String, String) -> String = { code, _ -> code }, maxPathDepth: Int = MAX_PATH_DEPTH) {

    companion object {
        /** The feature group whose properties are excluded. */
        const val INFRASTRUCTURE_GROUP: String = "infrastructure"

        /** The prefix of the names of optional RM attributes not constrained in the OPT (none for now). */
        const val OPTIONAL_PREFIX: String = ""

        /** The separator of the suffix (the name of a builtin attribute) of a path, e.g. `systolic/value.magnitude`. */
        const val SUFFIX_SEPARATOR: String = "."

        /** The suffix of the type of an object, where it differs from that of its attribute. */
        const val TYPE_SUFFIX: String = "_type"

        const val DEFAULT_LANGUAGE: String = "en"

        /** The most segments a path may have (e.g. through templates included in templates); deeper elements are left out. */
        const val MAX_PATH_DEPTH: Int = 20

        /** The deepest RM-only objects are generated. */
        private const val MAX_RM_ONLY_DEPTH: Int = 6

        /**
         * The id of a path element from [text] (see the Simplified Formats spec): characters other
         * than letters, digits, `_`, `.` and `-` as `_`, underscores consolidated, lower case,
         * trimmed of underscores; `id` if empty; `a` before a leading digit.
         */
        fun nodeId(text: String): String {
            val id = text.replace(Regex("""[^\p{IsAlphabetic}0-9_.\-]"""), "_").replace(Regex("_+"), "_").lowercase().trim('_')
            return when {
                id.isEmpty() -> "id"
                id[0].isDigit() -> "a$id"
                else -> id
            }
        }

        /** The base name of the type [typeName] (without its generic parameters). */
        fun baseTypeName(typeName: String): String = typeName.substringBefore('<').trim()
    }

    val opt: OperationalTemplate = opt

    val refModel: BmmModel = refModel

    val rmAttributes: SwtRmAttributes = rmAttributes

    private val codeShown: (String, String) -> String = codeShown

    /** The most segments a path may have (by default [MAX_PATH_DEPTH]). */
    val maxPathDepth: Int = maxPathDepth

    /** The language of the texts: [language] if the OPT has it, else `en`, else its original language. */
    val language: String = listOfNotNull(language, DEFAULT_LANGUAGE).firstOrNull { it -> opt.terminology.termDefinitions.containsKey(it) }
        ?: opt.originalLanguage

    /** Chooses the optional RM attributes generated if [rmAttributes] is [SwtRmAttributes.SOME_OPTIONAL]: the same each time. */
    private val random: Random = Random(opt.archetypeId.physicalId.hashCode())

    private val flatClasses: MutableMap<String, BmmClass?> = mutableMapOf()

    /** Evaluates the string forms of the values of non-atomic builtin classes (`as_string`). */
    private val stringEvaluator: BmmStringEvaluator = BmmStringEvaluator(refModel)

    private val containerTypes: MutableMap<String, Boolean> = mutableMapOf()

    /** The base names of the declared types of the single-valued properties of the classes of the RM. */
    private val singleValuedTypes: Set<String> by lazy {
        refModel.classDefinitions.values.flatMap { cls ->
            cls.features.values.filterIsInstance<BmmProperty>().filter { it -> !it.isContainer }.map { it -> baseTypeName(it.bmmType.typeBaseName) }
        }.toSet()
    }

    private val rootType: String = baseTypeName(opt.definition.rmTypeName)

    /** The number of path elements left out of the last swt generated, being deeper than [maxPathDepth] segments. */
    var pathsTruncated: Int = 0
        private set

    /** The id of the root: the concept id of the template and its major version, e.g. `t_amniotomy.v1`. */
    val rootId: String = "${opt.archetypeId.conceptId}.v${opt.archetypeId.majorVersion}"

    // ---- Generation ----

    /** The swt of [opt]: its root path element. */
    fun generate(): SwtNode {
        pathsTruncated = 0
        val root = SwtNode(rootId, false, 1)
        flatClass(opt.definition.rmTypeName)?.let { it -> fillObject(root, opt.definition, it, emptyList()) }
        return root
    }

    /**
     * Add to [node] the content of the object [co] (null for an RM-only object) of the class
     * [cls]: its attributes constrained, and the RM-only ones, in the order of the class's
     * properties; [rmOnlyStack]: the classes of the RM-only objects it is in.
     */
    private fun fillObject(node: SwtNode, co: CComplexObject?, cls: BmmClass, rmOnlyStack: List<String>) =
        fillObject(node, co, generatedAttributes(co, cls), rmOnlyStack)

    /** As [fillObject], with the [attributes] generated of the object (see [generatedAttributes]). */
    private fun fillObject(node: SwtNode, co: CComplexObject?, attributes: List<GeneratedAttribute>, rmOnlyStack: List<String>) {
        attributes.forEach { it ->
            when (val ca = it.constraint) {
                null -> addRmOnly(node, it.property, !it.property.isMandatory, rmOnlyStack)
                else -> addConstrained(node, ca, it.property, co!!)
            }
        }
        uniqueNames(node)
    }

    /** An attribute generated of an object: its RM [property], and its [constraint] in the OPT, if any (else RM-only). */
    private class GeneratedAttribute(property: BmmProperty, constraint: CAttribute?) {
        val property: BmmProperty = property
        val constraint: CAttribute? = constraint
    }

    /**
     * The attributes generated of the object [co] (null for an RM-only object) of the class
     * [cls], in the order of the class's properties: those constrained (and not prohibited), the
     * mandatory RM-only ones, and, of an object of the OPT, the optional ones as [rmAttributes]
     * says (of an RM-only object, only its mandatory ones, so that the RM is not expanded
     * without end).
     */
    private fun generatedAttributes(co: CComplexObject?, cls: BmmClass): List<GeneratedAttribute> =
        properties(cls).mapNotNull { prop ->
            val ca = co?.attributes?.firstOrNull { it -> it.rmAttributeName == prop.name }
            when {
                ca != null -> if (ca.existence?.isProhibited != true) GeneratedAttribute(prop, ca) else null
                prop.isMandatory -> GeneratedAttribute(prop, null)
                co != null && (rmAttributes == SwtRmAttributes.ALL || rmAttributes == SwtRmAttributes.SOME_OPTIONAL && random.nextBoolean()) ->
                    GeneratedAttribute(prop, null)
                else -> null
            }
        }

    /** Add to [node] the objects of the constrained attribute [ca] (of the RM property [prop]) of [co]. */
    private fun addConstrained(node: SwtNode, ca: CAttribute, prop: BmmProperty, co: CComplexObject) {
        val objects = ca.children.filter { it -> it.occurrences?.isProhibited != true }
        val first = objects.firstOrNull() ?: return
        when {
            // a builtin value: the first (e.g. of the rows of a tuple)
            first is CPrimitiveObject -> node.values[prop.name] = primitiveValue(first, co)
            ca.isMultiple -> {
                val atMostOne = ca.cardinality?.interval?.let { it -> !it.upperUnbounded && it.upper <= 1 } ?: false
                objects.filterIsInstance<CComplexObject>().forEach { it -> addObject(node, it, prop, true, atMostOne, null) }
            }
            else -> objects.filterIsInstance<CComplexObject>().forEachIndexed { i, obj ->
                // the next alternatives named from their terms, else their types
                val alternativeName = if (i == 0) null else termText(obj)?.let { it -> nodeId(it) } ?: nodeId(baseTypeName(obj.rmTypeName))
                addObject(node, obj, prop, false, false, alternativeName)
            }
        }
    }

    /**
     * Add to [node] the object [obj] of the RM property [prop]: [isIndexed] if of a container
     * attribute, [atMostOne] if that has at most one item; named [alternativeName] if given.
     */
    private fun addObject(node: SwtNode, obj: CComplexObject, prop: BmmProperty, isIndexed: Boolean, atMostOne: Boolean, alternativeName: String?) {
        val cls = flatClass(obj.rmTypeName) ?: return
        if (cls.isBuiltin || cls is BmmEnumeration) {
            node.values[alternativeName ?: prop.name] = rmValue(cls, emptyList())
            return
        }
        val attributes = generatedAttributes(obj, cls)
        when {
            // a container of a single-valued attribute: no path element of its own, so only its
            // constrained attributes (its RM-only ones would have no path element to be of)
            alternativeName == null && isContainerType(cls, attributes) && (!isIndexed || atMostOne) ->
                fillObject(node, obj, attributes.filter { it -> it.constraint != null }, emptyList())
            // no path deeper than MAX_PATH_DEPTH segments (e.g. of templates included in templates)
            node.depth >= maxPathDepth -> pathsTruncated++
            else -> {
                val child = SwtNode(alternativeName ?: termText(obj)?.let { it -> nodeId(it) } ?: prop.name, isIndexed, node.depth + 1)
                if (baseTypeName(obj.rmTypeName) != baseTypeName(prop.bmmType.unitaryType.typeBaseName))
                    child.values[TYPE_SUFFIX] = JsonPrimitive(obj.rmTypeName)
                fillObject(child, obj, attributes, emptyList())
                node.children.add(child)
            }
        }
    }

    /** Add to [node] the RM-only attribute [prop] ([isOptional] if not mandatory), unless it would recurse. */
    private fun addRmOnly(node: SwtNode, prop: BmmProperty, isOptional: Boolean, rmOnlyStack: List<String>) {
        val name = (if (isOptional) OPTIONAL_PREFIX else "") + prop.name
        val declared = propertyClass(prop)
        if (declared == null || declared.isBuiltin || declared is BmmEnumeration) {
            node.values[name] = rmValue(declared, rmOnlyStack)
            return
        }
        if (declared.name in rmOnlyStack || rmOnlyStack.size >= MAX_RM_ONLY_DEPTH)
            return
        val cls = if (declared.isAbstract) firstConcreteDescendant(declared) ?: return else declared
        val stack = rmOnlyStack + declared.name
        val attributes = generatedAttributes(null, cls)
        // an RM-only container of a single-valued attribute: nothing (see addObject)
        if (isContainerType(cls, attributes) && !prop.isContainer)
            return
        if (node.depth >= maxPathDepth) {
            pathsTruncated++
            return
        }
        val child = SwtNode(name, prop.isContainer, node.depth + 1)
        if (cls !== declared)
            child.values[TYPE_SUFFIX] = JsonPrimitive(cls.name)
        fillObject(child, null, attributes, stack)
        node.children.add(child)
    }

    /** Make the names of the children of [node] unique: the next ones with a name taken get `_1`, `_2`, ... */
    private fun uniqueNames(node: SwtNode) {
        val counts = mutableMapOf<String, Int>()
        val renamed = node.children.map { child ->
            val n = counts.getOrDefault(child.name, 0)
            counts[child.name] = n + 1
            if (n == 0) child else SwtNode("${child.name}_$n", child.isIndexed, child.depth).also { it ->
                it.values.putAll(child.values)
                it.children.addAll(child.children)
            }
        }
        node.children.clear()
        node.children.addAll(renamed)
    }

    // ---- RM ----

    /** The class [typeName] (by its base name), flattened; null if the RM has none. */
    private fun flatClass(typeName: String): BmmClass? =
        flatClasses.getOrPut(baseTypeName(typeName)) {
            val name = baseTypeName(typeName)
            if (refModel.hasClassDefinition(name)) runCatching { refModel.classDefinition(name).asFlatProperties() }.getOrNull() else null
        }

    /** The class of the (item) type of [prop], flattened; null if none (e.g. a formal generic parameter). */
    private fun propertyClass(prop: BmmProperty): BmmClass? =
        (prop.bmmType.unitaryType.effectiveType as? BmmModelType)?.definingClass?.let { it -> flatClass(it.name) }

    /** The properties of the flat class [cls], in their order, but those of the feature group [INFRASTRUCTURE_GROUP]. */
    private fun properties(cls: BmmClass): List<BmmProperty> =
        cls.featureGroups.values.filter { it -> it.name != INFRASTRUCTURE_GROUP }
            .flatMap { it -> it.features.values.filterIsInstance<BmmProperty>() }

    /**
     * True if an object of [cls] whose attributes generated are [attributes] is of a container
     * type: [cls] is not the root type of the OPT, conforms to the declared type of a
     * single-valued property of some class, and one of the [attributes], constrained in the OPT
     * or mandatory in the RM (not an optional RM-only one), is a container of a non-builtin type.
     */
    private fun isContainerType(cls: BmmClass, attributes: List<GeneratedAttribute>): Boolean =
        isContainerCandidate(cls) && attributes.any { it ->
            (it.constraint != null || it.property.isMandatory) && it.property.isContainer &&
                propertyClass(it.property)?.let { c -> !c.isBuiltin } ?: true
        }

    /** True if [cls] is not the root type of the OPT, and conforms to the declared type of a single-valued property of some class. */
    private fun isContainerCandidate(cls: BmmClass): Boolean =
        containerTypes.getOrPut(cls.name) {
            cls.name != rootType && (cls.allAncestorTypes + cls.name).any { it -> baseTypeName(it) in singleValuedTypes }
        }

    /** The first concrete descendant of [cls] (in the order of the RM), flattened; null if none. */
    private fun firstConcreteDescendant(cls: BmmClass): BmmClass? {
        val own = if (refModel.hasClassDefinition(cls.name)) refModel.classDefinition(cls.name) else cls
        own.immediateDescendants.forEach { it ->
            val found = if (!it.isAbstract) it else firstConcreteDescendant(it)
            if (found != null) return flatClass(found.name)
        }
        return null
    }

    // ---- Values ----

    /** An example value of an RM-only attribute of the builtin or enumerated class [cls] (any value if null). */
    private fun rmValue(cls: BmmClass?, rmOnlyStack: List<String>): JsonElement {
        if (cls == null) return JsonPrimitive("string")
        if (cls is BmmEnumeration)
            return JsonPrimitive(cls.values.firstOrNull()?.name ?: cls.name)
        val name = cls.name.lowercase()
        return when {
            name.contains("date_time") || name.contains("datetime") -> JsonPrimitive(EXAMPLE_DATE_TIME)
            name.contains("date") -> JsonPrimitive(EXAMPLE_DATE)
            name.contains("time") -> JsonPrimitive(EXAMPLE_TIME)
            name.contains("duration") -> JsonPrimitive(EXAMPLE_DURATION)
            name.startsWith("bool") -> JsonPrimitive(true)
            name.startsWith("integer") || name == "octet" -> JsonPrimitive(1)
            name == "real" || name == "double" || name == "decimal" -> JsonPrimitive(1.0)
            name.startsWith("uri") -> JsonPrimitive("https://example.org")
            // a builtin class with properties (not atomic): its string form (as_string in the BMM),
            // else an object of the values of its properties
            properties(cls).isNotEmpty() && cls.name !in rmOnlyStack && rmOnlyStack.size < MAX_RM_ONLY_DEPTH -> {
                val value = JsonObject(properties(cls).filter { it -> it.isMandatory }.associate { it -> it.name to builtinOrObjectValue(it, rmOnlyStack + cls.name) })
                stringEvaluator.asString(value, cls)?.let { it -> JsonPrimitive(it) } ?: value
            }
            else -> JsonPrimitive("string")
        }
    }

    private fun builtinOrObjectValue(prop: BmmProperty, rmOnlyStack: List<String>): JsonElement {
        val cls = propertyClass(prop)
        val cleared = if (cls != null && cls.isAbstract) firstConcreteDescendant(cls) else cls
        return when {
            cleared == null || cleared.isBuiltin || cleared is BmmEnumeration -> rmValue(cleared, rmOnlyStack)
            cleared.name in rmOnlyStack || rmOnlyStack.size >= MAX_RM_ONLY_DEPTH -> JsonObject(emptyMap())
            else -> JsonObject(properties(cleared).filter { it -> it.isMandatory }.associate { it -> it.name to builtinOrObjectValue(it, rmOnlyStack + cleared.name) })
        }
    }

    /** An example value of the constraint [cpo], of an attribute of [owner]: its default, or assumed value, else the first valid. */
    private fun primitiveValue(cpo: CPrimitiveObject, owner: CComplexObject): JsonElement =
        when (cpo) {
            is CString -> JsonPrimitive(cpo.defaultValue ?: cpo.assumedValue ?: cpo.values.firstOrNull() ?: "string")
            is CBoolean -> JsonPrimitive(cpo.defaultValue ?: cpo.assumedValue ?: cpo.allowedValues.firstOrNull() ?: true)
            is CInteger -> JsonPrimitive(cpo.defaultValue ?: cpo.assumedValue ?: cpo.intervals.firstOrNull()?.let { it -> it.lower ?: it.upper } ?: 1)
            is CReal -> JsonPrimitive(cpo.defaultValue ?: cpo.assumedValue ?: cpo.intervals.firstOrNull()?.let { it -> it.lower ?: it.upper } ?: java.math.BigDecimal("1.0"))
            is CTerminologyCode -> JsonPrimitive(codeValue(cpo, owner))
            is CTemporal -> JsonPrimitive(cpo.defaultValue ?: cpo.assumedValue ?: temporalValue(cpo))
            else -> JsonPrimitive(cpo.defaultValueText ?: "string")
        }

    private fun temporalValue(c: CTemporal): String =
        when (c) {
            is CDateTime -> EXAMPLE_DATE_TIME
            is CDate -> EXAMPLE_DATE
            is CTime -> EXAMPLE_TIME
            // the lower bound of the interval of the pattern, if any (`PD/|P14D..P99D|`)
            is CDuration -> c.pattern?.substringAfter('|', "")?.substringBefore("..")?.trim('|', '>', '<', '=', ' ')
                ?.takeIf { it -> it.startsWith("P") } ?: EXAMPLE_DURATION
            else -> c.pattern ?: "string"
        }

    /** The code of [ctc] (of an attribute of [owner]), as `terminology::code`: its default or assumed value, else the first of its value set. */
    private fun codeValue(ctc: CTerminologyCode, owner: CComplexObject): String {
        // the value set's members from the terminology, if the constraint has not got them
        val members = ctc.valueSetExpanded.ifEmpty { terminologyOf(owner).firstNotNullOfOrNull { it -> it.valueSets[ctc.constraint]?.members } ?: emptyList() }
        val code = ctc.defaultValue ?: ctc.assumedValue ?: members.firstOrNull() ?: ctc.constraint
        return if (code.contains("::")) code else "$LOCAL_TERMINOLOGY::${codeShown(code, archetypeOf(owner))}"
    }

    // ---- Terminology ----

    /** The text of the term of the node id of [obj], in [language]; null if none. */
    private fun termText(obj: CObject): String? =
        terminologyOf(obj).firstNotNullOfOrNull { it -> it.termDefinitions[language]?.get(obj.nodeId)?.text }

    /**
     * The terminologies of the codes of [node]: of the archetype it is in (that of the nearest
     * archetype root above it, the root of an included archetype having a code of the archetype
     * it is in), then the OPT's.
     */
    private fun terminologyOf(node: ArchetypeConstraint): List<ArchetypeTerminology> {
        val id = archetypeOf(node)
        return listOfNotNull(opt.componentTerminologies[id], opt.terminology)
    }

    /** The id of the archetype the codes of [node] are of: of the nearest included archetype root above it, else the OPT's. */
    private fun archetypeOf(node: ArchetypeConstraint): String {
        var csr: ArchetypeConstraint? = if (node is CArchetypeRoot) node.parent else node
        while (csr != null) {
            if (csr is CArchetypeRoot && csr !== opt.definition && opt.hasComponentTerminology(csr.archetypeRef))
                return csr.archetypeRef
            csr = csr.parent
        }
        return opt.archetypeId.physicalId
    }
}

/** The terminology of local codes, in the values of codes. */
const val LOCAL_TERMINOLOGY: String = "local"

private const val EXAMPLE_DATE_TIME: String = "2026-01-01T12:00:00"
private const val EXAMPLE_DATE: String = "2026-01-01"
private const val EXAMPLE_TIME: String = "12:00:00"
private const val EXAMPLE_DURATION: String = "PT1H"

/** Writes the swt of [root] (see [SwtGenerator]) in flat or structured form. */
object SwtWriter {

    /** The flat form: an object of the values by path (`a/b:0/c.suffix`). */
    fun flat(root: SwtNode): JsonObject {
        val entries = linkedMapOf<String, JsonElement>()
        fun walk(node: SwtNode, prefix: String) {
            val path = prefix + node.name + (if (node.isIndexed) ":0" else "")
            when {
                node.isBare -> entries[path] = node.values.values.first()
                else -> node.values.forEach { (suffix, value) -> entries["$path${SwtGenerator.SUFFIX_SEPARATOR}$suffix"] = value }
            }
            node.children.forEach { it -> walk(it, "$path/") }
        }
        walk(root, "")
        return JsonObject(entries)
    }

    /**
     * The structured form: each path element an array (of its instances) of objects, with its
     * values as `.suffix` members, and its children; the array of a bare element is of its value.
     */
    fun structured(root: SwtNode): JsonObject {
        fun content(node: SwtNode): JsonElement =
            when {
                node.isBare -> node.values.values.first()
                else -> JsonObject(node.values.mapKeys { (suffix, _) -> SwtGenerator.SUFFIX_SEPARATOR + suffix } +
                    node.children.associate { it -> it.name to JsonArray(listOf(content(it))) })
            }
        return JsonObject(mapOf(root.name to content(root)))
    }
}
