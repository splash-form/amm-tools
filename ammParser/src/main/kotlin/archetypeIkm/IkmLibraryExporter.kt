package org.splashform.archetypeIkm

import org.eclipse.rdf4j.model.IRI
import org.eclipse.rdf4j.model.ValueFactory
import org.eclipse.rdf4j.model.impl.SimpleValueFactory
import org.eclipse.rdf4j.model.vocabulary.OWL
import org.eclipse.rdf4j.model.vocabulary.RDF
import org.eclipse.rdf4j.model.vocabulary.RDFS
import org.eclipse.rdf4j.model.vocabulary.XSD
import org.eclipse.rdf4j.rio.RDFWriter
import org.eclipse.rdf4j.rio.helpers.BasicWriterSettings
import org.eclipse.rdf4j.rio.rdfxml.RDFXMLWriter
import org.splashform.archetypeGraph.KgLibraryView
import org.splashform.archetypeLibrary.ArchLibAuthoredArchetype
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.archetypeReporting.ArchetypeReportSummary
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.bmmOntology.IkmIriScheme
import org.splashform.bmmOntology.RmOntologyIris
import org.splashform.grammarUtils.Logger
import java.io.File

/**
 * Exporter of the archetypes of a library to IKM ontologies, one per BMM model the archetypes are
 * based on (normally one), each `<output dir>/ikm-<safe model id>-<library>.owl` in RDF/XML,
 * importing the IKM ontology of its model (`ikm-<safe model id>`, published by the BMM tools).
 * The archetypes are those [view] selects (valid, the most recent version of each major version),
 * in the form it uses (e.g. differential); not yet templates, template overlays or OPTs.
 *
 * The ontologies are streamed, one archetype at a time (each individual an `rdf:Description`, with
 * its types): an archetype whose mapping fails is left out (and counted in the summary), the
 * others are written. [sourceFile] gives the source file of an archetype (relative to the library
 * root), if known.
 */
