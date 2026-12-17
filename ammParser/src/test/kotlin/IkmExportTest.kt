import org.eclipse.rdf4j.model.IRI
import org.eclipse.rdf4j.model.Model
import org.eclipse.rdf4j.model.Resource
import org.eclipse.rdf4j.model.impl.SimpleValueFactory
import org.eclipse.rdf4j.model.util.Models
import org.eclipse.rdf4j.model.vocabulary.OWL
import org.eclipse.rdf4j.model.vocabulary.RDF
import org.eclipse.rdf4j.model.vocabulary.RDFS
import org.eclipse.rdf4j.rio.RDFFormat
import org.eclipse.rdf4j.rio.Rio
import org.junit.jupiter.api.Test
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeIkm.ArchetypeIkmIris
import org.splashform.archetypeIkm.ArchetypeIkmMapper
import org.splashform.archetypeIkm.IkmArtefactKind
import org.splashform.archetypeIkm.IkmCatalogue
import org.splashform.archetypeIkm.IkmElementKind
import org.splashform.archetypeIkm.IkmLibraryExporter
import org.splashform.archetypeIkm.IkmVocab
import org.splashform.archetypeLibrary.ArchLibAuthoredArchetype
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.archetypeLibrary.ArchetypeLibraryInterface
import org.splashform.archetypeReporting.ArchetypeReportSummary
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.bmmOntology.IkmIriScheme
import org.splashform.bmmOntology.RmOntologyIris
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The IKM ontology of a library (Task014, phases 2 and 3): the archetypes, templates, overlays
 * and OPTs of the SPLASH demonstration template library, each a resource with the constraints of
 * its definition as elements, linked to each other and to the RM types and attributes of the IKM
 * ontology of the openEHR RM.
 */
class IkmExportTest {

    private val vocab: IkmVocab = IkmVocab()

    private val valueFactory = SimpleValueFactory.getInstance()

    private val iris: ArchetypeIkmIris = ArchetypeIkmIris(LIBRARY_NAME)

    @Test
    fun aomTypeNamesAreThoseOfTheAom() {
        assertEquals("C_COMPLEX_OBJECT", ArchetypeIkmMapper.aomTypeName(CComplexObject("ELEMENT", "id1")))
        assertEquals("C_ATTRIBUTE", ArchetypeIkmMapper.aomTypeName(CAttribute.makeSingle("value")))
        assertEquals("ckm-adl2-mirror", ArchetypeIkmIris.librarySegment("CKM ADL2 mirror"))
        assertEquals("adl2-tpl", ArchetypeIkmIris.librarySegment(LIBRARY_NAME))
    }

    @Test
    fun lifecycleStatesAreThoseOfTheCatalogue() {
        assertEquals("draft", ArchetypeIkmMapper.lifecycleStateName("in_development"))
        assertEquals("inreview", ArchetypeIkmMapper.lifecycleStateName("release_candidate"))
        assertEquals("published", ArchetypeIkmMapper.lifecycleStateName("published"))
        assertEquals("deprecated", ArchetypeIkmMapper.lifecycleStateName("rejected"))
        assertEquals(null, ArchetypeIkmMapper.lifecycleStateName("unmanaged"))
        assertEquals("526", ArchetypeIkmMapper.targetCode("http://openehr.org/id/526"))
        assertEquals("data_id2", ArchetypeIkmMapper.bindingKeySegment("/data[id2]"))
        assertEquals("at70", ArchetypeIkmMapper.bindingKeySegment("at70"))
    }

    @Test
    fun languagesIncludeTheirVariants() {
        assertTrue(ArchetypeIkmMapper.isLanguageIncluded("en", listOf("en", "sv")))
        assertTrue(ArchetypeIkmMapper.isLanguageIncluded("en-GB", listOf("en", "sv")))
        assertTrue(ArchetypeIkmMapper.isLanguageIncluded("sv", listOf("en", "sv")))
        assertTrue(!ArchetypeIkmMapper.isLanguageIncluded("pt-br", listOf("en", "sv")))
        assertTrue(!ArchetypeIkmMapper.isLanguageIncluded("eng", listOf("en")))
    }

