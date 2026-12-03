package org.splashform.adl14Converter

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.amm2Comparator.ArchetypeComparator
import org.splashform.amm2Flattener.ArchetypeFlattener
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.archetype.MultiplicityInterval
import org.splashform.aom2.model.archetype.Template
import org.splashform.aom2.model.archetype.TemplateOverlay
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CAttributeTuple
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CComplexObjectProxy
import org.splashform.aom2.model.constraint.CIterator
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.constraint.Cardinality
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
import org.splashform.aom2.model.primitive.ValueInterval
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.aom2.model.terminology.ArchetypeTerm
import org.splashform.aom2.model.terminology.ValueSet
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.grammarUtils.logger.CompileStatusReporter
import org.splashform.resource.ResourceDescription
import org.splashform.resource.ResourceDescriptionItem
import java.math.BigDecimal

/**
 * Converts Archetype Designer templates ([AdJsonTemplate], `.t.json`) to ADL 2 templates, with
 * an overlay for each of their overlays (Task18), on the conversions of the archetypes of the
 * repository (in [context], which also names the templates and overlays, as for OET).
 *
 * Each artefact (the template, specialising its root archetype, and each overlay, specialising
 * an included archetype) is made from its AD definition, a differential nested from the root, as
 * an ADL 2 differential: its ADL 1.4 codes are converted through the code maps of the
 * conversions of its parents, and the objects without node ids (e.g. the data values of an
 * `ELEMENT`) take those of the parent's objects they match, by RM type (or a specialisation of
 * those, for a narrower type). It is then flattened onto its parent, and differentiated again
 * with the comparator, so that what AD repeats of the parent is removed.
 *
 *  - The template's id is made from its name (`templateId`), its version from its `sem_ver`
 *    (else [DEFAULT_VERSION]); the overlays are named as for OET.
 *  - A `use_archetype` of an AD overlay refers to the overlay made of it; one of a template
 *    (`referenceType: templateId`) to the template converted with that name.
 *  - Term constraints: a value set of the artefact (`ac0.1`) or a local code are converted as
 *    they are; `openehr` codes become value codes bound to them; the codes of an AD local list
 *    (`includedExternalTerminologyCodes`, e.g. of `local_terms`) become new local codes, with
 *    their texts as terms, in a new value set (the codes themselves, which mean nothing, are
 *    dropped); those of a real terminology (a URI, e.g. `http://snomed.info/id/`) the same, but
 *    bound to the codes; a SNOMED refset named in the terminology id, with no codes, a value set
 *    code bound to the refset.
 *  - `defaultValue`s become default objects (`.default`); empty ones are dropped.
 *  - `targetPath` becomes a `use_node`.
 *  - Terms: those of the template's original language; a code with none there takes its term in
 *    another language, else (a specialised code) its parent's.
 *
 * What is not well formed, or not found (an archetype, an overlay, a template referred to), is an
 * error; what is not converted, a warning. The template and its overlays are in the template's
 * original language only.
 */
class AdJsonTemplateConverter(context: TemplateConversionContext) {

    companion object {
        /** The version of a template with no `sem_ver`. */
        const val DEFAULT_VERSION: String = "1.0.0"

        /** The version of the overlays made. */
        const val OVERLAY_VERSION: String = "1.0.0"

        private val VERSION_REGEX: Regex = Regex("""^[0-9]+\.[0-9]+\.[0-9]+(-(alpha|beta|rc)(\.[0-9]+)?)?$""")
        private val CODE_REGEX: Regex = Regex("""\b(?:at|ac)[0-9]+(?:\.[0-9]+)*\b""")
        private val PREDICATE_CODE_REGEX: Regex = Regex("""\[(at[0-9]+(?:\.[0-9]+)*)""")
        private const val SNOMED_URI: String = "http://snomed.info/id/"
        private const val SNOMED_TERMINOLOGY: String = "SNOMED-CT"
        private const val OPENEHR_TERMINOLOGY: String = "openehr"
        private const val LOCAL_TERMINOLOGY: String = "local"
        private val PRIMITIVE_TYPES: Set<String> = setOf("C_STRING", "C_INTEGER", "C_REAL", "C_BOOLEAN", "C_DURATION", "C_DATE_TIME", "C_DATE", "C_TIME", "C_TERMINOLOGY_CODE")

        /**
         * The ADL 2 version of the `sem_ver` [semVer] (e.g. `1.0.0-alpha.37`; `1.0.0-alpha7` as
         * `1.0.0-alpha.7`); null if it is not one.
         */
        fun version(semVer: String): String? {
            val fixed = semVer.trim().replace(Regex("""-(alpha|beta|rc)([0-9]+)$"""), "-$1.$2")
            return fixed.takeIf { it -> VERSION_REGEX.matches(it) }
        }
    }

    private val context: TemplateConversionContext = context

    /** The semantic ids of the templates of the repository (see [reserve]), by name. */
    private val templateIds: MutableMap<String, String> = mutableMapOf()

    /**
     * Reserve the names and ids of [templates] (all those of the repository), so that overlays
     * don't take their ids, and references to them by name (`referenceType: templateId`) can be
     * resolved.
     */
    fun reserve(templates: Collection<AdJsonTemplate>) {
        context.reserveTemplateNames(templates.map { it -> it.name })
        templates.forEach { it -> templateIds[it.name] = semanticId(templateId(it)) }
    }

    /** The id of the template made of [template]: `<RM class>.t_<name>.v<version>`. */
    fun templateId(template: AdJsonTemplate): String {
        val rmClass = template.root.parentArchetypeId.substringBeforeLast(".").substringBeforeLast(".")
        val version = template.semVer?.let { it -> version(it) } ?: DEFAULT_VERSION
        return "$rmClass.${TemplateConversionContext.conceptId(template.name)}.v$version"
    }

    private fun semanticId(id: String): String = id.substringBeforeLast(".v") + ".v" + id.substringAfterLast(".v").substringBefore(".")

    /** The conversion of [template]. */
    fun convert(template: AdJsonTemplate): OetConversion {
        val messages = Adl14ConversionMessages()
        if (template.semVer != null && version(template.semVer) == null)
            messages.error("sem_ver ${template.semVer} not a version; the template has version $DEFAULT_VERSION")
        val root = context.resolve(template.root.parentArchetypeId, messages)
        if (root?.archetype == null) {
            messages.error("root archetype ${template.root.parentArchetypeId} not found in any version")
            return OetConversion(null, emptyList(), emptyMap(), messages)
        }
        return try {
            TemplateBuild(template, root, messages).run()
        } catch (e: IllegalArgumentException) {
            messages.error("not converted: ${e.message} (${e.stackTrace.firstOrNull()})")
            OetConversion(null, emptyList(), emptyMap(), messages)
        } catch (e: IllegalStateException) {
            messages.error("not converted: ${e.message} (${e.stackTrace.firstOrNull()})")
            OetConversion(null, emptyList(), emptyMap(), messages)
        }
    }

    // ---- One template ----

