package org.splashform.archetypeIkm

import org.eclipse.rdf4j.model.IRI
import org.eclipse.rdf4j.model.Value
import org.eclipse.rdf4j.model.ValueFactory
import org.eclipse.rdf4j.model.impl.SimpleValueFactory
import org.eclipse.rdf4j.model.vocabulary.OWL
import org.eclipse.rdf4j.model.vocabulary.RDF
import org.eclipse.rdf4j.model.vocabulary.RDFS
import org.eclipse.rdf4j.model.vocabulary.XSD
import org.eclipse.rdf4j.rio.RDFWriter
import org.eclipse.rdf4j.rio.helpers.BasicWriterSettings
import org.eclipse.rdf4j.rio.rdfxml.RDFXMLWriter
import org.splashform.aom2.model.archetype.Archetype
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CObject
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeGraph.KgLibraryView
import org.splashform.archetypeGraph.KgSourceForm
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchLibAuthoredArchetype
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.archetypeLibrary.ArchLibTemplateOverlay
import org.splashform.archetypeReporting.ArchetypeReportSummary
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.bmmOntology.IkmIriScheme
import org.splashform.bmmOntology.RmOntologyIris
import org.splashform.grammarUtils.Logger
import java.io.File

/**
 * Exporter of the artefacts of a library to IKM ontologies, one per BMM model they are based on
 * (normally one), each `<output dir>/ikm-<safe model id>-<library>.owl` in RDF/XML, importing
 * the IKM ontology of its model (`ikm-<safe model id>`, published by the BMM tools):
 *  - the archetypes and templates that [view] selects (valid, the most recent version of each
 *    major version), in the form it uses (e.g. differential): archetypes with the archetype they
 *    specialise; templates with their root archetype, the archetypes and templates they use
 *    (an overlay standing for the archetype it specialises), and their overlays;
 *  - the overlays of the templates, with the archetype each specialises;
 *  - the OPT of each fully valid template, generated from it, with the archetypes it is made of;
 *    with its definition (a whole flattened tree, so large) only if [optDefinitions].
 *
 * With the ontologies, a catalogue ([IkmCatalogue], `catalog-v001.xml`) for Protégé, mapping them
 * and those they import to their files, assumed to be in one directory.
 *
 * Each artefact has its descriptions and terminology (an OPT, those of its template), in the
 * [languages], or if none (the default), in its original language.
 *
 * Only the constraints of the definitions whose final code is in the terminology are written;
 * primitive object constraints only if [primitiveObjects] (see [ArchetypeIkmMapper]).
 *
 * The ontologies are streamed, one artefact at a time (each individual an `rdf:Description`, with
 * its types): an artefact whose mapping fails is left out (and counted in the summary), the
 * others are written. [sourceFile] gives the source file of an archetype (relative to the library
 * root), if known.
 */