    @Test
    fun byDefaultTheTermsAndDescriptionsAreInTheOriginalLanguage() {
        withExport(templateLibrary(), optDefinitions = false) { model, _ ->
            // each artefact's terms are in one language, its original one (as its label), e.g. Brazilian Portuguese for the address archetype
            val originals = libraryArtefacts(TestRepositories.libraryInterface(TestRepositories.templateRepoPath).key)
                .associate { it -> iri(iris.artefactIri(if (it is ArchLibTemplate) IkmArtefactKind.TEMPLATE else IkmArtefactKind.ARCHETYPE, it.id.physicalId)) to it.safeFlatArchetype.originalLanguage }
            val byOwner = model.filter(null, vocab.termLanguage, null).groupBy { it -> Models.objectIRI(model.filter(it.subject, vocab.owner, null)).get() }
            byOwner.forEach { (owner, statements) ->
                val languages = statements.map { it -> it.`object`.stringValue() }.toSet()
                assertEquals(1, languages.size, "$owner: $languages")
                originals[owner]?.let { it -> assertEquals(setOf(it), languages, "$owner") }
            }
            assertTrue(byOwner.keys.count { it -> it in originals } > originals.size / 2)
            val address = iri(iris.artefactIri(IkmArtefactKind.ARCHETYPE, ADDRESS_ID))
            assertEquals("pt-br", originals[address])
            assertEquals("pt-br", Models.objectLiteral(model.filter(address, RDFS.LABEL, null)).get().language.get())
        }
    }

    @Test
    fun onlyTheTermsAndDescriptionsInTheLanguagesAreExported() {
        withExport(templateLibrary(), optDefinitions = false, languages = listOf("en")) { model, _ ->
            val languages = model.filter(null, vocab.termLanguage, null).objects().map { it -> it.stringValue() }.toSet() +
                model.filter(null, vocab.descriptionLanguage, null).objects().map { it -> it.stringValue() }.toSet()
            assertEquals(setOf("en"), languages)
            // an archetype whose original language is not English is labelled in English, if it has English
            val address = iri(iris.artefactIri(IkmArtefactKind.ARCHETYPE, ADDRESS_ID))
            assertEquals("en", Models.objectLiteral(model.filter(address, RDFS.LABEL, null)).get().language.get())
        }
    }

    @Test
    fun elementIrisEndInTheTagsOfTheirPaths() {
        assertEquals("root", ArchetypeIkmIris.pathTag("/"))
        assertEquals("data_id2_items_id3_1_value", ArchetypeIkmIris.pathTag("/data[id2]/items[id3.1]/value"))
        assertEquals("value_id40_1_defining_code_id9999", ArchetypeIkmIris.pathTag("/value[id40.1]/defining_code[id9999]"))
        val base = "http://bki.skane.se/ikm/id/ikmopenehr:attributeconstraint/adl2-tpl/openEHR-EHR-EVALUATION.problem.v1.0.0/definition/"
        assertEquals(base + "data_id2_items", iris.elementIri(IkmElementKind.ATTRIBUTE, PROBLEM_ID, "/data[id2]/items"))
        assertEquals(base + "data_id2_items_2", iris.elementIri(IkmElementKind.ATTRIBUTE, PROBLEM_ID, "/data[id2]/items", 2))
        // the elements of an OPT are told apart from those of its template
        assertTrue(iris.rootIri(CLINICAL_INFO_ID, IkmArtefactKind.OPT).endsWith("/$CLINICAL_INFO_ID/opt/root"))
    }

