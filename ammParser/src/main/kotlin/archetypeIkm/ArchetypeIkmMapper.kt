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
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.constraint.ArchetypeConstraint
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CComplexObjectProxy
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.grammarUtils.Logger
import java.util.IdentityHashMap

/** What an archetype was mapped to: its [statements], the number of its [elements], and the RM types and attributes not found ([unresolvedRm]). */
data class ArchetypeIkmResult(val statements: List<Statement>, val elements: Int, val unresolvedRm: List<String>)

/**
 * Mapper of an archetype to the individuals of the IKM ontology of its library: an `ehr:archetype`
 * resource, and a model element for each object and attribute constraint of its definition
 * (`ehr:objectconstraint`, `ehr:attributeconstraint`, and for slots and archetype uses
 * `ehr:archetypeslot`, `ehr:archetypeuse`), each owned by the archetype, with its parent and
 * children, and linked to the RM type or attribute it constrains (see [RmLinks]). Primitive object
 * constraints are object constraints with their constraint as `expression`.
 *
 * The individuals of an archetype are made in order, each with all its statements, so that a
 * writer can stream them; the IRIs are those of [iris]; each individual is in the module [moduleIri].
 */
class ArchetypeIkmMapper(vocab: IkmVocab, iris: ArchetypeIkmIris, rmLinks: RmLinks, moduleIri: String) {

    companion object {
        /** Catalogue class of archetypes. */
        const val ARCHETYPE_CLASS: String = "archetype"

        /** Serialisation format of the archetypes of a library. */
        const val SERIALISATION_FORMAT: String = "ADL2"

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

    /**
     * The individuals of the archetype with [physicalId]: [archetype] is the form mapped (e.g.
     * differential), [flat] its flat form (for the texts of its terms, and the RM types of
     * path-compressed attributes); [parentIri] is that of the archetype it specialises, if in the
     * ontology, and [sourceFile] its source file.
     */
    fun map(physicalId: String, archetype: Archetype, flat: AuthoredArchetype, parentIri: String?, sourceFile: String?): ArchetypeIkmResult {
        val mapping = Mapping(physicalId, archetype, flat)
        mapping.writeArchetype(parentIri, sourceFile)
        mapping.nodes.forEach { it -> mapping.writeNode(it) }
        return ArchetypeIkmResult(mapping.statements, mapping.nodes.size, mapping.unresolvedRm)
    }

    // ---- Implementation ----

    private val valueFactory: ValueFactory = SimpleValueFactory.getInstance()

    /** A constraint of the definition, the model element of [kind] made of it, with [iri]. */
    private data class Node(val constraint: ArchetypeConstraint, val kind: IkmElementKind, val iri: IRI, val path: String)

    /** The mapping of one archetype. */
    private inner class Mapping(physicalId: String, archetype: Archetype, flat: AuthoredArchetype) {

        val physicalId: String = physicalId

        val archetype: Archetype = archetype

        val flat: AuthoredArchetype = flat

        val statements: MutableList<Statement> = mutableListOf()

        val unresolvedRm: MutableList<String> = mutableListOf()

        /** Language of the labels: the original language of the archetype. */
        val language: String = flat.originalLanguage

        val archetypeIri: IRI = valueFactory.createIRI(iris.artefactIri(ARCHETYPE_CLASS, physicalId))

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
                var iri = iris.elementIri(kind, physicalId, path)
                while (!elementIris.add(iri)) {
                    index++
                    iri = iris.elementIri(kind, physicalId, path, index)
                }
                if (index > 1)
                    Logger.debug { "IKM: $physicalId: several constraints with the tag of $path; the IRI of this one ends in _$index" }
                val node = Node(constraint, kind, valueFactory.createIRI(iri), path)
                result.add(node)
                nodesByConstraint[constraint] = node
            }
            fun visit(obj: CObject) {
                add(obj, kindOf(obj), obj.path)
                if (obj is CComplexObject)
                    obj.attributes.forEach { attr ->
                        add(attr, IkmElementKind.ATTRIBUTE, fullPath(attr))
                        attr.children.forEach { it -> visit(it) }
                    }
            }
            visit(archetype.definition)
            nodes = result
        }

