import org.eclipse.rdf4j.model.IRI
import org.eclipse.rdf4j.model.Model
import org.eclipse.rdf4j.model.Resource
import org.eclipse.rdf4j.model.impl.SimpleValueFactory
import org.eclipse.rdf4j.model.util.Models
import org.eclipse.rdf4j.model.vocabulary.OWL
import org.eclipse.rdf4j.model.vocabulary.RDF
import org.eclipse.rdf4j.rio.RDFFormat
import org.eclipse.rdf4j.rio.Rio
import org.junit.jupiter.api.Test
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.archetypeIkm.ArchetypeIkmIris
import org.splashform.archetypeIkm.ArchetypeIkmMapper
import org.splashform.archetypeIkm.IkmElementKind
import org.splashform.archetypeIkm.IkmLibraryExporter
import org.splashform.archetypeIkm.IkmVocab
import org.splashform.archetypeLibrary.ArchLibAuthoredArchetype
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.bmmOntology.RmOntologyIris
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The IKM ontology of a library (Task014, phase 2): the archetypes of the SPLASH demonstration
 * template library, each a resource with the constraints of its definition as elements, linked
 * to the RM types and attributes of the IKM ontology of the openEHR RM.
 */
class IkmExportTest {

    private val vocab: IkmVocab = IkmVocab()

    private val valueFactory = SimpleValueFactory.getInstance()

    @Test
    fun aomTypeNamesAreThoseOfTheAom() {
        assertEquals("C_COMPLEX_OBJECT", ArchetypeIkmMapper.aomTypeName(CComplexObject("ELEMENT", "id1")))
        assertEquals("C_ATTRIBUTE", ArchetypeIkmMapper.aomTypeName(CAttribute.makeSingle("value")))
        assertEquals("ckm-adl2-mirror", ArchetypeIkmIris.librarySegment("CKM ADL2 mirror"))
        assertEquals("splash-adl2-tpl", ArchetypeIkmIris.librarySegment("SPLASH-ADL2-TPL"))
    }

    @Test
    fun elementIrisEndInTheTagsOfTheirPaths() {
        assertEquals("root", ArchetypeIkmIris.pathTag("/"))
        assertEquals("data_id2_items_id3_1_value", ArchetypeIkmIris.pathTag("/data[id2]/items[id3.1]/value"))
        assertEquals("value_id40_1_defining_code_id9999", ArchetypeIkmIris.pathTag("/value[id40.1]/defining_code[id9999]"))
        val iris = ArchetypeIkmIris("SPLASH-ADL2-TPL")
        val base = "http://bki.skane.se/ikm/id/ikmopenehr:attributeconstraint/splash-adl2-tpl/openEHR-EHR-EVALUATION.problem.v1.0.0/definition/"
        assertEquals(base + "data_id2_items", iris.elementIri(IkmElementKind.ATTRIBUTE, PROBLEM_ID, "/data[id2]/items"))
        assertEquals(base + "data_id2_items_2", iris.elementIri(IkmElementKind.ATTRIBUTE, PROBLEM_ID, "/data[id2]/items", 2))
    }

    @Test
    fun templateLibraryOntology() {
        TestRepositories.registerTemplates()
        val libraryInterface = TestRepositories.libraryInterface(TestRepositories.templateRepoPath)
        val outputDir = Files.createTempDirectory("ikm-export").toFile()
        try {
            val summary = libraryInterface.exportIkm(outputDir = outputDir)
            assertEquals(0, summary.failed, "export failures: $summary")
            val files = outputDir.listFiles().orEmpty().filter { it -> IkmLibraryExporter.isOntologyFile(it, libraryInterface.ikmLibraryName) }
            assertEquals(listOf("ikm-org.openehr_healthcare-splash-adl2-tpl.owl"), files.map { it -> it.name })
            assertEquals(summary.filesWritten, files.size)

            // the file is RDF/XML, read back
            val model = files.first().inputStream().use { it -> Rio.parse(it, "", RDFFormat.RDFXML) }
            val archetypes = model.filter(null, RDF.TYPE, vocab.archetype).subjects()
            assertEquals(expectedArchetypeCount(libraryInterface.key), archetypes.size)
            assertEquals(summary.archetypesProcessed, archetypes.size)

            // the ontology imports that of the RM
            val bmmModel = libraryArchetypes(libraryInterface.key).first().refModel
            val rmIris = RmOntologyIris(bmmModel)
            val ontology = model.filter(null, RDF.TYPE, OWL.ONTOLOGY).subjects().single()
            assertEquals(rmIris.ontologyIri, Models.objectIRI(model.filter(ontology, OWL.IMPORTS, null)).get().stringValue())

            assertRmLinksArePublished(model, bmmModel, rmIris)
            assertElementsAreOwnedAndLinked(model, archetypes)
            assertProblemDiagnosis(model)
            println("IKM ontology of ${libraryInterface.ikmLibraryName}: ${archetypes.size} archetypes, ${model.size} statements")
        } finally {
            outputDir.deleteRecursively()
        }
    }