    @Test
    fun templateLibraryOntology() {
        val libraryInterface = templateLibrary()
        withExport(libraryInterface, optDefinitions = false) { model, summary ->
            val archetypes = subjectsOf(model, IkmArtefactKind.ARCHETYPE)
            val templates = subjectsOf(model, IkmArtefactKind.TEMPLATE)
            assertEquals(expectedCount(libraryInterface.key) { it -> it !is ArchLibTemplate }, archetypes.size)
            assertEquals(expectedCount(libraryInterface.key) { it -> it is ArchLibTemplate }, templates.size)
            assertEquals(summary.archetypesProcessed, archetypes.size + templates.size)
            assertEquals(validTemplates(libraryInterface.key).size, subjectsOf(model, IkmArtefactKind.OPT).size)

            // the ontology imports that of the RM
            val bmmModel = libraryArtefacts(libraryInterface.key).first().refModel
            val rmIris = RmOntologyIris(bmmModel)
            val ontology = model.filter(null, RDF.TYPE, OWL.ONTOLOGY).subjects().single()
            assertEquals(rmIris.ontologyIri, Models.objectIRI(model.filter(ontology, OWL.IMPORTS, null)).get().stringValue())

            assertRmLinksArePublished(model, bmmModel, rmIris)
            assertNoDanglingReferences(model, rmIris)
            assertElementsAreOwnedAndLinked(model)
            assertProblemDiagnosis(model)
            assertClinicalInfoTemplate(model)
            assertUsesAndSlots(model)
            assertDescriptionsAndTerminology(model)
            // without their definitions, OPTs have no elements
            subjectsOf(model, IkmArtefactKind.OPT).forEach { it -> assertTrue(model.filter(it, vocab.elements, null).isEmpty(), "$it has elements") }
            println("IKM ontology of $LIBRARY_NAME: ${archetypes.size} archetypes, ${templates.size} templates, ${model.size} statements")
        }
    }

    @Test
    fun optDefinitionsAreExportedOnRequest() {
        withExport(templateLibrary(), optDefinitions = true) { model, _ ->
            val opt = iri(iris.artefactIri(IkmArtefactKind.OPT, CLINICAL_INFO_ID))
            val root = Models.objectIRI(model.filter(opt, vocab.definition, null)).get()
            assertEquals(iri(iris.rootIri(CLINICAL_INFO_ID, IkmArtefactKind.OPT)), root)
            val elements = model.filter(opt, vocab.elements, null).objects()
            assertTrue(elements.size > model.filter(iri(iris.artefactIri(IkmArtefactKind.TEMPLATE, CLINICAL_INFO_ID)), vocab.elements, null).size,
                "the OPT should have more elements than its template")
            elements.forEach { it -> assertEquals(opt, model.filter(it as Resource, vocab.owner, null).objects().single()) }
            // the archetype uses of the OPT are labelled by the terms of their archetypes
            val uses = model.filter(null, RDF.TYPE, vocab.elementClass(IkmElementKind.USE)).subjects().filter { it -> it in elements }
            assertTrue(uses.isNotEmpty())
            assertTrue(uses.all { it -> Models.objectLiteral(model.filter(it, RDFS.LABEL, null)).get().label.any { ch -> ch.isLowerCase() } })
            assertNoDanglingReferences(model, RmOntologyIris(libraryArtefacts(TestRepositories.libraryInterface(TestRepositories.templateRepoPath).key).first().refModel))
        }
    }

    @Test
    fun onlyNodesWithCodesInTheTerminologyAreWritten() {
        withExport(templateLibrary(), optDefinitions = false) { model, _ ->
            val elements = model.filter(iri(iris.artefactIri(IkmArtefactKind.ARCHETYPE, PROBLEM_ID)), vocab.elements, null).objects()
            val data = problemElement(IkmElementKind.ATTRIBUTE, "/data")
            val problem = problemElement(IkmElementKind.OBJECT, "/data[id2]/items[id3]")
            assertTrue(data in elements && problem in elements)
            // ITEM_TREE[id2] (so its attribute items) and DV_TEXT[id40] have no terms
            listOf(
                problemElement(IkmElementKind.OBJECT, "/data[id2]"),
                problemElement(IkmElementKind.ATTRIBUTE, "/data[id2]/items"),
                problemElement(IkmElementKind.OBJECT, "/data[id2]/items[id3]/value[id40]")
            ).forEach { it -> assertTrue(it !in elements && model.filter(it, null, null).isEmpty(), "$it is written") }
            // the nodes written are linked over those that are not
            assertEquals(data, Models.objectIRI(model.filter(problem, vocab.parent, null)).get())
            assertTrue(problem in model.filter(data, vocab.children, null).objects())
            // no primitive objects, by default
            val aomTypes = model.filter(null, vocab.aomType, null).objects().map { it -> it.stringValue() }.toSet()
            assertTrue(aomTypes.none { it -> it in PRIMITIVE_AOM_TYPES }, aomTypes.toString())
            assertElementsAreOwnedAndLinked(model)
        }
    }