        // ---- Archetype ----

        fun writeArchetype(parentIri: String?, sourceFile: String?) {
            val s = archetypeIri
            individual(s, vocab.archetype, termText(archetype.definition.nodeId) ?: physicalId)
            text(s, vocab.identifier, physicalId)
            text(s, vocab.version, archetype.archetypeId.releaseVersion)
            text(s, vocab.adlVersion, flat.adlVersion)
            text(s, vocab.uid, flat.uid)
            text(s, vocab.buildUid, flat.buildUid)
            text(s, vocab.serializationFormat, SERIALISATION_FORMAT)
            text(s, vocab.sourceLifecycleState, flat.description.lifecycleState)
            text(s, vocab.library, iris.library)
            text(s, vocab.sourceFile, sourceFile)
            link(s, vocab.referenceModel, rmLinks.rmIris.referenceModelIri)
            link(s, vocab.specializes, parentIri)
            nodes.firstOrNull()?.let { it -> add(s, vocab.definition, it.iri) }
            nodes.forEach { it -> add(s, vocab.elements, it.iri) }
        }

        // ---- Elements ----

        fun writeNode(node: Node) {
            val s = node.iri
            val constraint = node.constraint
            individual(s, vocab.elementClass(node.kind), nodeLabel(constraint))
            add(s, vocab.owner, archetypeIri)
            constraint.parent?.let { it -> nodesByConstraint[it] }?.let { it -> add(s, vocab.parent, it.iri) }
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
                else -> {}
            }
            if (obj is CComplexObject)
                obj.attributes.forEach { it -> nodesByConstraint[it]?.let { child -> add(s, vocab.children, child.iri) } }
        }

        private fun writeAttribute(s: IRI, attr: CAttribute, path: String) {
            val ownerType = ownerRmTypeName(attr, path)
            rmLink(s, vocab.rmAttribute, ownerType?.let { it -> rmLinks.rmAttributeIri(it, attr.rmAttributeName) }, "${ownerType ?: "?"}.${attr.rmAttributeName}")
            text(s, vocab.existence, attr.existence?.asString())
            text(s, vocab.cardinality, attr.cardinality?.asString())
            attr.children.forEach { it -> nodesByConstraint[it]?.let { child -> add(s, vocab.children, child.iri) } }
        }

        // ---- Statements ----

        /** The statements common to all individuals: types, label, display text, PURI, module. */
        private fun individual(s: IRI, type: IRI, label: String) {
            add(s, RDF.TYPE, OWL.NAMEDINDIVIDUAL)
            add(s, RDF.TYPE, type)
            add(s, RDFS.LABEL, valueFactory.createLiteral(label, language))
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

        /** Text of the term [code] in the original language, if defined. */
        private fun termText(code: String): String? =
            flat.terminology.takeIf { it -> it.hasTermDefinition(language, code) }?.termDefinition(language, code)?.text

        /** Label of [constraint]: an attribute by its RM name; an object by the text of its node id, else by its RM type. */
        private fun nodeLabel(constraint: ArchetypeConstraint): String =
            when (constraint) {
                is CAttribute -> constraint.rmAttributeName
                is CObject -> termText(constraint.nodeId) ?: constraint.rmTypeName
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
         * path), else that of its parent.
         */
        private fun ownerRmTypeName(attr: CAttribute, path: String): String? =
            runCatching { flat.attributeAtPath(path).parent?.rmTypeName }.getOrNull() ?: attr.parent?.rmTypeName
    }

    private fun kindOf(obj: CObject): IkmElementKind =
        when (obj) {
            is CArchetypeRoot -> IkmElementKind.USE
            is ArchetypeSlot -> IkmElementKind.SLOT
            else -> IkmElementKind.OBJECT
        }
}
