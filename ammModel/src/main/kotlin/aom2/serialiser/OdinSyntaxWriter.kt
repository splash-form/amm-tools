package org.splashform.aom2.serialiser

import org.splashform.aom2.model.archetype.RmOverlay

import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.resource.ResourceAnnotations
import org.splashform.resource.ResourceDescription
import org.splashform.resource.TranslationDetails

/**
 * Writer of the ODIN sections of an ADL2 archetype (language, description, terminology,
 * annotations, component_terminologies), from the in-memory objects. Each section's output is a
 * block of ODIN text indented one level, as found under the section keyword in an ADL2 file.
 *
 * In the Eiffel original, this is done by converting the objects to a generic DT tree, which is
 * then serialised by a generic ODIN serialiser; since ODIN is obsolete, it is done here with
 * specific code for each object. The ordering of the items follows that of the openEHR AWB output.
 */
class OdinSyntaxWriter : AnySerialiser {

    companion object {
        /** Terminology id of the language codes used in the language and description sections. */
        const val LANGUAGE_TERMINOLOGY_ID: String = "ISO_639-1"
    }

    override val symbols: Map<Int, String> = emptyMap()

    override val formatItems: Map<Int, String> = AnySerialiser.NATIVE_FORMAT_ITEMS

    // ---------------- Sections ----------------

    /** The language section of an operational template: its [languages] (it has no original language or translations). */
    fun optLanguageSection(languages: List<String>): String {
        val out = OdinBuilder(1)
        out.termCodeList("languages", LANGUAGE_TERMINOLOGY_ID, languages)
        return out.toString()
    }

    /** The language section, from the original language and [translations]. */
    fun languageSection(originalLanguage: String, translations: Map<String, TranslationDetails>): String {
        val out = OdinBuilder(1)
        out.termCode("original_language", LANGUAGE_TERMINOLOGY_ID, originalLanguage)
        if (translations.isNotEmpty())
            out.obj("translations") {
                translations.forEach { (lang, trans) ->
                    out.keyedObj(lang) {
                        out.termCode("language", LANGUAGE_TERMINOLOGY_ID, trans.language)
                        out.stringMap("author", trans.author)
                        trans.accreditation?.let { it -> out.string("accreditation", it) }
                        out.stringMap("other_details", trans.otherDetails)
                    }
                }
            }
        return out.toString()
    }

    /** The description section, from [description]. */
    fun descriptionSection(description: ResourceDescription): String {
        val out = OdinBuilder(1)
        out.string("lifecycle_state", description.lifecycleState)
        out.stringMap("original_author", description.originalAuthor)
        out.stringIfNotEmpty("original_namespace", description.originalNamespace)
        out.stringIfNotEmpty("original_publisher", description.originalPublisher)
        out.stringList("other_contributors", description.otherContributors)
        out.stringIfNotEmpty("custodian_namespace", description.custodianNamespace)
        out.stringIfNotEmpty("custodian_organisation", description.custodianOrganisation)
        out.stringIfNotEmpty("copyright", description.copyright)
        out.stringIfNotEmpty("licence", description.licence)
        out.stringMap("ip_acknowledgements", description.ipAcknowledgements)
        out.stringMap("references", description.references)
        description.resourcePackageUri?.let { it -> out.string("resource_package_uri", it) }
        out.stringMap("conversion_details", description.conversionDetails)
        out.stringMap("other_details", description.otherDetails)
        if (description.details.isNotEmpty())
            out.obj("details") {
                description.details.forEach { (lang, item) ->
                    out.keyedObj(lang) {
                        out.termCode("language", LANGUAGE_TERMINOLOGY_ID, item.language)
                        out.string("purpose", item.purpose)
                        out.stringIfNotEmpty("use", item.use)
                        out.stringIfNotEmpty("misuse", item.misuse)
                        out.stringList("keywords", item.keywords)
                        out.stringMap("original_resource_uri", item.originalResourceUri)
                        out.stringMap("other_details", item.otherDetails)
                    }
                }
            }
        return out.toString()
    }

    /** The terminology section, from [terminology]. */
    fun terminologySection(terminology: ArchetypeTerminology): String =
        OdinBuilder(1).also { it -> writeTerminology(it, terminology) }.toString()

    /** The rm_overlay section, from [rmOverlay]. */
    fun rmOverlaySection(rmOverlay: RmOverlay): String {
        val out = OdinBuilder(1)
        out.obj("rm_visibility") {
            rmOverlay.rmVisibility.forEach { (path, v) ->
                out.keyedObj(path) {
                    v.visibility?.let { it -> out.string("visibility", it.keyword) }
                    v.alias?.let { it -> out.termCode("alias", it.substringBefore("::"), it.substringAfter("::")) }
                }
            }
        }
        return out.toString()
    }

    /** The annotations section, from [annotations]. */
    fun annotationsSection(annotations: ResourceAnnotations): String {
        val out = OdinBuilder(1)
        out.obj("documentation") {
            annotations.documentation.forEach { (lang, pathTable) ->
                out.keyedObj(lang) {
                    pathTable.forEach { (path, items) -> out.keyedStringMap(path, items) }
                }
            }
        }
        return out.toString()
    }