    @Test
    fun primitiveObjectsAreWrittenOnRequest() {
        withExport(templateLibrary(), optDefinitions = false, primitiveObjects = true) { model, _ ->
            // the code of the severity, under DV_CODED_TEXT[id44], which has no term, so under the attribute value of ELEMENT[id6]
            val code = problemElement(IkmElementKind.OBJECT, "/data[id2]/items[id6]/value[id44]/defining_code[id9999]")
            val value = problemElement(IkmElementKind.ATTRIBUTE, "/data[id2]/items[id6]/value")
            assertEquals("C_TERMINOLOGY_CODE", Models.objectLiteral(model.filter(code, vocab.aomType, null)).get().label)
            assertEquals(value, Models.objectIRI(model.filter(code, vocab.parent, null)).get())
            assertTrue(code in model.filter(value, vocab.children, null).objects())
            assertTrue(model.filter(problemElement(IkmElementKind.OBJECT, "/data[id2]/items[id6]/value[id44]"), null, null).isEmpty())
            assertElementsAreOwnedAndLinked(model)
        }
    }

    // ---- Checks ----

    /** Every RM type and attribute linked to is one the IKM publisher writes for the model: a class, and a property of the class that declares it. */
    private fun assertRmLinksArePublished(model: Model, bmmModel: BmmModel, rmIris: RmOntologyIris) {
        val published = publishedRmIris(bmmModel, rmIris)
        val types = model.filter(null, vocab.rmType, null).objects().map { it -> it.stringValue() }.toSet()
        val attributes = model.filter(null, vocab.rmAttribute, null).objects().map { it -> it.stringValue() }.toSet()
        assertTrue(types.isNotEmpty() && attributes.isNotEmpty())
        assertTrue(published.containsAll(types), "not published: ${types - published}")
        assertTrue(published.containsAll(attributes), "not published: ${attributes - published}")
        // e.g. an attribute declared in an ancestor of its class
        assertTrue(rmIris.rmAttributeIri("CARE_ENTRY", "protocol") in attributes, attributes.filter { it -> it.endsWith("/protocol") }.toString())
    }

    /** Every individual of the catalogue referred to is described in the ontology, or one of the RM ontology. */
    private fun assertNoDanglingReferences(model: Model, rmIris: RmOntologyIris) {
        val described = model.subjects().map { it -> it.stringValue() }.toSet()
        val idNamespace = vocab.scheme.catalogueIdNamespace
        val dangling = model.objects().filterIsInstance<IRI>().map { it -> it.stringValue() }
            .filter { it -> it.startsWith(idNamespace) && it !in described && !it.contains("/${rmIris.safeModelId}/") }
            .toSet()
        assertTrue(dangling.isEmpty(), "references to individuals not described: ${dangling.take(5)}")
    }

    /** Every element is owned by an artefact, and its parent and children are elements of the same artefact. */
    private fun assertElementsAreOwnedAndLinked(model: Model) {
        val artefacts = IkmArtefactKind.entries.flatMap { it -> subjectsOf(model, it) }.toSet()
        val elements = IkmElementKind.entries.flatMap { it -> model.filter(null, RDF.TYPE, vocab.elementClass(it)).subjects() }.toSet()
        assertTrue(elements.size > artefacts.size * 5, "only ${elements.size} elements")
        elements.forEach { element ->
            val owner = model.filter(element, vocab.owner, null).objects().single() as Resource
            assertTrue(owner in artefacts, "$element owned by $owner")
            val related = model.filter(element, vocab.parent, null).objects() + model.filter(element, vocab.children, null).objects()
            related.forEach { it ->
                assertTrue(it in elements, "$element: $it is not an element")
                assertEquals(owner, model.filter(it as Resource, vocab.owner, null).objects().single())
            }
            assertEquals(1, model.filter(null, vocab.elements, element).subjects().size)
        }
        artefacts.filter { it -> model.filter(it, RDF.TYPE, vocab.artefactClass(IkmArtefactKind.OPT)).isEmpty() }
            .forEach { it -> assertTrue(Models.objectIRI(model.filter(it, vocab.definition, null)).isPresent, "$it has no definition") }
    }