    // ---- Implementation ----

    /** Every RM type and attribute linked to is one the IKM publisher writes for the model: a class, and a property of the class that declares it. */
    private fun assertRmLinksArePublished(model: Model, bmmModel: BmmModel, rmIris: RmOntologyIris) {
        val published = mutableSetOf<String>()
        bmmModel.classDefinitions.values.forEach { cl ->
            published.add(rmIris.rmTypeIri(cl.name))
            cl.properties().keys.forEach { it -> published.add(rmIris.rmAttributeIri(cl.name, it)) }
        }
        val types = model.filter(null, vocab.rmType, null).objects().map { it -> it.stringValue() }.toSet()
        val attributes = model.filter(null, vocab.rmAttribute, null).objects().map { it -> it.stringValue() }.toSet()
        assertTrue(types.isNotEmpty() && attributes.isNotEmpty())
        assertTrue(published.containsAll(types), "not published: ${types - published}")
        assertTrue(published.containsAll(attributes), "not published: ${attributes - published}")
        // e.g. an attribute declared in an ancestor of its class
        assertTrue(rmIris.rmAttributeIri("CARE_ENTRY", "protocol") in attributes, attributes.filter { it -> it.endsWith("/protocol") }.toString())
    }

    /** Every element is owned by an archetype, and its parent and children are elements of the same archetype. */
    private fun assertElementsAreOwnedAndLinked(model: Model, archetypes: Set<Resource>) {
        val elementClasses = IkmElementKind.entries.map { it -> vocab.elementClass(it) }
        val elements = elementClasses.flatMap { it -> model.filter(null, RDF.TYPE, it).subjects() }.toSet()
        assertTrue(elements.size > archetypes.size * 5, "only ${elements.size} elements")
        elements.forEach { element ->
            val owner = model.filter(element, vocab.owner, null).objects().single() as Resource
            assertTrue(owner in archetypes, "$element owned by $owner")
            val related = model.filter(element, vocab.parent, null).objects() + model.filter(element, vocab.children, null).objects()
            related.forEach { it ->
                assertTrue(it in elements, "$element: $it is not an element")
                assertEquals(owner, model.filter(it as Resource, vocab.owner, null).objects().single())
            }
            assertEquals(1, model.filter(null, vocab.elements, element).subjects().size)
        }
        archetypes.forEach { it -> assertTrue(Models.objectIRI(model.filter(it, vocab.definition, null)).isPresent, "$it has no definition") }
    }

    /** A specialised archetype: specialises its parent, and has a root object of its RM type, with its label. */
    private fun assertProblemDiagnosis(model: Model) {
        val iris = ArchetypeIkmIris("SPLASH-ADL2-TPL")
        val archetype = iri(iris.artefactIri("archetype", PROBLEM_DIAGNOSIS_ID))
        assertEquals(iri(iris.artefactIri("archetype", PROBLEM_ID)), Models.objectIRI(model.filter(archetype, vocab.specializes, null)).get())
        assertEquals(PROBLEM_DIAGNOSIS_ID, Models.objectLiteral(model.filter(archetype, vocab.identifier, null)).get().label)
        val root = Models.objectIRI(model.filter(archetype, vocab.definition, null)).get()
        assertEquals(iri(iris.elementIri(IkmElementKind.OBJECT, PROBLEM_DIAGNOSIS_ID, "/")), root)
        assertTrue(root.stringValue().endsWith("/definition/root"), root.stringValue())
        assertTrue(Models.objectIRI(model.filter(root, vocab.rmType, null)).get().stringValue().endsWith("/EVALUATION"))
        assertEquals("C_COMPLEX_OBJECT", Models.objectLiteral(model.filter(root, vocab.aomType, null)).get().label)
    }

    private fun iri(value: String): IRI = valueFactory.createIRI(value)

    private fun libraryArchetypes(key: String): List<ArchLibAuthoredArchetype> {
        val result = mutableListOf<ArchLibAuthoredArchetype>()
        ArchetypeEnv.libraries.library(key).doAllArchetypes { it ->
            if (it is ArchLibAuthoredArchetype && it !is ArchLibTemplate && it.isValid) result.add(it)
        }
        return result
    }

    /** Number of archetypes exported: the valid archetypes (not templates), one version of each major version. */
    private fun expectedArchetypeCount(key: String): Int = libraryArchetypes(key).map { it -> it.id.semanticId }.toSet().size

    companion object {
        private const val PROBLEM_ID = "openEHR-EHR-EVALUATION.problem.v1.0.0"
        private const val PROBLEM_DIAGNOSIS_ID = "openEHR-EHR-EVALUATION.problem-diagnosis.v1.0.0"
    }
}