class IkmLibraryExporter(
    view: KgLibraryView,
    libraryName: String,
    outputDir: File,
    sourceFile: (ArchLibAuthoredArchetype) -> String? = { _ -> null },
    optDefinitions: Boolean = false,
    languages: List<String> = emptyList(),
    scheme: IkmIriScheme = IkmIriScheme.default,
    primitiveObjects: Boolean = false
) {

    companion object {
        /** Extension of the ontology files. */
        const val FILE_EXTENSION: String = ".owl"

        /** Id of the module (`kg__module`) of all the individuals. FIXME: as that of the RM ontologies, pending a decision on modules. */
        const val MODULE_ID: String = "openehr-draft-example"

        /**
         * The languages in [text], a list separated by commas or spaces, e.g. `en, sv`; none (the
         * original language of each artefact) if blank.
         */
        fun parseLanguages(text: String): List<String> = text.split(',', ' ', ';').map { it -> it.trim() }.filter { it -> it.isNotEmpty() }

        /** The name of the file of the IKM ontology of the archetypes based on [model] of the library with [libraryName]. */
        fun ontologyFileName(libraryName: String, model: BmmModel): String =
            ArchetypeIkmIris(libraryName).ontologyName(RmOntologyIris(model)) + FILE_EXTENSION

        /** True if [file] is an IKM ontology file of the library with [libraryName]. */
        fun isOntologyFile(file: File, libraryName: String): Boolean =
            file.isFile && file.name.startsWith(RmOntologyIris.ONTOLOGY_NAME_PREFIX) &&
                file.name.endsWith("-${ArchetypeIkmIris.librarySegment(libraryName)}$FILE_EXTENSION")

        /** All the `use_archetype` nodes of [archetyped], at any depth (including those under others, as in an OPT). */
        fun archetypeRoots(archetyped: Archetype): List<CArchetypeRoot> {
            val result = mutableListOf<CArchetypeRoot>()
            fun visit(obj: CObject) {
                if (obj is CArchetypeRoot)
                    result.add(obj)
                if (obj is CComplexObject)
                    obj.attributes.forEach { attr -> attr.children.forEach { it -> visit(it) } }
            }
            visit(archetyped.definition)
            return result
        }
    }

    val view: KgLibraryView = view

    val libraryName: String = libraryName

    val outputDir: File = outputDir

    val sourceFile: (ArchLibAuthoredArchetype) -> String? = sourceFile

    val optDefinitions: Boolean = optDefinitions

    /** Languages of the terms and descriptions exported (and their variants, e.g. `en-gb` for `en`); if none, the original language of each artefact. */
    val languages: List<String> = languages

    /** True if the primitive object constraints of the definitions are written. */
    val primitiveObjects: Boolean = primitiveObjects

    val vocab: IkmVocab = IkmVocab(scheme)

    val iris: ArchetypeIkmIris = ArchetypeIkmIris(libraryName, scheme)

    /** Ontology files written by the last [export]. */
    val filesWritten: MutableList<File> = mutableListOf()

    /** The catalogue written by the last [export], if any. */
    var catalogueFile: File? = null
        private set

    /** Number of artefacts of each kind written by the last [export]. */
    val artefactCounts: MutableMap<IkmArtefactKind, Int> = sortedMapOf()

    /** RM types and attributes not found by the last [export], by name, with the number of constraints on each. */
    val unresolvedRm: MutableMap<String, Int> = sortedMapOf()

    /** Archetype references of `use_archetype` nodes not found in the ontologies by the last [export]. */
    val unresolvedRefs: MutableSet<String> = sortedSetOf()

    /**
     * Write the ontologies of the artefacts, replacing any IKM ontology files of the library in
     * [outputDir] (and no other files). [ArchetypeReportSummary.archetypesProcessed] counts the
     * archetypes and templates written; overlays and OPTs are counted in [artefactCounts].
     */
    fun export(): ArchetypeReportSummary {
        filesWritten.clear()
        catalogue.entries.clear()
        artefactCounts.clear()
        unresolvedRm.clear()
        unresolvedRefs.clear()
        outputDir.mkdirs()
        outputDir.listFiles().orEmpty().filter { it -> isOntologyFile(it, libraryName) }.forEach { it -> it.delete() }
        File(outputDir, IkmCatalogue.FILE_NAME).delete()
        catalogueFile = null
        val artefacts = view.selected.values.sortedBy { it -> it.id.physicalId }
        val summary = artefacts.groupBy { it -> it.refModel }.entries.fold(ArchetypeReportSummary()) { summary, (model, alas) -> summary + exportModel(model, alas) }
        if (catalogue.entries.isNotEmpty())
            catalogueFile = catalogue.write(outputDir)
        return summary
    }

    // ---- Implementation ----

    private val valueFactory: ValueFactory = SimpleValueFactory.getInstance()

    private val catalogue: IkmCatalogue = IkmCatalogue(scheme)

    /** The artefacts in the ontologies, with their kinds: the selected archetypes and templates, and the overlays of the templates. */
    private val exported: Map<ArchLibArchetype, IkmArtefactKind> by lazy {
        val result = linkedMapOf<ArchLibArchetype, IkmArtefactKind>()
        view.selected.values.forEach { ala ->
            when (ala) {
                is ArchLibTemplate -> {
                    result[ala] = IkmArtefactKind.TEMPLATE
                    ala.overlays.forEach { it -> result[it] = IkmArtefactKind.OVERLAY }
                }
                else -> result[ala] = IkmArtefactKind.ARCHETYPE
            }
        }
        result
    }

    /** Write the ontology of [alas], the archetypes and templates based on [model]. */
    private fun exportModel(model: BmmModel, alas: List<ArchLibAuthoredArchetype>): ArchetypeReportSummary {
        val rmIris = runCatching { RmOntologyIris(model, vocab.scheme) }.getOrElse { it ->
            Logger.error { "IKM: archetypes of ${model.modelId} not exported: ${it.message}" }
            return ArchetypeReportSummary(failed = alas.size)
        }
        val mapper = ArchetypeIkmMapper(vocab, iris, RmLinks(model, rmIris), vocab.scheme.module(MODULE_ID), { it -> refTarget(it) }, languages, primitiveObjects)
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
            fun write(name: String, artefact: () -> IkmArtefact): Boolean =
                runCatching { mapper.map(artefact()) }
                    .onSuccess { result ->
                        result.statements.forEach { it -> writer.handleStatement(it) }
                        result.unresolvedRm.forEach { it -> unresolvedRm.merge(it, 1, Int::plus) }
                    }
                    .onFailure { it -> Logger.error { "IKM: $name not exported: $it" } }
                    .isSuccess
            alas.forEach { ala ->
                val artefactOk = write(ala.id.physicalId) { authoredArtefact(ala) }
                when {
                    artefactOk -> processed++
                    else -> failed++
                }
                if (artefactOk && ala is ArchLibTemplate) {
                    ala.overlays.sortedBy { it -> it.id.physicalId }.forEach { overlay ->
                        if (!write(overlay.id.physicalId) { overlayArtefact(overlay) })
                            failed++
                    }
                    if (ala.compilationState == CompilationState.VALIDATED && !write("OPT of ${ala.id.physicalId}") { optArtefact(ala) })
                        failed++
                }
            }
            writer.endRDF()
        }
        filesWritten.add(file)
        catalogue.addOntology(iris.ontologyIri(rmIris), file.name, rmIris)
        unresolvedRefs.addAll(mapper.unresolvedRefs)
        if (unresolvedRm.isNotEmpty())
            Logger.debug { "IKM: RM types and attributes not found in ${model.modelId}: $unresolvedRm" }
        if (mapper.unresolvedRefs.isNotEmpty())
            Logger.debug { "IKM: archetypes used but not in the ontology: ${mapper.unresolvedRefs}" }
        return ArchetypeReportSummary(filesWritten = 1, archetypesProcessed = processed, failed = failed)
    }

    // ---- Artefacts ----

    /** An archetype or template, with its links. */
    private fun authoredArtefact(ala: ArchLibAuthoredArchetype): IkmArtefact {
        val kind = exported.getValue(ala)
        val links = when (ala) {
            is ArchLibTemplate -> templateLinks(ala)
            else -> listOfNotNull(parentArchetypeIri(ala)?.let { it -> vocab.specializes to it })
        }
        return count(IkmArtefact(kind, ala.id.physicalId, view.archetype(ala), ala.safeFlatArchetype, links, sourceFile(ala)))
    }

    /** An overlay of a template, with the archetype it specialises. */
    private fun overlayArtefact(overlay: ArchLibTemplateOverlay): IkmArtefact {
        val links = listOfNotNull(parentArchetypeIri(overlay)?.let { it -> vocab.overlaySpecializes to it })
        val archetype = if (view.form == KgSourceForm.FLAT) overlay.safeFlatArchetype else overlay.safeDifferentialArchetype
        return count(IkmArtefact(IkmArtefactKind.OVERLAY, overlay.id.physicalId, archetype, overlay.safeFlatArchetype, links, hasMetadata = false))
    }

    /**
     * The OPT of [template], generated from it, with the archetypes it is made of: the root
     * archetype of the template, and those of its `use_archetype` nodes (for an overlay, the
     * archetype it specialises; for a template, its root archetype).
     */
    private fun optArtefact(template: ArchLibTemplate): IkmArtefact {
        val opt = template.opt
        val links = mutableListOf<Pair<IRI, String>>(vocab.generatedFrom to iris.artefactIri(IkmArtefactKind.TEMPLATE, template.id.physicalId))
        val sources = listOfNotNull(parentArchetypeIri(template)) + archetypeRoots(opt).mapNotNull { it -> sourceArchetypeIri(it.archetypeRef) }
        sources.distinct().forEach { it -> links.add(vocab.sourceArchetypes to it) }
        // its descriptions and terminology are those of its template (and its component archetypes)
        return count(IkmArtefact(IkmArtefactKind.OPT, template.id.physicalId, opt, opt, links,
            withDefinition = optDefinitions, withDescriptions = false, withTerminology = false, authored = template.flatTemplate))
    }

    /** IRI of the archetype that the reference [ref] in an OPT stands for: the archetype, the one an overlay specialises, or a template's root archetype. */
    private fun sourceArchetypeIri(ref: String): String? {
        val target = refTarget(ref) ?: return null
        return target.archetypeIri ?: view.library.archetypeMatchingRef(ref)?.let { it -> exportedVersion(it) }?.let { it -> parentArchetypeIri(it) }
    }

    private fun count(artefact: IkmArtefact): IkmArtefact {
        artefactCounts.merge(artefact.kind, 1, Int::plus)
        return artefact
    }

    /**
     * The links of [template]: its root archetype (the archetype it specialises), the archetypes
     * and templates used by it and its overlays (an overlay standing for the archetype it
     * specialises), and its overlays.
     */
    private fun templateLinks(template: ArchLibTemplate): List<Pair<IRI, String>> {
        val result = mutableListOf<Pair<IRI, String>>()
        parentArchetypeIri(template)?.let { it -> result.add(vocab.rootArchetype to it) }
        val self = iris.artefactIri(IkmArtefactKind.TEMPLATE, template.id.physicalId)
        val targets = (listOf(template.safeDifferentialArchetype) + template.overlays.map { it -> it.safeDifferentialArchetype })
            .flatMap { it -> archetypeRoots(it) }
            .mapNotNull { it -> refTarget(it.archetypeRef) }
        targets.mapNotNull { it -> it.archetypeIri }.distinct().forEach { it -> result.add(vocab.usesArchetypes to it) }
        targets.mapNotNull { it -> it.templateIri }.filter { it -> it != self }.distinct().forEach { it -> result.add(vocab.usesTemplates to it) }
        template.overlays.sortedBy { it -> it.id.physicalId }.forEach { it -> result.add(vocab.overlays to iris.artefactIri(IkmArtefactKind.OVERLAY, it.id.physicalId)) }
        return result
    }

    // ---- References ----

    /** IRI of the archetype that [ala] specialises, if in the ontologies. */
    private fun parentArchetypeIri(ala: ArchLibArchetype): String? {
        val parent = ala.specialisationParent ?: return null
        val exportedParent = exportedVersion(parent)
        return when {
            exportedParent != null && exported[exportedParent] == IkmArtefactKind.ARCHETYPE -> iris.artefactIri(IkmArtefactKind.ARCHETYPE, exportedParent.id.physicalId)
            else -> {
                Logger.debug { "IKM: ${ala.id.physicalId}: its parent ${parent.id.physicalId} is not an archetype of the ontology" }
                null
            }
        }
    }

    /** [ala] if in the ontologies, else the version of it there (the one selected of its major version), if any. */
    private fun exportedVersion(ala: ArchLibArchetype): ArchLibArchetype? =
        when {
            ala in exported -> ala
            else -> view.selected[ala.id.semanticId]
        }

    /** What the archetype reference [ref] stands for in the ontologies, if anything. */
    private fun refTarget(ref: String): IkmRefTarget? {
        val target = view.library.archetypeMatchingRef(ref)?.let { it -> exportedVersion(it) } ?: return null
        val rootIri = iris.rootIri(target.id.physicalId)
        return when (exported[target]) {
            IkmArtefactKind.ARCHETYPE -> IkmRefTarget(iris.artefactIri(IkmArtefactKind.ARCHETYPE, target.id.physicalId), null, null, rootIri)
            IkmArtefactKind.TEMPLATE -> IkmRefTarget(null, iris.artefactIri(IkmArtefactKind.TEMPLATE, target.id.physicalId), null, rootIri)
            IkmArtefactKind.OVERLAY -> IkmRefTarget(parentArchetypeIri(target), null, iris.artefactIri(IkmArtefactKind.OVERLAY, target.id.physicalId), rootIri)
            else -> null
        }
    }

    // ---- Header ----

    private fun namespaces(writer: RDFWriter) {
        writer.handleNamespace(IkmVocab.CATALOGUE_PREFIX, vocab.scheme.catalogueNamespace)
        writer.handleNamespace(IkmVocab.IKM_PREFIX, vocab.scheme.ikmNamespace)
        writer.handleNamespace(IkmVocab.TIRS_PREFIX, vocab.scheme.tirsNamespace)
        writer.handleNamespace(OWL.PREFIX, OWL.NAMESPACE)
        writer.handleNamespace(RDF.PREFIX, RDF.NAMESPACE)
        writer.handleNamespace(RDFS.PREFIX, RDFS.NAMESPACE)
        writer.handleNamespace(XSD.PREFIX, XSD.NAMESPACE)
    }

    /** The ontology: its IRI, label and comment, and its import of the ontology of the model. */
    private fun writeHeader(writer: RDFWriter, rmIris: RmOntologyIris, count: Int) {
        val s: IRI = valueFactory.createIRI(iris.ontologyIri(rmIris))
        fun add(p: IRI, o: Value) = writer.handleStatement(valueFactory.createStatement(s, p, o))
        add(RDF.TYPE, OWL.ONTOLOGY)
        add(OWL.IMPORTS, valueFactory.createIRI(rmIris.ontologyIri))
        add(RDFS.LABEL, valueFactory.createLiteral("$libraryName archetypes in IKM", "en"))
        add(RDFS.COMMENT, valueFactory.createLiteral(
            "The $count archetypes and templates of the library $libraryName based on ${rmIris.safeModelId} ${rmIris.release}, in IKM, " +
                "with the overlays and operational templates of the templates: each a resource, the constraints of its definition its elements.", "en"))
    }
}