    /** A specialised archetype: specialises its parent, and has a root object of its RM type, with its label. */
    private fun assertProblemDiagnosis(model: Model) {
        val archetype = iri(iris.artefactIri(IkmArtefactKind.ARCHETYPE, PROBLEM_DIAGNOSIS_ID))
        assertEquals(iri(iris.artefactIri(IkmArtefactKind.ARCHETYPE, PROBLEM_ID)), Models.objectIRI(model.filter(archetype, vocab.specializes, null)).get())
        assertEquals(PROBLEM_DIAGNOSIS_ID, Models.objectLiteral(model.filter(archetype, vocab.identifier, null)).get().label)
        val root = Models.objectIRI(model.filter(archetype, vocab.definition, null)).get()
        assertEquals(iri(iris.rootIri(PROBLEM_DIAGNOSIS_ID)), root)
        assertTrue(root.stringValue().endsWith("/definition/root"), root.stringValue())
        assertTrue(Models.objectIRI(model.filter(root, vocab.rmType, null)).get().stringValue().endsWith("/EVALUATION"))
        assertEquals("C_COMPLEX_OBJECT", Models.objectLiteral(model.filter(root, vocab.aomType, null)).get().label)
    }

    /** A template: its root archetype, its overlays (each specialising an archetype), the archetypes it uses, its OPT. */
    private fun assertClinicalInfoTemplate(model: Model) {
        val template = iri(iris.artefactIri(IkmArtefactKind.TEMPLATE, CLINICAL_INFO_ID))
        val archetypes = subjectsOf(model, IkmArtefactKind.ARCHETYPE)
        val root = Models.objectIRI(model.filter(template, vocab.rootArchetype, null)).get()
        assertTrue(root in archetypes, "root archetype $root")
        val overlays = model.filter(template, vocab.overlays, null).objects()
        assertEquals(CLINICAL_INFO_OVERLAY_COUNT, overlays.size)
        val specialised = overlays.map { overlay ->
            assertTrue(!model.filter(overlay as Resource, RDF.TYPE, vocab.artefactClass(IkmArtefactKind.OVERLAY)).isEmpty(), "$overlay is not an overlay")
            assertTrue(Models.objectIRI(model.filter(overlay, vocab.definition, null)).isPresent)
            Models.objectIRI(model.filter(overlay, vocab.overlaySpecializes, null)).get().also { it -> assertTrue(it in archetypes, "$overlay specialises $it") }
        }.toSet()
        // the template uses the archetypes its overlays specialise (several overlays may specialise one archetype)
        val used = model.filter(template, vocab.usesArchetypes, null).objects()
        assertTrue(used.all { it -> it in archetypes } && used.containsAll(specialised), "used: $used; specialised by overlays: $specialised")

        val opt = iri(iris.artefactIri(IkmArtefactKind.OPT, CLINICAL_INFO_ID))
        assertEquals(template, Models.objectIRI(model.filter(opt, vocab.generatedFrom, null)).get())
        // the OPT is made of the root archetype, those used (also by the templates used), and those its overlays specialise
        val sources = model.filter(opt, vocab.sourceArchetypes, null).objects()
        assertTrue(sources.all { it -> it in archetypes } && root in sources && sources.containsAll(used), sources.toString())
        model.filter(template, vocab.usesTemplates, null).objects().forEach { usedTemplate ->
            assertTrue(Models.objectIRI(model.filter(usedTemplate as Resource, vocab.rootArchetype, null)).get() in sources, "the root archetype of $usedTemplate is not a source")
        }
    }

    /** Each archetype use is of an archetype or template (and overlay) of the ontology, with its root as source node; slots have their includes. */
    private fun assertUsesAndSlots(model: Model) {
        val uses = model.filter(null, RDF.TYPE, vocab.elementClass(IkmElementKind.USE)).subjects()
        assertTrue(uses.isNotEmpty())
        uses.forEach { use ->
            val target = Models.objectIRI(model.filter(use, vocab.useArchetype, null)).orElse(null) ?: Models.objectIRI(model.filter(use, vocab.useTemplate, null)).orElse(null)
            assertTrue(target != null, "$use uses nothing")
            val source = Models.objectIRI(model.filter(use, vocab.sourceNodes, null)).get()
            val overlay = Models.objectIRI(model.filter(use, vocab.useOverlay, null)).orElse(null)
            // the source node is the root of the overlay, if any, else of the archetype or template
            assertEquals(overlay ?: target, Models.objectIRI(model.filter(source, vocab.owner, null)).get())
        }
        assertTrue(uses.any { it -> !model.filter(it, vocab.useOverlay, null).isEmpty() }, "no use of an overlay")
        val slots = model.filter(null, RDF.TYPE, vocab.elementClass(IkmElementKind.SLOT)).subjects()
        assertTrue(slots.isNotEmpty())
        slots.forEach { it -> assertEquals(1, model.filter(it, vocab.slotIsClosed, null).size, "$it") }
        assertTrue(slots.any { it -> !model.filter(it, vocab.slotIncludes, null).isEmpty() }, "no slot includes")
    }

