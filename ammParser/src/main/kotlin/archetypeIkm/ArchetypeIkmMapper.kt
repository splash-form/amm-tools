package org.splashform.archetypeIkm

import org.eclipse.rdf4j.model.IRI
import org.eclipse.rdf4j.model.Resource
import org.eclipse.rdf4j.model.Statement
import org.eclipse.rdf4j.model.Value
import org.eclipse.rdf4j.model.ValueFactory
import org.eclipse.rdf4j.model.impl.SimpleValueFactory
import org.eclipse.rdf4j.model.vocabulary.OWL
import org.eclipse.rdf4j.model.vocabulary.RDF
import org.eclipse.rdf4j.model.vocabulary.RDFS
import org.eclipse.rdf4j.model.vocabulary.XSD
import org.splashform.aom2.model.archetype.Archetype
import org.splashform.aom2.model.archetype.ArchetypeArtefact
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.archetype.OperationalTemplate
import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CComplexObjectProxy
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.grammarUtils.Logger
import org.splashform.resource.ResourceDescription
import java.util.IdentityHashMap

/**
 * An artefact of a library to map to the IKM ontology: the artefact of [kind] with [physicalId],
 * of which [archetyped] is the form mapped (e.g. differential, or the OPT), and [flat] the flat
 * form (for the texts of its terms, the RM types of path-compressed attributes, and its metadata,
 * if [hasMetadata]), [authored] the form with its authoring metadata (description, lifecycle
 * state): [flat] if authored, else (an OPT) that of the template it is made from; [links] are links of the artefact to others (property, IRI), e.g. to the
 * archetype it specialises; [sourceFile] is its source file, if known. If not [withDefinition],
 * the elements of its definition are left out (e.g. those of an OPT, a whole flattened tree); if
 * not [withDescriptions], its descriptions (by language); if not [withTerminology], its
 * terminology (terms, bindings, value sets).
 */
data class IkmArtefact(
    val kind: IkmArtefactKind,
    val physicalId: String,
    val archetyped: Archetype,
    val flat: ArchetypeArtefact,
    val links: List<Pair<IRI, String>> = emptyList(),
    val sourceFile: String? = null,
    val hasMetadata: Boolean = true,
    val withDefinition: Boolean = true,
    val withDescriptions: Boolean = hasMetadata,
    val withTerminology: Boolean = true,
    val authored: AuthoredArchetype? = flat as? AuthoredArchetype
)

/**
 * What an archetype reference of a `use_archetype` node (or of an OPT) stands for in the
 * ontology: the [archetypeIri] or [templateIri] used, the [overlayIri] if the reference is to a
 * template overlay (of which [archetypeIri] is then the archetype it specialises), and the
 * [rootIri] of the definition referred to (the source node of the use).
 */
data class IkmRefTarget(val archetypeIri: String?, val templateIri: String?, val overlayIri: String?, val rootIri: String?)

/** What an artefact was mapped to: its [statements], the number of its [elements], and the RM types and attributes not found ([unresolvedRm]). */
data class ArchetypeIkmResult(val statements: List<Statement>, val elements: Int, val unresolvedRm: List<String>)

/**
 * Mapper of an artefact (archetype, template, template overlay or OPT, see [IkmArtefact]) to the
 * individuals of the IKM ontology of its library: a resource of the class of the artefact, and a
 * model element for each object and attribute constraint of its definition
 * (`ehr:objectconstraint`, `ehr:attributeconstraint`, `ehr:archetypeslot`, `ehr:archetypeuse`),
 * each owned by the artefact, with its parent and children, and linked to the RM type or
 * attribute it constrains (see [RmLinks]). Primitive object constraints are object constraints
 * with their constraint as `expression`; an archetype use is linked to the archetype, template
 * or overlay it uses (by [resolveRef]), and a slot has its includes and excludes. Its other
 * elements are its descriptions (`ehr:modeldescription`, one per language), and its terminology
 * (`ehr:terminology`) with its terms (`ehr:termdefinition`, one per language and code), bindings
 * (`ehr:terminologybinding`) and value sets (`ehr:valueset`). Its lifecycle state is that of the
 * catalogue matching its own ([lifecycleStateName]), if any. Only the terms and descriptions in
 * [languages] are written (see [isLanguageIncluded]), or if none, in the original language of the
 * artefact.
 *
 * Only the constraints of the definition whose final code is in the terminology are written (see
 * [isCoded]): an object by its node id, an attribute by its object's (or for a path-compressed
 * attribute, the last code of its path); primitive objects, which have no code of their own, only
 * if [primitiveObjects]. A constraint not written is transparent: those written under it are
 * linked to the nearest written above them, as their parent and its children.
 *
 * The individuals of an artefact are made in order, each with all its statements, so that a
 * writer can stream them; the IRIs are those of [iris]; each individual is in the module [moduleIri].
 */
