package org.splashform.adl14Converter

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

// ---- The OET model ----

/**
 * An Ocean Template Editor (`.oet`) template, as read by [OetReader]: its id, name, description,
 * root archetype inclusion ([definition]), and annotations. The schema is the openEHR
 * `CompositionTemplate.xsd` (ITS-XML, OET).
 */
class OetTemplate(id: String, name: String, description: OetDescription, definition: OetInclusion, annotations: List<OetAnnotation>) {

    val id: String = id

    val name: String = name

    val description: OetDescription = description

    val definition: OetInclusion = definition

    val annotations: List<OetAnnotation> = annotations
}

/** The description of a template. */
class OetDescription {

    val originalAuthor: MutableMap<String, String> = linkedMapOf()

    var lifecycleState: String? = null

    var purpose: String? = null

    var use: String? = null

    var misuse: String? = null

    val keywords: MutableList<String> = mutableListOf()

    val otherDetails: MutableMap<String, String> = linkedMapOf()
}

/**
 * An archetype included in a template (`definition`, `Content`, `Item`, `Items`,
 * `activityDescription`), at [path] in the including archetype (null for the root), with the
 * template's [rules] on it, and the archetypes it includes.
 */
class OetInclusion(archetypeId: String, rmType: String?, path: String?) {

    val archetypeId: String = archetypeId

    /** The `xsi:type` of the inclusion, e.g. `CLUSTER`. */
    val rmType: String? = rmType

    val path: String? = path

    var conceptName: String? = null

    var name: String? = null

    var min: Int? = null

    var max: Int? = null

    var hideOnForm: Boolean = false

    var annotation: String? = null

    val rules: MutableList<OetRule> = mutableListOf()

    val inclusions: MutableList<OetInclusion> = mutableListOf()

    /** True if the template constrains the archetype (so that an overlay is needed for it). */
    val hasConstraints: Boolean
        get() = rules.isNotEmpty() || inclusions.isNotEmpty()
}

/** A rule on a node of an included archetype, at [path] (with ADL 1.4 codes). */
class OetRule(path: String) {

    val path: String = path

    var min: Int? = null

    var max: Int? = null

    var name: String? = null

    var isClone: Boolean = false

    var default: String? = null

    var hideOnForm: Boolean = false

    var annotation: String? = null

    var constraint: OetConstraint? = null

    var nameConstraint: OetConstraint.Text? = null

    /** The event types allowed (`eventConstraint`), e.g. `PointInTime`. */
    var allowedEventType: String? = null
}

/** A value constraint of a rule. */
sealed class OetConstraint {

    /**
     * A text constraint: [includedValues] are texts, or coded terms `T::code::rubric`;
     * [excludedValues] are coded terms, e.g. `local::at0008`. If not [limitToList], the values are
     * suggestions. [termQuery] is a terminology query (terminology id, query name).
     */
    class Text : OetConstraint() {
        val includedValues: MutableList<String> = mutableListOf()
        val excludedValues: MutableList<String> = mutableListOf()
        var limitToList: Boolean = true
        var termQuery: Pair<String, String>? = null
    }

    /** The data value types allowed, by their OET names, e.g. `Quantity`, `Coded_text`. */
    class Multiple : OetConstraint() {
        val includedTypes: MutableList<String> = mutableListOf()
    }

    /** A quantity constraint: magnitudes by unit, or the units included or excluded. */
    class Quantity : OetConstraint() {
        val unitMagnitudes: MutableList<OetUnitMagnitude> = mutableListOf()
        val includedUnits: MutableList<String> = mutableListOf()
        val excludedUnits: MutableList<String> = mutableListOf()
    }

    /** A count (integer) constraint. */
    class Count : OetConstraint() {
        var range: OetRange? = null
    }

    /** A duration constraint: a pattern of the fields allowed, e.g. `PYM`, and a range of ISO 8601 durations. */
    class Duration : OetConstraint() {
        var pattern: String? = null
        var range: OetRange? = null
    }
}

/** A range: [min] and [max] as text, included if [includesMin], [includesMax]. */
class OetRange(min: String?, max: String?, includesMin: Boolean, includesMax: Boolean) {
    val min: String? = min
    val max: String? = max
    val includesMin: Boolean = includesMin
    val includesMax: Boolean = includesMax
}

/** The magnitude range and precision allowed for a unit of a quantity. */
class OetUnitMagnitude(unit: String, range: OetRange, precision: Int?) {
    val unit: String = unit
    val range: OetRange = range
    val precision: Int? = precision
}

/** An annotation of a node, at [path] (in the OET template form, e.g. `[openEHR-EHR-...]/content[...]/...`). */
class OetAnnotation(path: String, items: Map<String, String>) {
    val path: String = path
    val items: Map<String, String> = items
}

// ---- Reader ----

/** Reads `.oet` files (XML) into [OetTemplate]s. */
object OetReader {

    private const val XSI_NS: String = "http://www.w3.org/2001/XMLSchema-instance"
    private val INCLUSION_ELEMENTS: Set<String> = setOf("Items", "Item", "Content", "activityDescription")

    fun read(file: File): OetTemplate {
        val factory = DocumentBuilderFactory.newInstance().also { it -> it.isNamespaceAware = true }
        val root = factory.newDocumentBuilder().parse(file).documentElement
        require(root.localName == "template") { "not an OET template: ${file.name}" }
        val definition = requireNotNull(child(root, "definition")) { "no definition in ${file.name}" }
        val annotations = children(root, "annotations").map { it ->
            OetAnnotation(it.getAttribute("path"), items(child(it, "items")))
        }
        return OetTemplate(text(child(root, "id")) ?: "", text(child(root, "name")) ?: file.nameWithoutExtension,
            description(child(root, "description")), inclusion(definition), annotations)
    }