    /** Descriptions by language; terms by language and code; bindings with their local terms; value sets with their member terms; none for OPTs. */
    private fun assertDescriptionsAndTerminology(model: Model) {
        val problem = iri(iris.artefactIri(IkmArtefactKind.ARCHETYPE, PROBLEM_ID))
        val descriptions = model.filter(problem, vocab.descriptions, null).objects()
        assertTrue(descriptions.isNotEmpty())
        descriptions.forEach { it ->
            val s = it as Resource
            val lang = Models.objectLiteral(model.filter(s, vocab.descriptionLanguage, null)).get().label
            assertEquals(iri(iris.descriptionIri(PROBLEM_ID, lang)), s)
            assertTrue(Models.objectLiteral(model.filter(s, vocab.purpose, null)).isPresent, "$s has no purpose")
            assertTrue(Models.objectLiteral(model.filter(s, vocab.descriptionName, null)).isPresent, "$s has no name")
        }

        val terminology = Models.objectIRI(model.filter(problem, vocab.terminologies, null)).get()
        assertEquals(iri(iris.terminologyIri(IkmElementKind.TERMINOLOGY, PROBLEM_ID)), terminology)
        val terms = model.filter(terminology, vocab.terms, null).objects()
        assertTrue(terms.size > 10, "${terms.size} terms")
        val ac1 = iri(iris.terminologyIri(IkmElementKind.VALUE_SET, PROBLEM_ID, "ac1"))
        assertTrue(ac1 in model.filter(terminology, vocab.valueSets, null).objects())
        val members = model.filter(ac1, vocab.members, null).objects().map { it -> Models.objectLiteral(model.filter(it as Resource, vocab.termCode, null)).get().label }.toSet()
        assertEquals(setOf("at7", "at8", "at9"), members)
        terms.forEach { it -> assertEquals(terminology, Models.objectIRI(model.filter(it as Resource, vocab.parent, null)).get()) }

        val binding = iri(iris.terminologyIri(IkmElementKind.BINDING, PROCEDURE_ID, "at70", "openehr"))
        assertEquals("526", Models.objectLiteral(model.filter(binding, vocab.bindingCode, null)).get().label)
        assertEquals("http://openehr.org/id/526", Models.objectLiteral(model.filter(binding, vocab.bindingTargetValue, null)).get().label)
        val localTerms = model.filter(binding, vocab.localTerm, null).objects()
        assertTrue(localTerms.isNotEmpty() && localTerms.all { it -> Models.objectLiteral(model.filter(it as Resource, vocab.termCode, null)).get().label == "at70" })

        // all the source states are unmanaged, so no lifecycle state; OPTs have neither descriptions nor terminology
        assertTrue(model.filter(null, vocab.lifecycleState, null).isEmpty())
        subjectsOf(model, IkmArtefactKind.OPT).forEach { it ->
            assertTrue(model.filter(it, vocab.descriptions, null).isEmpty() && model.filter(it, vocab.terminologies, null).isEmpty(), "$it")
        }
    }