class ArchetypeIkmMapper(
    vocab: IkmVocab,
    iris: ArchetypeIkmIris,
    rmLinks: RmLinks,
    moduleIri: String,
    resolveRef: (String) -> IkmRefTarget? = { _ -> null },
    languages: List<String> = emptyList(),
    primitiveObjects: Boolean = false
) {

    companion object {
        /** Serialisation format of the archetypes of a library. */
        const val SERIALISATION_FORMAT: String = "ADL2"

        /**
         * Name of the catalogue lifecycle state (`lifecyclestate.<name>`) of the resource lifecycle
         * state [state] of an artefact, if one matches: `in_development` → `draft`,
         * `release_candidate` → `inreview`, `published`, `deprecated` and `rejected` →
         * `deprecated`; none for `unmanaged` or another state.
         */
        fun lifecycleStateName(state: String): String? =
            when (state.lowercase()) {
                "in_development", "draft" -> "draft"
                "release_candidate", "in_review" -> "inreview"
                "published" -> "published"
                "deprecated", "rejected", "obsolete", "superseded" -> "deprecated"
                else -> null
            }

        /** [key], the key of a binding (a code, or a path), as an IRI segment: a path by its tag (see [ArchetypeIkmIris.pathTag]). */
        fun bindingKeySegment(key: String): String = if (key.startsWith(ArchetypeIkmIris.ROOT_PATH)) ArchetypeIkmIris.pathTag(key) else key

        /** The code in the URI [target] of a binding: its last segment, e.g. `123456` for `http://snomed.info/id/123456`. */
        fun targetCode(target: String): String = target.trimEnd('/').substringAfterLast('/')

        /** True if [language] is one of [languages], or a variant of one, e.g. `en-gb` of `en` (case-insensitive). */
        fun isLanguageIncluded(language: String, languages: List<String>): Boolean =
            languages.any { it -> language.equals(it, true) || language.lowercase().startsWith(it.lowercase() + "-") }

        /** The last code in [path], e.g. `id3` in `/data[id2]/events[id3]/data`; null if it has none. */
        fun lastCode(path: String): String? =
            Regex("""\[([^\]\[,]+)""").findAll(path).lastOrNull()?.groupValues?.get(1)?.trim()

        /** True if [code] has a term in [terminology], in any of its languages. */
        fun isCoded(code: String, terminology: ArchetypeTerminology): Boolean =
            terminology.termDefinitions.values.any { it -> it.containsKey(code) }

        /** Name of the AOM class of [constraint], e.g. `C_COMPLEX_OBJECT`, `ARCHETYPE_SLOT`, `C_DATE_TIME`. */
        fun aomTypeName(constraint: ArchetypeConstraint): String =
            (constraint::class.simpleName ?: "")
                .replace(Regex("([a-z0-9])([A-Z])"), "$1_$2")
                .replace(Regex("([A-Z])([A-Z][a-z])"), "$1_$2")
                .uppercase()
    }

    val vocab: IkmVocab = vocab

    val iris: ArchetypeIkmIris = iris

    val rmLinks: RmLinks = rmLinks

    val moduleIri: IRI = SimpleValueFactory.getInstance().createIRI(moduleIri)

    val resolveRef: (String) -> IkmRefTarget? = resolveRef

    /** Languages of the terms and descriptions written (and their variants); if none, the original language of each artefact. */
    val languages: List<String> = languages

    /** True if primitive object constraints are written (they have no code in the terminology). */
    val primitiveObjects: Boolean = primitiveObjects

    /** Archetype references of `use_archetype` nodes not found by the mappings so far. */
    val unresolvedRefs: MutableSet<String> = sortedSetOf()

    /** The individuals of [artefact]. */
    fun map(artefact: IkmArtefact): ArchetypeIkmResult {
        val mapping = Mapping(artefact)
        mapping.writeArtefact()
        mapping.nodes.forEach { it -> mapping.writeNode(it) }
        mapping.writeDescriptions()
        mapping.writeTerminology()
        return ArchetypeIkmResult(mapping.statements, mapping.elementIris.size, mapping.unresolvedRm)
    }

    // ---- Implementation ----

    private val valueFactory: ValueFactory = SimpleValueFactory.getInstance()

    /** A constraint of the definition, the model element of [kind] made of it, with [iri]. */
    private data class Node(val constraint: ArchetypeConstraint, val kind: IkmElementKind, val iri: IRI, val path: String)

    /** The mapping of one artefact. */
    private inner class Mapping(artefact: IkmArtefact) {

        val artefact: IkmArtefact = artefact

        val physicalId: String = artefact.physicalId

        val archetyped: Archetype = artefact.archetyped

        val flat: ArchetypeArtefact = artefact.flat

        /** The authoring metadata: its description (its lifecycle state, and by language), if any. */
        val description: ResourceDescription? = artefact.authored?.description

        val statements: MutableList<Statement> = mutableListOf()

        val unresolvedRm: MutableList<String> = mutableListOf()

        /** Languages of the terms and descriptions: [languages], else the default language of the artefact (its original language, if authored). */
        val artefactLanguages: List<String> = languages.ifEmpty { listOf(flat.defaultLanguage) }

        /** Language of the labels: the first of [artefactLanguages] the artefact has, else its default language. */
        val language: String = artefactLanguages.firstNotNullOfOrNull { wanted ->
            flat.languagesAvailable.sorted().firstOrNull { it -> isLanguageIncluded(it, listOf(wanted)) }
        } ?: flat.defaultLanguage

        val artefactIri: IRI = valueFactory.createIRI(iris.artefactIri(artefact.kind, physicalId))

        /** The constraints of the definition, in depth-first order, each with its element. */
        val nodes: List<Node>

        private val nodesByConstraint: IdentityHashMap<ArchetypeConstraint, Node> = IdentityHashMap()

        init {
            val result = mutableListOf<Node>()
            val elementIris = mutableSetOf<String>()
            fun add(constraint: ArchetypeConstraint, kind: IkmElementKind, path: String) {
                // the tags of the paths are unique in a definition but for unnamed alternatives
                // (e.g. primitive objects), or paths giving the same tag
                var index = 1
                var iri = iris.elementIri(kind, physicalId, path, index, artefact.kind)
                while (!elementIris.add(iri)) {
                    index++
                    iri = iris.elementIri(kind, physicalId, path, index, artefact.kind)
                }
                if (index > 1)
                    Logger.debug { "IKM: $physicalId: several constraints with the tag of $path; the IRI of this one ends in _$index" }
                val node = Node(constraint, kind, valueFactory.createIRI(iri), path)
                result.add(node)
                nodesByConstraint[constraint] = node
            }
            fun visit(obj: CObject) {
                val isObjectWritten = when (obj) {
                    is CPrimitiveObject -> primitiveObjects
                    else -> isCoded(obj.nodeId, terminologyOf(obj))
                }
                if (isObjectWritten)
                    add(obj, kindOf(obj), obj.path)
                if (obj is CComplexObject)
                    obj.attributes.forEach { attr ->
                        // the final code of an attribute: the last of its differential path, else its object's
                        val isAttributeWritten = when (val code = attr.differentialPath?.let { it -> lastCode(it) }) {
                            null -> isObjectWritten
                            else -> isCoded(code, flat.terminology)
                        }
                        if (isAttributeWritten)
                            add(attr, IkmElementKind.ATTRIBUTE, fullPath(attr))
                        attr.children.forEach { it -> visit(it) }
                    }
            }
            if (artefact.withDefinition)
                visit(archetyped.definition)
            nodes = result
        }

        /** Languages of the descriptions, with the IRI of each. */
        val descriptions: List<Pair<String, IRI>> =
            when {
                artefact.withDescriptions && description != null -> description.details.keys.filter { it -> isLanguageIncluded(it, artefactLanguages) }.sorted()
                    .map { it -> it to valueFactory.createIRI(iris.descriptionIri(physicalId, it)) }
                else -> emptyList()
            }

        /** The terminology mapped: that of the form mapped. */
        val terminology: ArchetypeTerminology = archetyped.terminology

        val terminologyIri: IRI? = if (artefact.withTerminology) valueFactory.createIRI(iris.terminologyIri(IkmElementKind.TERMINOLOGY, physicalId)) else null

        /** The terms of the terminology, by language and code, with their IRIs. */
        val terms: Map<Pair<String, String>, IRI> =
            when (terminologyIri) {
                null -> emptyMap()
                else -> terminology.termDefinitions.keys.filter { it -> isLanguageIncluded(it, artefactLanguages) }.sorted().flatMap { lang ->
                    terminology.termDefinitions.getValue(lang).keys.sorted().map { code ->
                        (lang to code) to valueFactory.createIRI(iris.terminologyIri(IkmElementKind.TERM, physicalId, lang, code))
                    }
                }.toMap()
            }

        /** The bindings of the terminology, by terminology id and key, with their IRIs. */
        val bindings: Map<Pair<String, String>, IRI> =
            when (terminologyIri) {
                null -> emptyMap()
                else -> terminology.termBindings.keys.sorted().flatMap { terminologyId ->
                    terminology.termBindings.getValue(terminologyId).keys.sorted().map { key ->
                        (terminologyId to key) to valueFactory.createIRI(iris.terminologyIri(IkmElementKind.BINDING, physicalId, bindingKeySegment(key), terminologyId))
                    }
                }.toMap()
            }

        /** The value sets of the terminology, by code, with their IRIs. */
        val valueSets: Map<String, IRI> =
            when (terminologyIri) {
                null -> emptyMap()
                else -> terminology.valueSets.keys.sorted().associateWith { it -> valueFactory.createIRI(iris.terminologyIri(IkmElementKind.VALUE_SET, physicalId, it)) }
            }

        /** IRIs of all the elements of the artefact, in the order they are written. */
        val elementIris: List<IRI>
            get() = nodes.map { it -> it.iri } + descriptions.map { it -> it.second } + listOfNotNull(terminologyIri) +
                terms.values + bindings.values + valueSets.values

        // ---- Artefact ----

        fun writeArtefact() {
            val s = artefactIri
            individual(s, vocab.artefactClass(artefact.kind), termText(archetyped.definition) ?: physicalId)
            text(s, vocab.identifier, physicalId)
            text(s, vocab.version, archetyped.archetypeId.releaseVersion)
            if (artefact.hasMetadata) {
                text(s, vocab.adlVersion, flat.adlVersion)
                text(s, vocab.uid, flat.uid)
                text(s, vocab.buildUid, flat.buildUid)
                text(s, vocab.serializationFormat, SERIALISATION_FORMAT)
                text(s, vocab.sourceLifecycleState, description?.lifecycleState)
            }
            description?.lifecycleState?.let { it -> lifecycleStateName(it) }?.let { it -> add(s, vocab.lifecycleState, vocab.lifecycleStateClass(it)) }
            text(s, vocab.library, iris.library)
            text(s, vocab.sourceFile, artefact.sourceFile)
            link(s, vocab.referenceModel, rmLinks.rmIris.referenceModelIri)
            artefact.links.forEach { (p, o) -> link(s, p, o) }
            nodesByConstraint[archetyped.definition]?.let { it -> add(s, vocab.definition, it.iri) }
            descriptions.forEach { it -> add(s, vocab.descriptions, it.second) }
            terminologyIri?.let { it -> add(s, vocab.terminologies, it) }
            elementIris.forEach { it -> add(s, vocab.elements, it) }
        }

        // ---- Descriptions ----

        fun writeDescriptions() {
            descriptions.forEach { (lang, s) ->
                val item = checkNotNull(description).details.getValue(lang)
                val concept = conceptTerm(lang)
                individual(s, vocab.elementClass(IkmElementKind.DESCRIPTION), concept?.text ?: "${IkmElementKind.DESCRIPTION.className} ($lang)", lang)
                add(s, vocab.owner, artefactIri)
                text(s, vocab.descriptionLanguage, lang)
                text(s, vocab.descriptionName, concept?.text)
                text(s, vocab.descriptionText, concept?.description)
                text(s, vocab.purpose, item.purpose)
                text(s, vocab.use, item.use)
                text(s, vocab.misuse, item.misuse)
                item.keywords.forEach { it -> text(s, vocab.keywords, it) }
            }
        }

        /** The term of the concept (root node) of the artefact in [lang], if defined. */
        private fun conceptTerm(lang: String) =
            archetyped.definition.nodeId.let { code -> flat.terminology.takeIf { it -> it.hasTermDefinition(lang, code) }?.termDefinition(lang, code) }

        // ---- Terminology ----

        fun writeTerminology() {
            val s = terminologyIri ?: return
            individual(s, vocab.elementClass(IkmElementKind.TERMINOLOGY), "${IkmElementKind.TERMINOLOGY.className} ($physicalId)")
            add(s, vocab.owner, artefactIri)
            terms.values.forEach { it -> add(s, vocab.terms, it) }
            bindings.values.forEach { it -> add(s, vocab.bindings, it) }
            valueSets.values.forEach { it -> add(s, vocab.valueSets, it) }

            terms.forEach { (key, iri) ->
                val (lang, code) = key
                val term = terminology.termDefinitions.getValue(lang).getValue(code)
                individual(iri, vocab.elementClass(IkmElementKind.TERM), term.text.ifEmpty { code }, lang)
                add(iri, vocab.owner, artefactIri)
                add(iri, vocab.parent, s)
                text(iri, vocab.termCode, code)
                text(iri, vocab.termLanguage, lang)
                text(iri, vocab.termText, term.text)
                text(iri, vocab.termDescription, term.description)
            }

            bindings.forEach { (key, iri) ->
                val (terminologyId, bindingKey) = key
                val target = terminology.termBindings.getValue(terminologyId).getValue(bindingKey)
                individual(iri, vocab.elementClass(IkmElementKind.BINDING), "$bindingKey: $terminologyId ${targetCode(target)}")
                add(iri, vocab.owner, artefactIri)
                add(iri, vocab.parent, s)
                text(iri, vocab.bindingTerminologyId, terminologyId)
                text(iri, vocab.bindingCode, targetCode(target))
                text(iri, vocab.bindingTargetValue, target)
                termsOfCode(bindingKey).forEach { it -> add(iri, vocab.localTerm, it) }
            }

            valueSets.forEach { (code, iri) ->
                individual(iri, vocab.elementClass(IkmElementKind.VALUE_SET), termTextOf(code) ?: code)
                add(iri, vocab.owner, artefactIri)
                add(iri, vocab.parent, s)
                text(iri, vocab.valueSetCode, code)
                terminology.valueSets.getValue(code).members.forEach { member -> termsOfCode(member).forEach { it -> add(iri, vocab.members, it) } }
            }
        }

        /** The terms of the terminology for [code], in all languages (none if [code] is a path, or not defined here). */
        private fun termsOfCode(code: String): List<IRI> = terms.filterKeys { it -> it.second == code }.values.toList()

        /** Text of the term [code] in the original language, from the flat form, if defined. */
        private fun termTextOf(code: String): String? =
            flat.terminology.takeIf { it -> it.hasTermDefinition(language, code) }?.termDefinition(language, code)?.text

        // ---- Elements ----

        fun writeNode(node: Node) {
            val s = node.iri
            val constraint = node.constraint
            individual(s, vocab.elementClass(node.kind), nodeLabel(constraint))
            add(s, vocab.owner, artefactIri)
            writtenParent(constraint)?.let { it -> add(s, vocab.parent, it.iri) }
            text(s, vocab.sourcePath, node.path)
            text(s, vocab.aomType, aomTypeName(constraint))
            when (constraint) {
                is CAttribute -> writeAttribute(s, constraint, node.path)
                is CObject -> writeObject(s, constraint)
            }
        }

        private fun writeObject(s: IRI, obj: CObject) {
            if (obj.nodeId != Adl2TermCodeTools.PRIMITIVE_NODE_ID)
                text(s, vocab.localId, obj.nodeId)
            rmLink(s, vocab.rmType, rmLinks.rmTypeIri(obj.rmTypeName), obj.rmTypeName)
            text(s, vocab.occurrences, obj.occurrences?.asString())
            when (obj) {
                is CPrimitiveObject -> text(s, vocab.expression, obj.asString())
                is CComplexObjectProxy -> text(s, vocab.expression, "use_node ${obj.rmTypeName}[${obj.nodeId}] ${obj.targetPath}")
                is CArchetypeRoot -> writeUse(s, obj)
                is ArchetypeSlot -> writeSlot(s, obj)
                else -> {}
            }
            writtenChildren(obj).forEach { it -> add(s, vocab.children, it.iri) }
        }

        /** The nearest constraint above [constraint] that is written, if any. */
        private fun writtenParent(constraint: ArchetypeConstraint): Node? {
            var csr = constraint.parent
            while (csr != null && csr !in nodesByConstraint)
                csr = csr.parent
            return csr?.let { it -> nodesByConstraint[it] }
        }

        /** The nearest constraints under [constraint] that are written, in order. */
        private fun writtenChildren(constraint: ArchetypeConstraint): List<Node> {
            val children: List<ArchetypeConstraint> = when (constraint) {
                is CComplexObject -> constraint.attributes
                is CAttribute -> constraint.children
                else -> emptyList()
            }
            return children.flatMap { it -> nodesByConstraint[it]?.let { node -> listOf(node) } ?: writtenChildren(it) }
        }

        /** The archetype, template or overlay a `use_archetype` node uses, and its root as source node; if found. */
        private fun writeUse(s: IRI, root: CArchetypeRoot) {
            text(s, vocab.expression, "use_archetype ${root.rmTypeName}[${root.nodeId}, ${root.archetypeRef}]")
            when (val target = resolveRef(root.archetypeRef)) {
                null -> unresolvedRefs.add(root.archetypeRef)
                else -> {
                    link(s, vocab.useArchetype, target.archetypeIri)
                    link(s, vocab.useTemplate, target.templateIri)
                    link(s, vocab.useOverlay, target.overlayIri)
                    link(s, vocab.sourceNodes, target.rootIri)
                }
            }
        }

        private fun writeSlot(s: IRI, slot: ArchetypeSlot) {
            slot.includes.forEach { it -> text(s, vocab.slotIncludes, it.asString()) }
            slot.excludes.forEach { it -> text(s, vocab.slotExcludes, it.asString()) }
            add(s, vocab.slotIsClosed, valueFactory.createLiteral(slot.isClosed))
        }

        private fun writeAttribute(s: IRI, attr: CAttribute, path: String) {
            val ownerType = ownerRmTypeName(attr, path)
            rmLink(s, vocab.rmAttribute, ownerType?.let { it -> rmLinks.rmAttributeIri(it, attr.rmAttributeName) }, "${ownerType ?: "?"}.${attr.rmAttributeName}")
            text(s, vocab.existence, attr.existence?.asString())
            text(s, vocab.cardinality, attr.cardinality?.asString())
            writtenChildren(attr).forEach { it -> add(s, vocab.children, it.iri) }
        }

        // ---- Statements ----

        /** The statements common to all individuals: types, label, display text, PURI, module. */
        private fun individual(s: IRI, type: IRI, label: String, labelLanguage: String = language) {
            add(s, RDF.TYPE, OWL.NAMEDINDIVIDUAL)
            add(s, RDF.TYPE, type)
            add(s, RDFS.LABEL, valueFactory.createLiteral(label, labelLanguage))
            add(s, vocab.kgDisplay, valueFactory.createLiteral(label))
            add(s, vocab.kgUri, valueFactory.createLiteral(s.stringValue(), XSD.ANYURI))
            add(s, vocab.module, moduleIri)
        }

        private fun add(s: Resource, p: IRI, o: Value) {
            statements.add(valueFactory.createStatement(s, p, o))
        }

        private fun text(s: Resource, p: IRI, value: String?) {
            if (!value.isNullOrEmpty())
                add(s, p, valueFactory.createLiteral(value, XSD.STRING))
        }

        private fun link(s: Resource, p: IRI, iri: String?) {
            iri?.let { it -> add(s, p, valueFactory.createIRI(it)) }
        }

        /** A link to an RM type or attribute [iri]; if not found, [name] is recorded as unresolved. */
        private fun rmLink(s: Resource, p: IRI, iri: String?, name: String) {
            when (iri) {
                null -> unresolvedRm.add(name)
                else -> link(s, p, iri)
            }
        }

        // ---- Texts and paths ----

        /**
         * Text of the node id of [obj] in the original language, if defined: in the terminology of
         * the flat form, or in an OPT, in that of the archetype [obj] is part of, that of its
         * nearest enclosing `use_archetype` root (for a root itself, the one enclosing it: the node
         * id of a root is a code of the archetype using it), else the OPT's own.
         */
        private fun termText(obj: CObject): String? {
            val terminology = terminologyOf(obj)
            val code = obj.nodeId
            return terminology.takeIf { it -> it.hasTermDefinition(language, code) }?.termDefinition(language, code)?.text
        }

        /** The terminology of the codes of [obj]: see [termText]. */
        private fun terminologyOf(obj: CObject): ArchetypeTerminology =
            when (archetyped) {
                is OperationalTemplate -> enclosingRoot(if (obj is CArchetypeRoot) obj.parent else obj)
                    ?.let { it -> componentTerminology(archetyped, it.archetypeRef) } ?: archetyped.terminology
                else -> flat.terminology
            }

        private fun componentTerminology(opt: OperationalTemplate, archetypeRef: String): ArchetypeTerminology? =
            runCatching { opt.componentTerminology(archetypeRef) }.getOrNull()

        /** [constraint] if a `use_archetype` root, else the nearest one enclosing it, if any. */
        private fun enclosingRoot(constraint: ArchetypeConstraint?): CArchetypeRoot? {
            var csr: ArchetypeConstraint? = constraint
            while (csr != null && csr !is CArchetypeRoot)
                csr = csr.parent
            return csr as? CArchetypeRoot
        }

        /** Label of [constraint]: an attribute by its RM name; an object by the text of its node id, else by its RM type. */
        private fun nodeLabel(constraint: ArchetypeConstraint): String =
            when (constraint) {
                is CAttribute -> constraint.rmAttributeName
                is CObject -> termText(constraint) ?: constraint.rmTypeName
                else -> aomTypeName(constraint)
            }

        /**
         * Path of [attr] from the root: its own path, or for a path-compressed attribute (with a
         * differential path) not on the root object, the path of its object followed by its own.
         */
        private fun fullPath(attr: CAttribute): String {
            val owner = attr.parent
            return when {
                attr.differentialPath == null || owner == null || owner.isRoot -> attr.path
                else -> owner.path + attr.path
            }
        }

        /**
         * RM type of the object that [attr] (at [path]) is an attribute of: that of the object at
         * its path in the flat form (for a path-compressed attribute, the last object of its
         * path), else that of its parent. In an OPT (which is flat), that of its parent.
         */
        private fun ownerRmTypeName(attr: CAttribute, path: String): String? =
            when {
                archetyped is OperationalTemplate || attr.differentialPath == null -> attr.parent?.rmTypeName
                else -> runCatching { flat.attributeAtPath(path).parent?.rmTypeName }.getOrNull() ?: attr.parent?.rmTypeName
            }
    }

    private fun kindOf(obj: CObject): IkmElementKind =
        when (obj) {
            is CArchetypeRoot -> IkmElementKind.USE
            is ArchetypeSlot -> IkmElementKind.SLOT
            else -> IkmElementKind.OBJECT
        }
}