    private inner class TemplateBuild(template: AdJsonTemplate, root: Adl14Conversion, messages: Adl14ConversionMessages) {

        private val template: AdJsonTemplate = template

        private val root: Adl14Conversion = root

        private val messages: Adl14ConversionMessages = messages

        private val language: String = template.originalLanguage

        private val conceptId: String = TemplateConversionContext.conceptId(template.name)

        private val overlays: MutableList<TemplateOverlay> = mutableListOf()

        private val codeMaps: MutableMap<String, List<Map<String, String>>> = linkedMapOf()

        /** The counter of the new codes of the template and its overlays, so that no two are the same. */
        private val codeCounter: Adl14CodeCounter = Adl14CodeCounter()

        fun run(): OetConversion {
            val id = templateId(template)
            val diff = build(template.root, root, id) ?: return OetConversion(null, emptyList(), emptyMap(), messages)
            val result = Template.makeFromOther(diff)
            result.description = description()
            result.translations.clear()
            result.setOverlays(overlays.map { it -> it.archetypeId.physicalId })
            return OetConversion(result, overlays, codeMaps, messages)
        }

        /**
         * The differential form of the artefact [artefactId] made of [artefact] (specialising the
         * archetype converted in [conversion]); null (reported) if it could not be made.
         */
        fun build(artefact: AdJsonArtefact, conversion: Adl14Conversion, artefactId: String): AuthoredArchetype? {
            val parent = conversion.archetype!!
            val definitionJson = artefact.definition ?: return null.also { _ -> messages.error("$artefactId: no definition") }
            val rmModel = ArchetypeEnv.modelForArchetypeId(parent.archetypeId)
            val depth = parent.specialisationDepth + 1
            val usedCodes = conversion.lineageCodeMaps.flatMap { it -> it.values }.toSet() + CODE_REGEX.findAll(artefact.json.toString()).map { it -> it.value }
            val codes = Adl14Codes(usedCodes, depth, codeCounter)
            val build = ArtefactBuild(artefact, artefactId, conversion, codes, rmModel, depth)

            val rootCode = Adl2TermCodeTools.newRootIdCodeAtLevel(depth)
            codes.register(rootCode, "at0000" + ".1".repeat(depth))
            val definition = build.complexObject(definitionJson, null, rootCode) as? CComplexObject
                ?: return null.also { _ -> messages.error("$artefactId: definition not converted") }

            val diff = AuthoredArchetype.makeEmptyDifferentialChild(depth, ArchetypeHrid.makeFromString(artefactId), parent.archetypeId.physicalId,
                parent.rmRelease, language)
            diff.definition = definition
            build.fillTerminology(diff, rootText(artefact, artefactId, parent))
            diff.rebuild()

            // the overlays included by the use_archetype nodes
            build.overlayRoots.forEach { (sub, conversionAndId) -> buildOverlay(sub, conversionAndId.first, conversionAndId.second) }

            codeMaps[artefactId] = listOf(codes.codeMap) + conversion.lineageCodeMaps
            val flatParent = if (parent.isValid) parent else parent.deepCopy().also { it -> it.isValid = true }
            val flat = try {
                ArchetypeFlattener.flatten(flatParent, diff, rmModel)
            } catch (e: Exception) {
                messages.error("$artefactId: not flattened onto ${parent.archetypeId.physicalId}: ${e.message ?: e}")
                return null
            }
            val reporter = CompileStatusReporter(artefactId)
            val result = try {
                ArchetypeComparator.differential(flatParent, flat, rmModel, false, reporter)
            } catch (e: Exception) {
                messages.error("$artefactId: not differentiated: ${e.message ?: e}")
                null
            }
            reporter.statuses.values.flatten().forEach { it -> messages.error("$artefactId: ${it.message}") }
            return result
        }

        /** The text of the root of [artefact]: the template's name; an overlay's own root term, else its parent's. */
        private fun rootText(artefact: AdJsonArtefact, artefactId: String, parent: AuthoredArchetype): Pair<String, String> {
            val parentTerm = parent.terminology.termDefinitions[language]?.get(parent.terminology.conceptCode)
            if (artefact === template.root)
                return Pair(template.name, parentTerm?.description ?: template.name)
            val own = artefact.terms(language)["at0000" + ".1".repeat(parent.specialisationDepth + 1)]
            return own?.let { it -> Pair(it.first, it.second.ifEmpty { it.first }) }
                ?: Pair(parentTerm?.text ?: artefactId, parentTerm?.description ?: "")
        }

        /** The id of a new overlay of the archetype [archetypeId], named as for OET. */
        fun overlayId(archetypeId: ArchetypeHrid): String =
            "${archetypeId.qualifiedRmClass}.${context.overlayConceptId(conceptId, archetypeId)}.v$OVERLAY_VERSION"

        /** Build the overlay [overlayId] of the AD overlay [sub], specialising the archetype converted in [conversion]. */
        private fun buildOverlay(sub: AdJsonArtefact, conversion: Adl14Conversion, overlayId: String) {
            build(sub, conversion, overlayId)?.let { diff ->
                overlays.add(TemplateOverlay.makeAll(diff.archetypeId, diff.parentArchetypeId, diff.definition, null, diff.terminology))
            }
        }

        /** The description of the template, from its AD description. */
        private fun description(): ResourceDescription {
            val d = template.description
            val author = d?.obj("originalAuthor")?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { it -> k to it } }?.toMap() ?: emptyMap()
            val result = ResourceDescription(author["name"] ?: ResourceDescription.DEFAULT_ORIGINAL_AUTHOR, language)
            author.forEach { (k, v) -> if (v.isNotEmpty()) result.putOriginalAuthorItem(k, v) }
            d?.obj("lifecycleState")?.string("codeString")?.let { it -> result.setLifecycleState(it) }
            template.otherDetails.forEach { (k, v) ->
                when (k) {
                    "licence" -> result.setLicence(v)
                    "custodian_organisation" -> result.setCustodianOrganisation(v)
                    "custodian_namespace" -> result.setCustodianNamespace(v)
                    "original_namespace" -> result.setOriginalNamespace(v)
                    "original_publisher" -> result.setOriginalPublisher(v)
                    "sem_ver", "build_uid", "MD5-CAM-1.0.1", "PARENT:MD5-CAM-1.0.1" -> {}
                    else -> if (v.isNotEmpty()) result.putOtherDetailsItem(k, v)
                }
            }
            result.putConversionDetailsItem("source", "Archetype Designer template ${template.name}")
            result.putConversionDetailsItem("tool", Adl14ArchetypeConverter.TOOL_NAME)
            val details = d?.obj("details")?.obj(language)
            val item = ResourceDescriptionItem(language, details?.string("purpose")?.takeIf { it -> it.isNotBlank() } ?: template.name)
            // a template must have a use (VDTE, non-draft version)
            item.setUse(details?.string("use")?.takeIf { it -> it.isNotBlank() } ?: OetTemplateConverter.DEFAULT_USE)
            details?.string("misuse")?.takeIf { it -> it.isNotBlank() }?.let { it -> item.setMisuse(it) }
            details?.array("keywords")?.mapNotNull { it -> (it as? JsonPrimitive)?.contentOrNull }?.distinct()?.forEach { it -> item.addKeyword(it) }
            details?.string("copyright")?.takeIf { it -> it.isNotBlank() }?.let { it -> result.setCopyright(it) }
            result.addDetail(item)
            return result
        }

        // ---- One artefact ----