    /**
     * The catalogue maps the ontology in [ontologyFile], that of its RM (and its version), and
     * those they import, to files in its directory.
     */
    private fun assertCatalogue(catalogue: File, ontologyFile: String) {
        assertTrue(catalogue.isFile, "no catalogue")
        val entries = Regex("""<uri name="([^"]+)" uri="([^"]+)"/>""").findAll(catalogue.readText()).associate { it -> it.groupValues[1] to it.groupValues[2] }
        val rmIris = RmOntologyIris("org.openehr_domain-healthcare", "1.1.0")
        assertEquals(ontologyFile, entries[vocab.scheme.ontology(ontologyFile.removeSuffix(IkmLibraryExporter.FILE_EXTENSION))])
        assertEquals("ikm-org.openehr_domain-healthcare.owl", entries[rmIris.ontologyIri])
        assertEquals("ikm-org.openehr_domain-healthcare.owl", entries[rmIris.ontologyVersionIri])
        // as in the catalogue of the IKM openEHR package
        assertEquals("ikmopenehr.owl", entries["http://kg.uid.regionstockholm.se/kg/ont/ontology/ikmopenehr/_history/20261215-sandbox1"])
        assertEquals("ikmopenehr.owl", entries["http://kg.uid.regionstockholm.se/kg/ont/ontology/ikmopenehr"])
        assertEquals("tirs.owl", entries["http://bki.skane.se/tirs/ont/_history/20261110-openehr1"])
        assertEquals("tirs.owl", entries["http://bki.skane.se/tirs/ont/"])
        assertEquals("ikm.owl", entries["http://bki.skane.se/ikm/_history/20261110-openehr1"])
        assertEquals("ikm.owl", entries["http://bki.skane.se/ikm/ont/"])
    }