class IkmLibraryExporter(
    view: KgLibraryView,
    libraryName: String,
    outputDir: File,
    sourceFile: (ArchLibAuthoredArchetype) -> String? = { _ -> null },
    scheme: IkmIriScheme = IkmIriScheme.default
) {

    companion object {
        /** Extension of the ontology files. */
        const val FILE_EXTENSION: String = ".owl"

        /** Id of the module (`kg__module`) of all the individuals. FIXME: as that of the RM ontologies, pending a decision on modules. */
        const val MODULE_ID: String = "openehr-draft-example"

        /** True if [file] is an IKM ontology file of the library with [libraryName]. */
        fun isOntologyFile(file: File, libraryName: String): Boolean =
            file.isFile && file.name.startsWith(RmOntologyIris.ONTOLOGY_NAME_PREFIX) &&
                file.name.endsWith("-${ArchetypeIkmIris.librarySegment(libraryName)}$FILE_EXTENSION")
    }

    val view: KgLibraryView = view

    val libraryName: String = libraryName

    val outputDir: File = outputDir

    val sourceFile: (ArchLibAuthoredArchetype) -> String? = sourceFile

    val vocab: IkmVocab = IkmVocab(scheme)

    val iris: ArchetypeIkmIris = ArchetypeIkmIris(libraryName, scheme)

    /** Files written by the last [export]. */
    val filesWritten: MutableList<File> = mutableListOf()

    /** RM types and attributes not found by the last [export], by name, with the number of constraints on each. */
    val unresolvedRm: MutableMap<String, Int> = sortedMapOf()

    /**
     * Write the ontologies of the archetypes, replacing any IKM ontology files of the library in
     * [outputDir] (and no other files).
     */
    fun export(): ArchetypeReportSummary {
        filesWritten.clear()
        unresolvedRm.clear()
        outputDir.mkdirs()
        outputDir.listFiles().orEmpty().filter { it -> isOntologyFile(it, libraryName) }.forEach { it -> it.delete() }
        val archetypes = view.selected.values.filter { it -> it !is ArchLibTemplate }.sortedBy { it -> it.id.physicalId }
        return archetypes.groupBy { it -> it.refModel }.entries.fold(ArchetypeReportSummary()) { summary, (model, alas) -> summary + exportModel(model, alas) }
    }

    // ---- Implementation ----

    private val valueFactory: ValueFactory = SimpleValueFactory.getInstance()

    /** Write the ontology of [alas], the archetypes based on [model]. */
    private fun exportModel(model: BmmModel, alas: List<ArchLibAuthoredArchetype>): ArchetypeReportSummary {
        val rmIris = runCatching { RmOntologyIris(model, vocab.scheme) }.getOrElse { it ->
            Logger.error { "IKM: archetypes of ${model.modelId} not exported: ${it.message}" }
            return ArchetypeReportSummary(failed = alas.size)
        }
        val mapper = ArchetypeIkmMapper(vocab, iris, RmLinks(model, rmIris), vocab.scheme.module(MODULE_ID))
        val inOntology = alas.map { it -> it.id.semanticId }.toSet()
        val file = File(outputDir, iris.ontologyName(rmIris) + FILE_EXTENSION)
        var processed = 0
        var failed = 0
        file.outputStream().buffered().use { out ->
            // the plain writer: each individual on its own (the pretty writer nests an
            // individual in the property of the previous one that refers to it)
            val writer = RDFXMLWriter(out)
            writer.writerConfig.set(BasicWriterSettings.PRETTY_PRINT, true)
            writer.startRDF()
            namespaces(writer)
            writeHeader(writer, rmIris, alas.size)
            alas.forEach { ala ->
                runCatching { mapper.map(ala.id.physicalId, view.archetype(ala), ala.safeFlatArchetype, parentIri(ala, inOntology), sourceFile(ala)) }
                    .onSuccess { result ->
                        result.statements.forEach { it -> writer.handleStatement(it) }
                        result.unresolvedRm.forEach { it -> unresolvedRm.merge(it, 1, Int::plus) }
                        processed++
                    }
                    .onFailure { it ->
                        Logger.error { "IKM: ${ala.id.physicalId} not exported: $it" }
                        failed++
                    }
            }
            writer.endRDF()
        }
        filesWritten.add(file)
        if (unresolvedRm.isNotEmpty())
            Logger.debug { "IKM: RM types and attributes not found in ${model.modelId}: $unresolvedRm" }
        return ArchetypeReportSummary(filesWritten = 1, archetypesProcessed = processed, failed = failed)
    }

    private fun namespaces(writer: RDFWriter) {
        writer.handleNamespace(IkmVocab.CATALOGUE_PREFIX, vocab.scheme.catalogueNamespace)
        writer.handleNamespace(IkmVocab.IKM_PREFIX, vocab.scheme.ikmNamespace)
        writer.handleNamespace(OWL.PREFIX, OWL.NAMESPACE)
        writer.handleNamespace(RDF.PREFIX, RDF.NAMESPACE)
        writer.handleNamespace(RDFS.PREFIX, RDFS.NAMESPACE)
        writer.handleNamespace(XSD.PREFIX, XSD.NAMESPACE)
    }

    /** The ontology: its IRI, label and comment, and its import of the ontology of the model. */
    private fun writeHeader(writer: RDFWriter, rmIris: RmOntologyIris, count: Int) {
        val s: IRI = valueFactory.createIRI(iris.ontologyIri(rmIris))
        fun add(p: IRI, o: org.eclipse.rdf4j.model.Value) = writer.handleStatement(valueFactory.createStatement(s, p, o))
        add(RDF.TYPE, OWL.ONTOLOGY)
        add(OWL.IMPORTS, valueFactory.createIRI(rmIris.ontologyIri))
        add(RDFS.LABEL, valueFactory.createLiteral("$libraryName archetypes in IKM", "en"))
        add(RDFS.COMMENT, valueFactory.createLiteral(
            "The $count archetypes of the library $libraryName based on ${rmIris.safeModelId} ${rmIris.release}, in IKM: each archetype a resource, the constraints of its definition its elements.", "en"))
    }

    /** IRI of the archetype [ala] specialises, if in the ontology (based on the same model, and selected). */
    private fun parentIri(ala: ArchLibAuthoredArchetype, inOntology: Set<String>): String? {
        val parent = ala.specialisationParent as? ArchLibAuthoredArchetype ?: return null
        return when {
            parent.id.semanticId in inOntology && view.isSelected(parent) -> iris.artefactIri(ArchetypeIkmMapper.ARCHETYPE_CLASS, parent.id.physicalId)
            else -> {
                Logger.debug { "IKM: ${ala.id.physicalId}: its parent ${parent.id.physicalId} is not in the ontology" }
                null
            }
        }
    }
}