    /**
     * The component_terminologies section of an operational template, from
     * [componentTerminologies]; as in the Eiffel original, the terminologies are inside a
     * `component_terminologies = <...>` attribute, since an ODIN document can't consist of keyed
     * objects only.
     */
    fun componentTerminologiesSection(componentTerminologies: Map<String, ArchetypeTerminology>): String {
        val out = OdinBuilder(1)
        out.obj("component_terminologies") {
            componentTerminologies.forEach { (archId, terminology) ->
                out.keyedObj(archId) { writeTerminology(out, terminology) }
            }
        }
        return out.toString()
    }

    // ---------------- Implementation ----------------

    private fun writeTerminology(out: OdinBuilder, terminology: ArchetypeTerminology) {
        out.obj("term_definitions") {
            terminology.termDefinitions.forEach { (lang, terms) ->
                out.keyedObj(lang) {
                    terms.forEach { (code, term) ->
                        out.keyedObj(code) {
                            out.string("text", term.text)
                            out.string("description", term.description)
                            term.otherItems.forEach { (key, value) -> out.string(key, value) }
                        }
                    }
                }
            }
        }
        if (terminology.termBindings.isNotEmpty())
            out.obj("term_bindings") {
                terminology.termBindings.forEach { (terminologyId, bindings) ->
                    out.keyedObj(terminologyId) {
                        bindings.forEach { (key, binding) -> out.keyedRaw(key, binding) }
                    }
                }
            }
        if (terminology.valueSets.isNotEmpty())
            out.obj("value_sets") {
                terminology.valueSets.forEach { (code, valueSet) ->
                    out.keyedObj(code) {
                        out.string("id", valueSet.id)
                        out.stringList("members", valueSet.members)
                    }
                }
            }
    }

    /** Builder of indented ODIN text, starting at [initialIndent]. */
    private inner class OdinBuilder(initialIndent: Int) {

        private val text: StringBuilder = StringBuilder()

        private var indent: Int = initialIndent

        /** `name = <"value">` */
        fun string(name: String, value: String) {
            line("$name = <${quoted(value)}>")
        }

        fun stringIfNotEmpty(name: String, value: String) {
            if (value.isNotEmpty())
                string(name, value)
        }

        /** `name = <"v1", "v2", ...>`, or `name = <"v1", ...>` for a single value; nothing if [values] is empty. */
        fun stringList(name: String, values: List<String>) {
            if (values.isNotEmpty())
                line("$name = <${stringListText(values)}>")
        }

        /** `name = <[terminologyId::c1], [terminologyId::c2], ...>`, or `<[terminologyId::c1], ...>` for one code; nothing if [codes] is empty. */
        fun termCodeList(name: String, terminologyId: String, codes: List<String>) {
            if (codes.isNotEmpty()) {
                val items = codes.map { it -> "[$terminologyId::$it]" }
                line("$name = <" + (if (items.size == 1) "${items.first()}, ..." else items.joinToString(formatItem(AnySerialiser.FMT_LIST_ITEM_SEPARATOR))) + ">")
            }
        }

        /** `name = <[terminologyId::code]>` */
        fun termCode(name: String, terminologyId: String, code: String) {
            line("$name = <[$terminologyId::$code]>")
        }

        /** `name = < ["k1"] = <"v1"> ... >`; nothing if [map] is empty. */
        fun stringMap(name: String, map: Map<String, String>) {
            if (map.isNotEmpty())
                obj(name) { map.forEach { (key, value) -> line("[${quoted(key)}] = <${quoted(value)}>") } }
        }

        /** `["key"] = < ["k1"] = <"v1"> ... >` */
        fun keyedStringMap(key: String, map: Map<String, String>) {
            keyedObj(key) { map.forEach { (k, value) -> line("[${quoted(k)}] = <${quoted(value)}>") } }
        }

        /** `["key"] = <value>`, with [value] output as is, e.g. a URI. */
        fun keyedRaw(key: String, value: String) {
            line("[${quoted(key)}] = <$value>")
        }

        /** `name = < ... >`, with [body] output inside. */
        fun obj(name: String, body: () -> Unit) {
            block("$name = <", body)
        }

        /** `["key"] = < ... >`, with [body] output inside. */
        fun keyedObj(key: String, body: () -> Unit) {
            block("[${quoted(key)}] = <", body)
        }

        override fun toString(): String = text.toString()

        private fun block(opening: String, body: () -> Unit) {
            line(opening)
            indent++
            body()
            indent--
            line(">")
        }

        private fun line(str: String) {
            text.append(createIndent(indent)).append(str).append(formatItem(AnySerialiser.FMT_NEWLINE))
        }

        private fun stringListText(values: List<String>): String =
            if (values.size == 1)
                "${quoted(values.first())}, ..."
            else
                values.joinToString(formatItem(AnySerialiser.FMT_LIST_ITEM_SEPARATOR)) { it -> quoted(it) }

        private fun quoted(str: String): String = "\"" + clean(str) + "\""
    }
}