    /**
     * With other roots, all the IRIs of the ontology and catalogue are under them: those of the
     * catalogue (its classes and properties in its `#` namespace, prefix `ehr`, and its ontology)
     * under the organisation root; the others (IKM and TIRS, prefixes `ikm` and `tirs`, the
     * ontologies made with the catalogue, the individuals) under the TIRS/IKM root.
     */
    @Test
    fun theRootsAreThoseGiven() {
        val outputDir = Files.createTempDirectory("ikm-export-root").toFile()
        try {
            val scheme = IkmIriScheme("http://example.org/", "http://tools.example.org")
            val summary = templateLibrary().exportIkm(outputDir = outputDir, scheme = scheme)
            assertEquals(0, summary.failed, "export failures: $summary")
            val text = outputDir.listFiles().orEmpty().single { it -> it.name.endsWith(IkmLibraryExporter.FILE_EXTENSION) }.readText()
            assertTrue(text.contains("""xmlns:ehr="http://example.org/kg/ont/ikmopenehr#""""), "the catalogue namespace")
            assertTrue(text.contains("""xmlns:ikm="http://tools.example.org/ikm/ont/""""), "the IKM namespace")
            assertTrue(text.contains("""xmlns:tirs="http://tools.example.org/tirs/ont/""""), "the TIRS namespace")
            assertTrue(text.contains("<ikm:thing.dp.kguri"), "IKM properties by their prefix")
            assertTrue(text.contains("""rdf:about="http://tools.example.org/ikm/id/ikmopenehr:archetype/"""), "the archetypes")
            assertTrue(text.contains("""<rdf:type rdf:resource="http://example.org/kg/ont/ikmopenehr#archetype"/>"""), "the archetype class")
            assertTrue(text.contains("""<owl:imports rdf:resource="http://tools.example.org/ikm/id/ontology/ikm-org.openehr_domain-healthcare"/>"""), "the RM import")
            assertTrue(Regex("""http://(?!example\.org|tools\.example\.org|www\.w3\.org)[^"<\s]*""").findAll(text)
                .map { it -> it.value }.filterNot { it -> it.startsWith("http://openehr.org/") || it.startsWith("http://snomed.info/") }.none(),
                "IRIs not under the root")
            val catalogue = File(outputDir, IkmCatalogue.FILE_NAME).readText()
            val names = Regex("""<uri name="([^"]+)"""").findAll(catalogue).map { it -> it.groupValues[1] }.toList()
            assertTrue(names.all { it -> it.startsWith("http://example.org/kg/ont/ontology/ikmopenehr") || it.startsWith("http://tools.example.org/") }, catalogue)
            assertTrue("http://tools.example.org/ikm/ont/" in names && "http://tools.example.org/tirs/ont/" in names, catalogue)
        } finally {
            outputDir.deleteRecursively()
        }
    }

    @Test
    fun languageListsAreParsed() {
        assertEquals(listOf("en", "sv"), IkmLibraryExporter.parseLanguages(" en, sv "))
        assertEquals(listOf("en", "sv"), IkmLibraryExporter.parseLanguages("en sv"))
        assertEquals(emptyList(), IkmLibraryExporter.parseLanguages("  "))
    }

    // ---- Implementation ----

    private fun templateLibrary(): ArchetypeLibraryInterface {
        TestRepositories.registerTemplates()
        return TestRepositories.libraryInterface(TestRepositories.templateRepoPath)
    }

    /** [check] the ontology exported from the library of [libraryInterface] (to a temporary directory), read back. */
    private fun withExport(
        libraryInterface: ArchetypeLibraryInterface, optDefinitions: Boolean, languages: List<String> = emptyList(),
        primitiveObjects: Boolean = false, check: (Model, ArchetypeReportSummary) -> Unit
    ) {
        val outputDir = Files.createTempDirectory("ikm-export").toFile()
        try {
            val summary = libraryInterface.exportIkm(outputDir = outputDir, optDefinitions = optDefinitions, languages = languages, primitiveObjects = primitiveObjects)
            assertEquals(0, summary.failed, "export failures: $summary")
            val files = outputDir.listFiles().orEmpty().filter { it -> IkmLibraryExporter.isOntologyFile(it, libraryInterface.ikmLibraryName) }
            assertEquals(listOf("ikm-org.openehr_domain-healthcare-adl2-tpl.owl"), files.map { it -> it.name })
            assertEquals(summary.filesWritten, files.size)
            assertCatalogue(File(outputDir, IkmCatalogue.FILE_NAME), files.first().name)
            check(files.first().inputStream().use { it -> Rio.parse(it, "", RDFFormat.RDFXML) }, summary)
        } finally {
            outputDir.deleteRecursively()
        }
    }

    /** The element of [kind] at [path] of the archetype [PROBLEM_ID]. */
    private fun problemElement(kind: IkmElementKind, path: String): IRI = iri(iris.elementIri(kind, PROBLEM_ID, path))

    private fun subjectsOf(model: Model, kind: IkmArtefactKind): Set<Resource> = model.filter(null, RDF.TYPE, vocab.artefactClass(kind)).subjects()

    private fun publishedRmIris(bmmModel: BmmModel, rmIris: RmOntologyIris): Set<String> {
        val result = mutableSetOf<String>()
        bmmModel.classDefinitions.values.forEach { cl ->
            result.add(rmIris.rmTypeIri(cl.name))
            cl.properties().keys.forEach { it -> result.add(rmIris.rmAttributeIri(cl.name, it)) }
        }
        return result
    }

    private fun iri(value: String): IRI = valueFactory.createIRI(value)

    /** The valid archetypes and templates of the library. */
    private fun libraryArtefacts(key: String): List<ArchLibAuthoredArchetype> {
        val result = mutableListOf<ArchLibAuthoredArchetype>()
        ArchetypeEnv.libraries.library(key).doAllArchetypes { it ->
            if (it is ArchLibAuthoredArchetype && it.isValid) result.add(it)
        }
        return result
    }

    /** Number of artefacts exported that match [filter]: one version of each major version. */
    private fun expectedCount(key: String, filter: (ArchLibAuthoredArchetype) -> Boolean): Int =
        libraryArtefacts(key).filter(filter).map { it -> it.id.semanticId }.toSet().size

    /** The fully valid templates (of which OPTs are generated). */
    private fun validTemplates(key: String): List<ArchLibTemplate> =
        libraryArtefacts(key).filterIsInstance<ArchLibTemplate>().filter { it -> it.compilationState == CompilationState.VALIDATED }

    companion object {
        private const val LIBRARY_NAME = "ADL2-TPL"
        private const val PROBLEM_ID = "openEHR-EHR-EVALUATION.problem.v1.0.0"

        /** The AOM types of the primitive object constraints. */
        private val PRIMITIVE_AOM_TYPES: Set<String> = setOf(
            "C_STRING", "C_INTEGER", "C_REAL", "C_BOOLEAN", "C_DATE", "C_TIME", "C_DATE_TIME", "C_DURATION", "C_TERMINOLOGY_CODE"
        )
        private const val ADDRESS_ID = "openEHR-DEMOGRAPHIC-ADDRESS.address.v1.0.0"
        private const val PROCEDURE_ID = "openEHR-EHR-ACTION.procedure.v1.4.3"
        private const val PROBLEM_DIAGNOSIS_ID = "openEHR-EHR-EVALUATION.problem-diagnosis.v1.0.0"
        private const val CLINICAL_INFO_ID = "openEHR-EHR-COMPOSITION.t_clinical_info_ds_sf.v1.0.0"
        private const val CLINICAL_INFO_OVERLAY_COUNT = 8
    }
}
