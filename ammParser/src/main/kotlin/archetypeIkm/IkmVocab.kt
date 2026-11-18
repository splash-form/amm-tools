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

    val archetype: IRI = ehr(ArchetypeIkmMapper.ARCHETYPE_CLASS)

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

    /** The class of the elements of [kind]. */
    fun elementClass(kind: IkmElementKind): IRI = ehr(kind.className)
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