    private fun description(e: Element?): OetDescription = OetDescription().also { d ->
        if (e == null) return@also
        d.originalAuthor.putAll(items(child(e, "original_author")))
        d.lifecycleState = text(child(e, "lifecycle_state"))
        child(e, "details")?.let { details ->
            d.purpose = text(child(details, "purpose"))
            d.use = text(child(details, "use"))
            d.misuse = text(child(details, "misuse"))
            child(details, "keywords")?.let { k -> children(k, "item").mapNotNullTo(d.keywords) { it -> text(it) } }
        }
        d.otherDetails.putAll(items(child(e, "other_details")))
    }

    private fun inclusion(e: Element): OetInclusion {
        val result = OetInclusion(e.getAttribute("archetype_id"), e.getAttributeNS(XSI_NS, "type").substringAfter(":").ifEmpty { null },
            e.getAttribute("path").ifEmpty { null })
        result.conceptName = e.getAttribute("concept_name").ifEmpty { null }
        result.name = e.getAttribute("name").ifEmpty { null }
        result.min = e.getAttribute("min").toIntOrNull()
        result.max = e.getAttribute("max").toIntOrNull()
        result.hideOnForm = e.getAttribute("hide_on_form") == "true"
        result.annotation = e.getAttribute("annotation").ifEmpty { null }
        elements(e).forEach { c ->
            when (c.localName) {
                "Rule" -> result.rules.add(rule(c))
                in INCLUSION_ELEMENTS -> result.inclusions.add(inclusion(c))
                // the inclusions and rules of the composition's context, with paths from the composition
                "Context" -> elements(c).forEach { cc ->
                    when (cc.localName) {
                        "Rule" -> result.rules.add(rule(cc))
                        in INCLUSION_ELEMENTS -> result.inclusions.add(inclusion(cc))
                    }
                }
            }
        }
        return result
    }

    private fun rule(e: Element): OetRule = OetRule(e.getAttribute("path")).also { r ->
        r.min = e.getAttribute("min").toIntOrNull()
        r.max = e.getAttribute("max").toIntOrNull()
        r.name = e.getAttribute("name").ifEmpty { null }
        r.isClone = e.getAttribute("clone") == "true"
        r.default = e.getAttribute("default").ifEmpty { null }
        r.hideOnForm = e.getAttribute("hide_on_form") == "true"
        r.annotation = e.getAttribute("annotation").ifEmpty { null }
        child(e, "constraint")?.let { it -> r.constraint = constraint(it) }
        child(e, "nameConstraint")?.let { it -> r.nameConstraint = textConstraint(it) }
        child(e, "eventConstraint")?.let { it -> r.allowedEventType = text(child(it, "allowedType")) }
    }

    private fun constraint(e: Element): OetConstraint? = when (e.getAttributeNS(XSI_NS, "type").substringAfter(":")) {
        "textConstraint" -> textConstraint(e)
        "multipleConstraint" -> OetConstraint.Multiple().also { m -> children(e, "includedTypes").mapNotNullTo(m.includedTypes) { it -> text(it) } }
        "quantityConstraint" -> OetConstraint.Quantity().also { q ->
            children(e, "unitMagnitude").forEach { um ->
                q.unitMagnitudes.add(OetUnitMagnitude(text(child(um, "unit")) ?: "", range(um), text(child(um, "precision"))?.toIntOrNull()))
            }
            children(e, "includedUnits").mapNotNullTo(q.includedUnits) { it -> text(it) }
            children(e, "excludedUnits").mapNotNullTo(q.excludedUnits) { it -> text(it) }
        }
        "countConstraint" -> OetConstraint.Count().also { it -> it.range = range(e) }
        "durationConstraint" -> OetConstraint.Duration().also { it ->
            it.pattern = text(child(e, "pattern"))
            it.range = range(e)
        }
        else -> null
    }

    private fun textConstraint(e: Element): OetConstraint.Text = OetConstraint.Text().also { t ->
        children(e, "includedValues").mapNotNullTo(t.includedValues) { it -> text(it) }
        children(e, "excludedValues").mapNotNullTo(t.excludedValues) { it -> text(it) }
        t.limitToList = e.getAttribute("limitToList") != "false"
        child(e, "termQueryId")?.let { it -> t.termQuery = Pair(it.getAttribute("terminologyID"), it.getAttribute("queryName")) }
    }

    private fun range(e: Element): OetRange =
        OetRange(text(child(e, "minMagnitude")), text(child(e, "maxMagnitude")),
            text(child(e, "includesMinimum")) != "false", text(child(e, "includesMaximum")) != "false")

    /** The `item`s (`key`, `value`) of [e]. */
    private fun items(e: Element?): Map<String, String> =
        e?.let { it -> children(it, "item").mapNotNull { item ->
            text(child(item, "key"))?.let { k -> k to (text(child(item, "value")) ?: "") }
        }.toMap() } ?: emptyMap()

    private fun elements(e: Element): List<Element> =
        (0 until e.childNodes.length).mapNotNull { i -> e.childNodes.item(i) as? Element }

    private fun children(e: Element, name: String): List<Element> = elements(e).filter { it -> it.localName == name }

    private fun child(e: Element, name: String): Element? = children(e, name).firstOrNull()

    private fun text(e: Element?): String? = e?.textContent?.trim()?.ifEmpty { null }
}