        /** The conversion of the definition and terminology of [artefact] to the artefact [artefactId]. */
        private inner class ArtefactBuild(artefact: AdJsonArtefact, artefactId: String, conversion: Adl14Conversion, codes: Adl14Codes,
                                          rmModel: BmmModel, depth: Int) {

            val artefact: AdJsonArtefact = artefact

            val artefactId: String = artefactId

            val conversion: Adl14Conversion = conversion

            val codes: Adl14Codes = codes

            val rmModel: BmmModel = rmModel

            val depth: Int = depth

            /** The parent's flat form. */
            val parent: AuthoredArchetype = conversion.archetype!!

            /** The AD overlays included by use_archetype nodes, with the conversions of their archetypes and their new ids. */
            val overlayRoots: MutableList<Pair<AdJsonArtefact, Pair<Adl14Conversion, String>>> = mutableListOf()

            /** The ADL 2 node ids and value codes of the parents, by ADL 1.4 code. */
            private val parentNodeIds: Map<String, String> = reverseCodes { it -> it.startsWith(Adl2TermCodeTools.ID_CODE_LEADER) }
            private val parentValueCodes: Map<String, String> = reverseCodes { it -> !it.startsWith(Adl2TermCodeTools.ID_CODE_LEADER) }

            /** The texts of the use_archetype nodes, by node id: of what each includes (see [termOf]). */
            private val rootTexts: MutableMap<String, Pair<String, String>> = mutableMapOf()

            /** The new codes made here, with their terms (text, description). */
            private val newTerms: MutableMap<String, Pair<String, String>> = linkedMapOf()

            /** The value sets new at this level renamed to specialise the parent's (see [specialiseValueSet]). */
            private val valueSetRenames: MutableMap<String, String> = mutableMapOf()

            /** The value sets made or converted here. */
            private val valueSets: MutableMap<String, ValueSet> = linkedMapOf()

            /** The term bindings made here, by ADL 2 terminology id. */
            private val bindings: MutableMap<String, MutableMap<String, String>> = linkedMapOf()

            private fun reverseCodes(filter: (String) -> Boolean): Map<String, String> {
                val result = mutableMapOf<String, String>()
                conversion.lineageCodeMaps.reversed().forEach { map -> map.forEach { (adl2, adl14) -> if (filter(adl2)) result[adl14] = adl2 } }
                return result
            }

            /** The ADL 2 node id of the ADL 1.4 code [code]. */
            fun nodeCode(code: String): String = parentNodeIds[code] ?: codes.nodeId(code)

            /** The ADL 2 value (or value set) code of the ADL 1.4 code [code]. */
            fun valueCode(code: String): String = parentValueCodes[code] ?: codes.valueCode(code)

            private fun error(text: String) = messages.error("$artefactId: $text")

            private fun warn(text: String) = messages.warning("$artefactId: $text")

            // ---- Objects ----

            /**
             * The object of [json] (a `C_COMPLEX_OBJECT`, `C_ARCHETYPE_ROOT` or primitive), in the
             * attribute whose counterpart in the parent is [parentAttr] (null for the root), with
             * the node id [forcedId] if given.
             */
            fun complexObject(json: JsonObject, parentAttr: CAttribute?, forcedId: String? = null): CObject? {
                val type = json.string("@type")
                if (type in PRIMITIVE_TYPES) return primitive(json, parentAttr)
                val rmType = json.string("rmTypeName") ?: return null.also { _ -> error("object with no rmTypeName") }
                return when (type) {
                    "C_ARCHETYPE_ROOT" -> archetypeRoot(json, rmType)
                    "C_COMPLEX_OBJECT" -> {
                        val counterpart = forcedId?.let { _ -> parent.definition } ?: counterpart(json, rmType, parentAttr)
                        val nodeId = forcedId ?: nodeIdOf(json, rmType, counterpart)
                        // a node redefining (or inheriting) a node the parent hasn't got (e.g. of another revision of it)
                        if (forcedId == null && counterpart == null && json.string("nodeId") != null && parentCodeOf(nodeId) != null)
                            return null.also { _ ->
                                val legacy = json.string("nodeId")!!
                                error("$rmType[$legacy] refers to ${legacy.substringBeforeLast(".")}, not in ${parent.archetypeId.physicalId} at this place; left out")
                            }
                        json.string("targetPath")?.let { target ->
                            return CComplexObjectProxy(rmType, nodeId, convertPath(target)).also { it -> occurrences(json)?.let { o -> it.setOccurrences(o) } }
                        }
                        val occurrences = occurrences(json)
                        if (occurrences != null && occurrences.upper == 0 && !occurrences.upperUnbounded) {
                            // a prohibited object: by the id of the parent's object (VSONPI), and with no content
                            // (AD repeats the parent's under it)
                            return CComplexObject(rmType, counterpart?.nodeId ?: nodeId).also { it -> it.setOccurrences(occurrences) }
                        }
                        val result = CComplexObject(rmType, nodeId)
                        occurrences?.let { it -> result.setOccurrences(it) }
                        json.objects("attributes").forEach { it -> attribute(it, result, counterpart as? CComplexObject)?.let { a -> result.putAttribute(a) } }
                        json.objects("attributeTuples").forEach { it -> tuple(it, result, counterpart as? CComplexObject) }
                        json.obj("defaultValue")?.let { it -> defaultValue(it, result) }
                        if (json["attributeCustomizations"] != null)
                            warn("attribute customizations (aliases) of $rmType[$nodeId] not converted")
                        result
                    }
                    else -> null.also { _ -> error("object of @type $type not converted") }
                }
            }

            /** The object of the parent that [json] (of [rmType]) redefines, in [parentAttr]: by node id, else by RM type. */
            private fun counterpart(json: JsonObject, rmType: String, parentAttr: CAttribute?): CObject? {
                val children = parentAttr?.children ?: return null
                val nodeId = json.string("nodeId")
                if (nodeId != null) {
                    val code = nodeCode(nodeId)
                    val parentCode = parentCodeOf(code)
                    return children.firstOrNull { it -> it.nodeId == code || it.nodeId == parentCode }
                }
                return children.firstOrNull { it -> it.rmTypeName == rmType }
                    ?: children.firstOrNull { it -> conforms(rmType, it.rmTypeName) }
            }

            /**
             * The node id of [json] (of [rmType]): its own, converted; else that of the parent's
             * object [counterpart] (specialised, if of another type); else a new one.
             */
            private fun nodeIdOf(json: JsonObject, rmType: String, counterpart: CObject?): String {
                json.string("nodeId")?.let { it -> return nodeCode(it) }
                return when {
                    counterpart == null -> codes.newNodeId()
                    counterpart.rmTypeName == rmType -> counterpart.nodeId
                    else -> conversion.lineageCodeMaps.firstNotNullOfOrNull { it -> it[counterpart.nodeId] }
                        ?.let { it -> codes.newSpecialisedNodeId(it) } ?: codes.newNodeId()
                }
            }

            /** The code of the parent that [code] specialises (or [code], if inherited); null if it is new at this level. */
            private fun parentCodeOf(code: String): String? =
                when {
                    !Adl2TermCodeTools.isValidCode(code) -> null
                    Adl2TermCodeTools.specialisationDepthFromCode(code) < depth -> code
                    Adl2TermCodeTools.codeExistsAtLevel(code, depth - 1) -> Adl2TermCodeTools.codeAtLevel(code, depth - 1)
                    else -> null
                }

            private fun conforms(type: String, ancestor: String): Boolean =
                runCatching { rmModel.typeConformsTo(type, ancestor) }.getOrDefault(false)

            private fun attribute(json: JsonObject, owner: CComplexObject, counterpart: CComplexObject?): CAttribute? {
                val name = json.string("rmAttributeName") ?: return null.also { _ -> error("attribute with no name in ${owner.rmTypeName}") }
                val parentAttr = counterpart?.attributes?.firstOrNull { it -> it.rmAttributeName == name }
                val existence = json.string("existence")?.let { it -> multiplicity(it, "existence of $name") }
                val cardinality = json.obj("cardinality")?.let { it ->
                    it.string("interval")?.let { i -> multiplicity(i, "cardinality of $name") }?.let { interval ->
                        Cardinality(interval, (it["ordered"] as? JsonPrimitive)?.booleanOrNull ?: true, (it["unique"] as? JsonPrimitive)?.booleanOrNull ?: false)
                    }
                }
                val isMultiple = parentAttr?.isMultiple ?: runCatching { rmModel.propertyAtPath(owner.rmTypeName, name).isContainer }.getOrElse { _ ->
                    // as the ADL 1.4 converter does (e.g. DV_QUANTITY.property, a computed property)
                    warn("constraint on $name, not a property of the RM type ${owner.rmTypeName}")
                    cardinality != null
                }
                val result = if (isMultiple) CAttribute.makeMultiple(name, existence, cardinality) else CAttribute.makeSingle(name, existence)
                json.objects("children").forEach { it ->
                    val child = complexObject(it, parentAttr) ?: return@forEach
                    if (child !is CPrimitiveObject && result.children.any { other -> other.nodeId == child.nodeId }) {
                        val newId = parentCodeOf(child.nodeId)?.let { p -> conversion.lineageCodeMaps.firstNotNullOfOrNull { m -> m[p] } }
                            ?.let { legacy -> codes.newSpecialisedNodeId(legacy) } ?: codes.newNodeId()
                        error("two objects with the node id ${child.nodeId} in ${owner.rmTypeName}[${owner.nodeId}]/$name; the second is given $newId")
                        child.setNodeId(newId)
                    }
                    result.putChild(child)
                }
                return result
            }

            /**
             * The tuple of [json] on [owner]; as plain attributes if it has one row and the
             * parent's object [counterpart] has no tuple of those attributes (as ADL 2 needs,
             * VTPIN).
             */
            private fun tuple(json: JsonObject, owner: CComplexObject, counterpart: CComplexObject?) {
                val members = json.objects("members").mapNotNull { it -> it.string("rmAttributeName") }
                val rows = json.objects("tuples")
                val parentHasTuple = counterpart?.attributeTuples?.any { it -> it.members.map { m -> m.rmAttributeName }.any { m -> m in members } } == true
                if (rows.size == 1 && !parentHasTuple) {
                    val values = rows[0].objects("members").map { it -> primitive(it) }
                    if (values.size == members.size && values.all { it -> it != null }) {
                        owner.attributes.filter { it -> it.rmAttributeName in members }.forEach { it -> owner.removeAttribute(it) }
                        members.forEachIndexed { i, name -> owner.putAttribute(CAttribute.makeSingle(name).also { it -> it.putChild(values[i]!!) }) }
                        return
                    }
                }
                // the parent's tuple of these attributes, and perhaps more (e.g. [magnitude, units, precision] for AD's
                // [units, magnitude]): in its order, AD's rows completed with the parent's values of the row with the
                // same strings (units)
                val parentTuple = counterpart?.attributeTuples?.firstOrNull { it ->
                    it.members.map { m -> m.rmAttributeName }.containsAll(members)
                }
                val allMembers = parentTuple?.members?.map { it -> it.rmAttributeName } ?: members
                val result = CAttributeTuple()
                allMembers.forEach { it -> result.putMember(CAttribute.makeSingle(it)) }
                rows.forEach { row ->
                    val given = row.objects("members").map { it -> primitive(it) }
                    if (given.size != members.size || given.any { it -> it == null })
                        return error("tuple ${members} of ${owner.rmTypeName}[${owner.nodeId}] with a row not converted; the tuple is dropped")
                    val byName = members.zip(given.map { it -> it!! }).toMap()
                    val values = if (parentTuple == null) given.map { it -> it!! }
                        else if (members.size == allMembers.size) allMembers.map { it -> byName.getValue(it) }
                        else {
                        val parentRow = parentTuple.tuples.firstOrNull { pr ->
                            members.all { name ->
                                val child = byName.getValue(name)
                                val parentValue = pr.member(parentTuple.members.indexOfFirst { m -> m.rmAttributeName == name })
                                child !is CString || parentValue !is CString || parentValue.values == child.values
                            }
                        } ?: return error("tuple ${members} of ${owner.rmTypeName}[${owner.nodeId}]: a row ${byName.values.map { it -> it.asString() }} matches no row of the parent's tuple ${allMembers}; the tuple is dropped")
                        allMembers.mapIndexed { i, name -> byName[name] ?: parentRow.member(i).deepCopy() as CPrimitiveObject }
                    }
                    result.addTuple()
                    values.forEachIndexed { i, value ->
                        result.member(i).putChild(value)
                        result.tuples.last().putMember(value)
                    }
                }
                // AD also lists the attributes of the tuple as attributes of the object
                owner.attributes.filter { it -> it.rmAttributeName in allMembers }.forEach { it -> owner.removeAttribute(it) }
                result.members.forEach { it -> owner.putAttribute(it) }
                owner.putAttributeTuple(result)
            }

            private fun archetypeRoot(json: JsonObject, rmType: String): CObject? {
                val nodeId = json.string("nodeId")?.let { it -> nodeCode(it) } ?: codes.newNodeId()
                val ref = json.string("archetypeRef") ?: return null.also { _ -> error("use_archetype $rmType[$nodeId] with no archetypeRef") }
                val result = when (json.string("referenceType")) {
                    "templateId" -> {
                        val id = templateIds[ref] ?: templateIds[ref.replace(Regex("""\.v[0-9]+$"""), "")]
                            ?: return null.also { _ -> error("template '$ref' included at $rmType[$nodeId] not found; left out") }
                        rootTexts[nodeId] = Pair(ref, ref)
                        CArchetypeRoot(rmType, nodeId, id)
                    }
                    else -> {
                        val sub = template.overlays[ref] ?: return null.also { _ -> error("overlay $ref included at $rmType[$nodeId] not in the template; left out") }
                        val subConversion = context.resolve(sub.parentArchetypeId, messages)?.takeIf { it -> it.archetype != null }
                            ?: return null.also { _ -> error("archetype ${sub.parentArchetypeId} of the overlay $ref (at $rmType[$nodeId]) not found in any version; left out") }
                        val included = subConversion.archetype!!
                        val overlayId = overlayId(included.archetypeId)
                        overlayRoots.add(Pair(sub, Pair(subConversion, overlayId)))
                        // the text of what it includes: the overlay's root term, else its archetype's
                        val includedTerm = included.terminology.termDefinitions[language]?.get(included.terminology.conceptCode)
                        val subRoot = sub.terms(language)["at0000" + ".1".repeat(included.specialisationDepth + 1)]?.takeIf { it -> it.first.isNotBlank() }
                        rootTexts[nodeId] = subRoot?.let { it -> Pair(it.first, it.second.ifEmpty { it.first }) }
                            ?: includedTerm?.let { it -> Pair(it.text, it.description) } ?: Pair(included.archetypeId.conceptId, included.archetypeId.conceptId)
                        CArchetypeRoot(rmType, nodeId, semanticId(overlayId))
                    }
                }
                occurrences(json)?.let { it -> result.setOccurrences(it) }
                return result
            }

            /** [path] (ADL 1.4 codes, e.g. `/data[at0002]/events[at0003]`) with ADL 2 node ids. */
            private fun convertPath(path: String): String =
                PREDICATE_CODE_REGEX.replace(path) { it -> "[" + nodeCode(it.groupValues[1]) }

            private fun occurrences(json: JsonObject): MultiplicityInterval? =
                json.string("occurrences")?.let { it -> multiplicity(it, "occurrences") }

            private fun multiplicity(text: String, what: String): MultiplicityInterval? =
                runCatching { MultiplicityInterval.makeFromString(text) }.getOrElse { _ -> null.also { _ -> error("$what '$text' not an interval") } }

            // ---- Primitive constraints ----

            private fun primitive(json: JsonObject, parentAttr: CAttribute? = null): CPrimitiveObject? {
                val constraint = json.array("constraint")
                return when (val type = json.string("@type")) {
                    "C_STRING" -> CString().also { it -> constraint.mapNotNull { c -> (c as? JsonPrimitive)?.contentOrNull }.forEach { s -> it.addString(s) } }
                    "C_INTEGER" -> CInteger().also { it ->
                        constraint.forEach { c -> interval(c) { s -> s.toBigDecimal().toInt() }?.let { i -> it.addInterval(i) } }
                    }
                    "C_REAL" -> CReal().also { it -> constraint.forEach { c -> interval(c) { s -> BigDecimal(s) }?.let { i -> it.addInterval(i) } } }
                    "C_BOOLEAN" -> CBoolean().also { it -> constraint.mapNotNull { c -> (c as? JsonPrimitive)?.booleanOrNull }.forEach { b -> it.allowedValues.add(b) } }
                    "C_DURATION", "C_DATE_TIME", "C_DATE", "C_TIME" -> temporal(type, json, parentAttr?.children?.filterIsInstance<CTemporal>()?.firstOrNull())
                    "C_TERMINOLOGY_CODE" -> terminologyCode(json, parentAttr?.children?.filterIsInstance<CTerminologyCode>()?.firstOrNull())
                    else -> null.also { _ -> error("primitive constraint $type not converted") }
                }
            }

            private fun <T : Comparable<T>> interval(json: kotlinx.serialization.json.JsonElement, parse: (String) -> T): ValueInterval<T>? =
                runCatching {
                    when (json) {
                        is JsonPrimitive -> ValueInterval.point(parse(json.content))
                        is JsonObject -> {
                            if ((json["lowerUnbounded"] as? JsonPrimitive)?.booleanOrNull == true && (json["upperUnbounded"] as? JsonPrimitive)?.booleanOrNull == true)
                                return null
                            val lower = if ((json["lowerUnbounded"] as? JsonPrimitive)?.booleanOrNull == true) null else json.string("lower")?.let { it -> parse(it) }
                            val upper = if ((json["upperUnbounded"] as? JsonPrimitive)?.booleanOrNull == true) null else json.string("upper")?.let { it -> parse(it) }
                            ValueInterval(lower, upper, (json["lowerIncluded"] as? JsonPrimitive)?.booleanOrNull ?: true,
                                (json["upperIncluded"] as? JsonPrimitive)?.booleanOrNull ?: true)
                        }
                        else -> null
                    }
                }.getOrElse { e -> null.also { _ -> error("interval $json not converted: ${e.message}") } }

            /**
             * A date/time or duration constraint: its pattern, with its interval as cADL writes it
             * (`PWD/|P0W..P60W|`), which is how the ADL 1.4 conversion of the parent holds it; the
             * parent's text ([parentConstraint]), if the same but for spaces or a trivial lower bound.
             */
            private fun temporal(type: String, json: JsonObject, parentConstraint: CTemporal?): CTemporal {
                val result: CTemporal = when (type) {
                    "C_DURATION" -> CDuration()
                    "C_DATE" -> CDate()
                    "C_TIME" -> CTime()
                    else -> CDateTime()
                }
                val pattern = json.string("patternedConstraint")?.trim()?.takeIf { it -> it.isNotEmpty() }
                val intervals = json.array("constraint").filterIsInstance<JsonObject>().mapNotNull { it -> intervalText(it) }
                if (intervals.size > 1) warn("several intervals of $type ${intervals}; only the first converted")
                val text = listOfNotNull(pattern, intervals.firstOrNull()?.let { it -> "|$it|" }).joinToString("/").takeIf { it -> it.isNotEmpty() }
                val parentText = parentConstraint?.pattern
                val chosen = when {
                    text == null -> parentText
                    parentText != null && parentText.replace(" ", "") == text.replace(" ", "") -> parentText
                    // only a trivial lower bound (>= 0) more or less than the parent's
                    parentText != null && pattern != null && parentText.substringBefore("/").trim() == pattern &&
                        (intervals.isEmpty() || intervals.first().matches(Regex(""">=PT?0[YMWDHS]"""))) &&
                        (!parentText.contains("/") || parentText.substringAfter("/").replace(" ", "").matches(Regex("""\|>=PT?0[YMWDHS]\|"""))) -> parentText
                    else -> text
                }
                chosen?.let { it -> result.setPattern(it) }
                return result
            }

            /** The cADL text of a temporal interval (`P0W..P60W`, `>=PT0S`); null if unbounded. */
            private fun intervalText(json: JsonObject): String? {
                val lower = json.string("lower")?.takeIf { _ -> (json["lowerUnbounded"] as? JsonPrimitive)?.booleanOrNull != true }
                val upper = json.string("upper")?.takeIf { _ -> (json["upperUnbounded"] as? JsonPrimitive)?.booleanOrNull != true }
                val lowerIncluded = (json["lowerIncluded"] as? JsonPrimitive)?.booleanOrNull ?: true
                val upperIncluded = (json["upperIncluded"] as? JsonPrimitive)?.booleanOrNull ?: true
                return when {
                    lower != null && upper != null && lower == upper && lowerIncluded && upperIncluded -> lower
                    lower != null && upper != null -> (if (lowerIncluded) "" else ">") + lower + ".." + (if (upperIncluded) "" else "<") + upper
                    lower != null -> (if (lowerIncluded) ">=" else ">") + lower
                    upper != null -> (if (upperIncluded) "<=" else "<") + upper
                    else -> null
                }
            }

            // ---- Term constraints ----

            /**
             * The term constraint of [json]: a value set or local code of the artefact, as they
             * are; `openehr` codes as value codes bound to them; the codes listed in it
             * (`includedExternalTerminologyCodes`, e.g. of AD's `local_terms`) as new local
             * codes in a new value set, bound to the codes of a real terminology; a SNOMED refset
             * named in its terminology id as a value set code bound to it.
             */
            private fun terminologyCode(json: JsonObject, parentConstraint: CTerminologyCode?): CTerminologyCode? {
                val terminologyId = json.obj("terminologyId")?.string("value")?.trim() ?: LOCAL_TERMINOLOGY
                val codesGiven = json.array("constraint").mapNotNull { it -> (it as? JsonPrimitive)?.contentOrNull }
                val listed = json.objects("includedExternalTerminologyCodes")
                val result = CTerminologyCode()
                json.obj("assumedValue")?.string("codeString")?.let { it -> result.assumedValue = valueCode(it) }
                result.constraint = when {
                    codesGiven.isNotEmpty() && terminologyId == LOCAL_TERMINOLOGY -> {
                        val converted = codesGiven.map { it -> valueCode(it) }
                        converted.singleOrNull() ?: newValueSet(converted, null)
                    }
                    codesGiven.isNotEmpty() && terminologyId == OPENEHR_TERMINOLOGY -> {
                        val converted = codesGiven.map { it -> externalCode(OPENEHR_TERMINOLOGY, it, null) }
                        converted.singleOrNull() ?: newValueSet(converted, null)
                    }
                    codesGiven.isNotEmpty() -> return null.also { _ -> error("term constraint of $terminologyId with codes $codesGiven not converted") }
                    listed.isNotEmpty() -> listedCodes(terminologyId, listed) ?: return null
                    isSnomed(terminologyId) && refsetOf(terminologyId) != null -> refsetValueSet(terminologyId)
                    else -> return null.also { _ -> error("term constraint of $terminologyId with no codes not converted") }
                }
                specialiseValueSet(result, parentConstraint)
                return result
            }

            /**
             * A value set of [constraint] new at this level, redefining the parent's value set
             * ([parentConstraint]): renamed with a code specialising the parent's (`ac0.9003` for
             * `ac9002`: `ac9002.1`), as ADL 2 needs. If its members are not all the parent's codes,
             * it is an error: they could be specialisations of the parent's codes, but which of
             * them can't be known.
             */
            private fun specialiseValueSet(constraint: CTerminologyCode, parentConstraint: CTerminologyCode?) {
                val parentCode = parentConstraint?.constraint?.takeIf { it -> Adl2TermCodeTools.isValidValueSetCode(it) } ?: return
                val code = constraint.constraint
                if (!Adl2TermCodeTools.isValidValueSetCode(code) || parentCodeOf(code) != null) return
                // a value set (AD's, or made here)
                val members = valueSets[code]?.members
                    ?: artefact.valueSets.entries.firstOrNull { it -> valueCode(it.key) == code }?.value?.map { it -> valueCode(it) } ?: return
                val legacyParent = conversion.lineageCodeMaps.firstNotNullOfOrNull { it -> it[parentCode] } ?: return
                val renamed = valueSetRenames.getOrPut(code) { codes.newSpecialisedValueSetCode(legacyParent) }
                constraint.constraint = renamed
                // a value set made here (e.g. of an AD local list): renamed now, with its term
                valueSets.remove(code)?.let { it -> valueSets[renamed] = ValueSet(renamed, it.members) }
                newTerms.remove(code)?.let { _ ->
                    // the term of the parent's value set, which it specialises
                    val parentTerm = parent.terminology.termDefinitions[language]?.get(parentCode)
                    newTerms[renamed] = parentTerm?.let { t -> Pair(t.text, t.description) } ?: Pair("(values)", "(values)")
                }
                val parentMembers = parent.terminology.valueSets[parentCode]?.members ?: return
                val others = members.filter { it -> it !in parentMembers }
                if (others.isNotEmpty())
                    error("the value set $renamed, redefining the parent's $parentCode (${parentMembers.joinToString()}), has codes not in it " +
                        "(${others.joinToString { it -> "$it ${newTerms[it]?.first?.let { t -> "\"$t\"" } ?: ""}".trim() }}); not valid in ADL 2 unless " +
                        "they are made specialisations of the parent's codes")
            }

            /** The value set of new codes for the [listed] codes of [terminologyId]: bound to them if it is a real terminology. */
            private fun listedCodes(terminologyId: String, listed: List<JsonObject>): String? {
                val isReal = isSnomed(terminologyId) || terminologyId.startsWith("http")
                val members = listed.mapNotNull { item ->
                    val text = item.string("value")?.trim()
                    val code = item.string("code")?.trim()
                    when {
                        text.isNullOrEmpty() -> null.also { _ -> error("code '$code' of $terminologyId with no text; dropped") }
                        isReal && code.isNullOrEmpty() -> null.also { _ -> error("'$text' of $terminologyId with no code; dropped") }
                        isReal && isSnomed(terminologyId) && !code!!.all { it -> it.isDigit() } -> {
                            // e.g. an ECL expression (<<1156591005: the concept and its descendants), not a code
                            val concept = Regex("""[0-9]{6,}""").find(code)?.value
                            if (concept == null) null.also { _ -> error("'$text' of $terminologyId has the code '$code', not a SNOMED code; dropped") }
                            else externalCode(SNOMED_TERMINOLOGY, concept, text).also { _ ->
                                error("'$text' of $terminologyId has the code '$code', an expression, not a SNOMED code; bound to the concept $concept")
                            }
                        }
                        isReal -> externalCode(if (isSnomed(terminologyId)) SNOMED_TERMINOLOGY else terminologyId, code!!, text)
                        else -> codes.newValueCode().also { it -> newTerms[it] = Pair(text, text) }
                    }
                }
                if (members.isEmpty()) return null.also { _ -> error("term constraint of $terminologyId with no codes converted") }
                return newValueSet(members, terminologyId.takeIf { _ -> !isReal })
            }

            private fun isSnomed(terminologyId: String): Boolean =
                terminologyId.startsWith("http://snomed.info") || terminologyId.uppercase().startsWith("SNOMED")

            /** The SNOMED refset of a terminology id `http://snomed.info/id/, 59851000052108 |text|`; null if none. */
            private fun refsetOf(terminologyId: String): Pair<String, String>? {
                val match = Regex("""^http://snomed\.info/id/\s*,\s*([0-9]+)\s*(?:\|([^|]*)\|)?""").find(terminologyId) ?: return null
                return Pair(match.groupValues[1], match.groupValues[2].trim())
            }

            private fun refsetValueSet(terminologyId: String): String {
                val (refset, text) = refsetOf(terminologyId)!!
                val code = codes.newValueSetCode()
                newTerms[code] = Pair(text.ifEmpty { "SNOMED refset $refset" }, text.ifEmpty { "SNOMED refset $refset" })
                bindings.getOrPut(context.terminologyIds.adl2Id(SNOMED_TERMINOLOGY)) { linkedMapOf() }[code] = "$SNOMED_URI$refset"
                return code
            }

            /** A new value code bound to [code] of [terminologyId], with [text] (else its rubric) as its term; found if already bound. */
            private fun externalCode(terminologyId: String, code: String, text: String?): String {
                val adl2Id = context.terminologyIds.adl2Id(terminologyId)
                val uri = context.terminologyAccess?.codeUri(terminologyId, code)
                    ?: if (terminologyId == SNOMED_TERMINOLOGY) "$SNOMED_URI$code" else "http://${terminologyId.lowercase()}.org/id/$code"
                bindings[adl2Id]?.entries?.firstOrNull { it -> it.value == uri }?.let { it -> return it.key }
                // a code of the parent bound to it (e.g. made by the conversion of the parent)
                parent.terminology.termBindings[adl2Id]?.entries?.firstOrNull { it -> it.value == uri && !it.key.startsWith("/") }?.let { it -> return it.key }
                val valueCode = codes.newValueCode()
                val rubric = text ?: context.terminologyAccess?.rubric(terminologyId, code, language) ?: "$terminologyId::$code"
                newTerms[valueCode] = Pair(rubric, rubric)
                bindings.getOrPut(adl2Id) { linkedMapOf() }[valueCode] = uri
                return valueCode
            }

            private fun newValueSet(members: List<String>, name: String?): String {
                val id = codes.newValueSetCode()
                valueSets[id] = ValueSet(id, members.distinct())
                val text = name?.let { it -> "$it (values)" } ?: "(values)"
                newTerms[id] = Pair(text, text)
                return id
            }

            // ---- Default values ----

            /** The default value of [owner] from its AD [json] (an RM object); one with nothing in it is dropped. */
            private fun defaultValue(json: JsonObject, owner: CComplexObject) {
                val values: List<Pair<String, CObject>> = when (json.string("@type")) {
                    "DV_TEXT" -> listOfNotNull(json.string("value")?.let { it -> "value" to CString.makeValue(it) })
                    "DV_CODED_TEXT" -> listOfNotNull(
                        json.string("value")?.let { it -> "value" to CString.makeValue(it) },
                        json.obj("defining_code")?.let { it -> codePhrase(it)?.let { c -> "defining_code" to c } })
                    "DV_DURATION" -> listOfNotNull(json.string("value")?.let { it -> "value" to CDuration().also { d -> d.setPattern(it) } })
                    "DV_QUANTITY" -> listOfNotNull(
                        json.string("magnitude")?.let { it -> "magnitude" to CReal().also { r -> r.addInterval(ValueInterval.point(BigDecimal(it))) } },
                        json.string("units")?.let { it -> "units" to CString.makeValue(it) })
                    "DV_IDENTIFIER" -> listOfNotNull(json.string("type")?.let { it -> "type" to CString.makeValue(it) })
                    else -> emptyList()
                }.filter { (_, value) -> (value as? CString)?.values?.all { it -> it.isEmpty() } != true }
                if (values.isEmpty()) {
                    if (json.keys.any { it -> it != "@type" }) warn("default value ${json} of ${owner.rmTypeName}[${owner.nodeId}] not converted")
                    return
                }
                owner.defaultObject = CComplexObject(owner.rmTypeName, Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { obj ->
                    values.forEach { (name, value) -> obj.putAttribute(CAttribute.makeSingle(name).also { it -> it.putChild(value) }) }
                }
            }

            /** The default of a `CODE_PHRASE`: a local code as a term code; another as a `CODE_PHRASE` object. */
            private fun codePhrase(json: JsonObject): CObject? {
                val code = json.string("code_string") ?: return null
                val terminologyId = json.obj("terminology_id")?.string("value")
                if (terminologyId == null || terminologyId == LOCAL_TERMINOLOGY)
                    return CTerminologyCode().also { it -> it.constraint = valueCode(code) }
                return CComplexObject("CODE_PHRASE", Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { obj ->
                    obj.putAttribute(CAttribute.makeSingle("terminology_id").also { a ->
                        a.putChild(CComplexObject("TERMINOLOGY_ID", Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { t ->
                            t.putAttribute(CAttribute.makeSingle("value").also { v -> v.putChild(CString.makeValue(terminologyId)) })
                        })
                    })
                    obj.putAttribute(CAttribute.makeSingle("code_string").also { a -> a.putChild(CString.makeValue(code)) })
                }
            }

            // ---- Terminology ----

            /**
             * The terminology of [diff]: the root's term ([rootText]), and the terms of the codes
             * introduced at this level (in the definition, the value sets and their members),
             * with the value sets and bindings.
             */
            fun fillTerminology(diff: AuthoredArchetype, rootText: Pair<String, String>) {
                val terminology = diff.terminology
                val terms = terminology.termDefinitions.getOrPut(language) { linkedMapOf() }
                val rootCode = diff.definition.nodeId
                terms[rootCode] = ArchetypeTerm.makeAll(rootCode, rootText.first, rootText.second)

                // the codes of the constraints
                val constraintCodes = linkedSetOf<String>()
                CIterator(diff.definition).doAllOnEntry { node, _ ->
                    if (node is CTerminologyCode) { constraintCodes.add(node.constraint); node.assumedValue?.let { it -> constraintCodes.add(it) } }
                }
                CIterator(diff.definition).doAllOnEntry { node, _ ->
                    (node as? CComplexObject)?.defaultObject?.let { d ->
                        CIterator(d).doAllOnEntry { n, _ -> if (n is CTerminologyCode) constraintCodes.add(n.constraint) }
                    }
                }

                // the value sets of the artefact used by them (AD keeps others, some empty, or of codes not there)
                artefact.valueSets.forEach { (id, members) ->
                    val converted = valueCode(id)
                    val code = valueSetRenames[converted] ?: converted
                    if (code !in constraintCodes) return@forEach
                    if (members.isEmpty()) return@forEach error("value set $id with no members; dropped")
                    val memberCodes = members.mapNotNull { it ->
                        if (it.startsWith("ac")) null.also { _ -> error("value set $id has the value set $it as a member; dropped from it") } else valueCode(it)
                    }
                    valueSets[code] = ValueSet(code, memberCodes)
                    // its term, from the AD code
                    if (code != converted) artefact.terms(language)[id]?.let { (text, description) -> newTerms[code] = Pair(text, description.ifEmpty { text }) }
                }
                valueSets.forEach { (id, valueSet) -> terminology.valueSets[id] = valueSet }
                bindings.forEach { (terminologyId, map) -> terminology.termBindings.getOrPut(terminologyId) { linkedMapOf() }.putAll(map) }
                convertBindings(terminology)

                // the codes introduced here
                val used = linkedSetOf<String>()
                // the node ids that must have terms: of the root, and of objects of multiple-valued attributes (VATID)
                val needingTerms = mutableSetOf<String>()
                CIterator(diff.definition).doAllOnEntry { node, _ ->
                    when (node) {
                        is CTerminologyCode -> { used.add(node.constraint); node.assumedValue?.let { it -> used.add(it) } }
                        is CPrimitiveObject -> {}
                        is CObject -> {
                            used.add(node.nodeId)
                            if (node.isRoot || node.parent?.isMultiple == true) needingTerms.add(node.nodeId)
                        }
                        else -> {}
                    }
                }
                valueSets.values.forEach { it -> used.add(it.id); used.addAll(it.members) }
                used.addAll(constraintCodes)
                val parentTerms = parent.terminology.termDefinitions[language] ?: emptyMap()
                used.filter { it -> it != rootCode && it.isNotEmpty() && Adl2TermCodeTools.isValidCode(it) }.forEach { code ->
                    when {
                        isNewAtThisLevel(code) -> termOf(code, code in needingTerms, diff, terms)?.let { it -> terms[code] = it }
                        // a value code of an inherited code the parent has only as a node id (e.g. at5 for id5)
                        !code.startsWith(Adl2TermCodeTools.ID_CODE_LEADER) && code !in parentTerms -> termOf(code, true, diff, terms)?.let { it -> terms[code] = it }
                    }
                }
                dropDanglingBindings(diff)
            }

            /** Remove the bindings of node ids no node of [diff] has (e.g. of a node prohibited by its parent's id), with a warning. */
            private fun dropDanglingBindings(diff: AuthoredArchetype) {
                val nodeIds = mutableSetOf<String>()
                CIterator(diff.definition).doAllOnEntry { node, _ -> if (node is CObject && node !is CPrimitiveObject) nodeIds.add(node.nodeId) }
                val inParent = mutableSetOf<String>()
                CIterator(parent.definition).doAllOnEntry { node, _ -> if (node is CObject && node !is CPrimitiveObject) inParent.add(node.nodeId) }
                diff.terminology.termBindings.forEach { (terminologyId, map) ->
                    map.keys.filter { it -> it.startsWith(Adl2TermCodeTools.ID_CODE_LEADER) && it !in nodeIds && it !in inParent }.forEach { code ->
                        map.remove(code)
                        warn("binding of $code to ${terminologyId} dropped: no node has the code")
                    }
                }
            }

            private fun isNewAtThisLevel(code: String): Boolean =
                Adl2TermCodeTools.specialisationStatusFromCode(code, depth).let { it ->
                    it == org.splashform.aom2.model.constraint.SpecialisationStatus.ADDED || it == org.splashform.aom2.model.constraint.SpecialisationStatus.REDEFINED
                }

            /**
             * The term of [code]: made here; AD's, in the language, else another; of a use_archetype
             * node, the text of what it includes; else its parent code's. If none: none for a node
             * id that needs no term (not [isRequired]: e.g. a redefinition of a node id of the parent
             * without a term, such as of an `ITEM_TREE` or a node id added by the ADL 1.4
             * conversion); else one made from the code's object (see [syntheticTerm]), with a warning. [terms]: those of [diff] so far.
             */
            private fun termOf(code: String, isRequired: Boolean, diff: AuthoredArchetype, terms: Map<String, ArchetypeTerm>): ArchetypeTerm? {
                newTerms[code]?.let { (text, description) -> return ArchetypeTerm.makeAll(code, text, description) }
                val legacy = codes.codeMap[code] ?: conversion.lineageCodeMaps.firstNotNullOfOrNull { it -> it[code] }
                if (legacy != null) {
                    artefact.terms(language)[legacy]?.let { (text, description) -> return ArchetypeTerm.makeAll(code, text, description.ifEmpty { text }) }
                    otherLanguageTerm(legacy)?.let { (text, description) -> return ArchetypeTerm.makeAll(code, text, description.ifEmpty { text }) }
                }
                // a use_archetype node: the text of what it includes
                rootTexts[code]?.let { (text, description) -> return ArchetypeTerm.makeAll(code, text, description) }
                parentCodeOf(code)?.let { parentCode ->
                    parent.terminology.termDefinitions[language]?.get(parentCode)?.let { it -> return ArchetypeTerm.makeAll(code, it.text, it.description) }
                }
                // a value code of a node id of the parent (at5 for id5)
                legacy?.let { it -> parentNodeIds[it] }?.let { nodeId -> parent.terminology.termDefinitions[language]?.get(nodeId) }
                    ?.let { it -> return ArchetypeTerm.makeAll(code, it.text, it.description) }
                if (code.startsWith(Adl2TermCodeTools.ID_CODE_LEADER) && !isRequired) return null
                val text = syntheticTerm(code, diff, terms)
                warn("$code has no text in the source; given the text \"$text\"")
                return ArchetypeTerm.makeAll(code, text, text)
            }

            /**
             * A text for [code], which has none: of a node id, its object's RM type, with the text of
             * the nearest object above it with a term (`Event series: POINT_EVENT`); of a value
             * code or value set id, the text of the node constrained by it.
             */
            private fun syntheticTerm(code: String, diff: AuthoredArchetype, terms: Map<String, ArchetypeTerm>): String {
                var owner: CObject? = null
                CIterator(diff.definition).doAllOnEntry { node, _ ->
                    if (owner == null) when {
                        node is CTerminologyCode && (node.constraint == code || node.assumedValue == code) -> owner = node.parent?.parent as? CObject
                        node is CObject && node !is CPrimitiveObject && node.nodeId == code -> owner = node
                    }
                }
                val type = owner?.takeIf { it -> it.nodeId == code }?.rmTypeName
                var csr: CObject? = if (type != null) owner?.parent?.parent as? CObject else owner
                while (csr != null) {
                    val text = terms[csr.nodeId]?.text ?: parent.terminology.termDefinitions[language]?.get(csr.nodeId)?.text
                        ?: parentCodeOf(csr.nodeId)?.let { it -> parent.terminology.termDefinitions[language]?.get(it)?.text }
                    if (text != null) return if (type != null) "$text: $type" else text
                    csr = csr.parent?.parent as? CObject
                }
                return type ?: "(no text)"
            }

            private fun otherLanguageTerm(legacy: String): Pair<String, String>? =
                artefact.terminology?.obj("termDefinitions")?.keys?.filter { it -> it != language }?.sortedBy { it -> if (it == "sv") 0 else 1 }
                    ?.firstNotNullOfOrNull { it -> artefact.terms(it)[legacy]?.takeIf { t -> !t.first.startsWith("*") } }

            /** The term bindings of the artefact (`term:SNOMED-CT(2003)::364090009`), as URIs, on the converted codes. */
            private fun convertBindings(terminology: org.splashform.aom2.model.terminology.ArchetypeTerminology) {
                artefact.termBindings.forEach { (terminologyId, map) ->
                    val adl2Id = context.terminologyIds.adl2Id(terminologyId)
                    map.forEach { (key, binding) ->
                        val target = if (key.startsWith("/")) convertPath(key) else if (key.startsWith("at")) nodeCodeOrValue(key) else valueCode(key)
                        val match = Regex("""^term:([^:(]+)(?:\(([^)]*)\))?::(.+)$""").find(binding)
                        val uri = match?.let { it ->
                            val tid = it.groupValues[1]
                            val code = it.groupValues[3]
                            context.terminologyAccess?.codeUri(tid, code) ?: if (tid.uppercase().startsWith("SNOMED")) "$SNOMED_URI$code" else "http://${tid.lowercase()}.org/id/$code"
                        } ?: binding
                        terminology.termBindings.getOrPut(adl2Id) { linkedMapOf() }[target] = uri
                    }
                }
            }

            /** A code bound in the terminology: the node id, if it is one of a node, else the value code. */
            private fun nodeCodeOrValue(code: String): String {
                val node = nodeCode(code)
                return if (parentNodeIds.containsKey(code) || codes.codeMap[node] == code) node else valueCode(code)
            }
        }
    }
}
