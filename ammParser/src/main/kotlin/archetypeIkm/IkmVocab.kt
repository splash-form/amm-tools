package org.splashform.archetypeIkm

import org.eclipse.rdf4j.model.IRI
import org.eclipse.rdf4j.model.ValueFactory
import org.eclipse.rdf4j.model.impl.SimpleValueFactory
import org.splashform.bmmOntology.IkmIriScheme

/**
 * The classes and properties of the IKM vocabulary (`ikm:`) and of the openEHR catalogue ontology
 * (`ehr:`, `ikmopenehr.owl`) used in the IKM ontologies of archetype libraries, with the IRIs of
 * [scheme]. The catalogue's names are those of `ikmopenehr.owl` (e.g. `archetypeuse`, not the
 * `archetypeoccurrence` of its model guide).
 */
class IkmVocab(scheme: IkmIriScheme = IkmIriScheme.default) {

    companion object {
        /** Prefix of the catalogue namespace. */
        const val CATALOGUE_PREFIX: String = "ehr"

        /** Prefix of the IKM namespace. */
        const val IKM_PREFIX: String = "ikm"
    }

    val scheme: IkmIriScheme = scheme

    private val valueFactory: ValueFactory = SimpleValueFactory.getInstance()

    private fun ehr(name: String): IRI = valueFactory.createIRI(scheme.catalogueTerm(name))

    private fun ikm(name: String): IRI = valueFactory.createIRI(scheme.ikmTerm(name))

    // ---- Classes ----

    val archetype: IRI = artefactClass(IkmArtefactKind.ARCHETYPE)

    // ---- IKM properties ----

    /** The display text of an individual. */
    val kgDisplay: IRI = ikm("thing.dp.kgdisplay")

    /** The PURI of an individual (its own IRI, as an `xsd:anyURI`). */
    val kgUri: IRI = ikm("thing.dp.kguri")

    // ---- openEHR objects ----

    val module: IRI = ehr("openehrobject.op.module")
    val elements: IRI = ehr("openehrobject.op.elements")
    val library: IRI = ehr("openehrobject.dp.library")
    val sourceFile: IRI = ehr("openehrobject.dp.sourcefile")

    // ---- Model artefacts ----

    val definition: IRI = ehr("modelartifact.op.definition")
    val referenceModel: IRI = ehr("modelartifact.op.referencemodel")
    val identifier: IRI = ehr("modelartifact.dp.identifier")
    val version: IRI = ehr("modelartifact.dp.version")
    val adlVersion: IRI = ehr("modelartifact.dp.adlversion")
    val uid: IRI = ehr("modelartifact.dp.uid")
    val buildUid: IRI = ehr("modelartifact.dp.builduid")
    val serializationFormat: IRI = ehr("modelartifact.dp.serializationformat")
    val sourceLifecycleState: IRI = ehr("modelartifact.dp.sourcelifecyclestate")
    val specializes: IRI = ehr("archetype.op.specializes")

    // ---- Templates, overlays and OPTs ----

    val rootArchetype: IRI = ehr("template.op.rootarchetype")
    val usesArchetypes: IRI = ehr("template.op.usesarchetypes")
    val usesTemplates: IRI = ehr("template.op.usestemplates")
    val overlays: IRI = ehr("template.op.overlays")
    val overlaySpecializes: IRI = ehr("templateoverlay.op.specializes")
    val generatedFrom: IRI = ehr("operationaltemplate.op.generatedfrom")
    val sourceArchetypes: IRI = ehr("operationaltemplate.op.sourcearchetypes")

    // ---- Model elements ----

    val owner: IRI = ehr("modelelement.op.owner")
    val parent: IRI = ehr("modelelement.op.parent")
    val localId: IRI = ehr("modelelement.dp.localid")
    val sourcePath: IRI = ehr("modelelement.dp.sourcepath")

    // ---- Constraint nodes ----

    val children: IRI = ehr("constraintnode.op.children")
    val aomType: IRI = ehr("constraintnode.dp.aomtype")
    val expression: IRI = ehr("constraintnode.dp.expression")
    val rmType: IRI = ehr("objectconstraint.op.rmtype")
    val occurrences: IRI = ehr("objectconstraint.dp.occurrences")
    val rmAttribute: IRI = ehr("attributeconstraint.op.rmattribute")
    val existence: IRI = ehr("attributeconstraint.dp.existence")
    val cardinality: IRI = ehr("attributeconstraint.dp.cardinality")
    val sourceNodes: IRI = ehr("constraintnode.op.sourcenodes")

    // ---- Archetype uses and slots ----

    val useArchetype: IRI = ehr("archetypeuse.op.archetype")
    val useTemplate: IRI = ehr("archetypeuse.op.template")
    val useOverlay: IRI = ehr("archetypeuse.op.overlay")
    val slotIncludes: IRI = ehr("archetypeslot.dp.includes")
    val slotExcludes: IRI = ehr("archetypeslot.dp.excludes")
    val slotIsClosed: IRI = ehr("archetypeslot.dp.isclosed")

    /** The class of the elements of [kind]. */
    fun elementClass(kind: IkmElementKind): IRI = ehr(kind.className)

    /** The class of the artefacts of [kind]. */
    fun artefactClass(kind: IkmArtefactKind): IRI = ehr(kind.className)
}

/** The kinds of artefact of a library (resources of its ontology), by their catalogue class. */
enum class IkmArtefactKind(val className: String) {
    ARCHETYPE("archetype"),
    TEMPLATE("template"),
    /** A template overlay (a resource of its own in the catalogue, not an element of its template). */
    OVERLAY("templateoverlay"),
    /** An operational template, generated from a template. */
    OPT("operationaltemplate")
}

/** The kinds of model element of the definition of an archetype, by their catalogue class. */
enum class IkmElementKind(val className: String) {
    /** A `C_COMPLEX_OBJECT` (or proxy), or a primitive object constraint. */
    OBJECT("objectconstraint"),
    /** A `C_ATTRIBUTE`. */
    ATTRIBUTE("attributeconstraint"),
    /** An `ARCHETYPE_SLOT`. */
    SLOT("archetypeslot"),
    /** A `C_ARCHETYPE_ROOT` (`use_archetype`). */
    USE("archetypeuse")
}
