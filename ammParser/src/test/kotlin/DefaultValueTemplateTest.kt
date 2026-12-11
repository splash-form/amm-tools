import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.primitive.CInteger
import org.splashform.aom2.model.primitive.CString
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.persistence.AomForm
import org.splashform.aom2.persistence.AomFormat
import org.splashform.aom2.persistence.ArchetypeDtoMaterialiser
import org.splashform.aom2.persistence.ArchetypeDtoSerialiser
import org.splashform.aom2.serialiser.ArchetypeAdl2Serialiser
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.ArchetypeLibraryCompiler
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeLibrary.ArchLibTemplate
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The default values of the reference library's test archetype (`adl2/archetypes/features/
 * default_values`) and the templates specialising it (`adl2/templates`): through the
 * differential and flat forms, the OPT, the ADL serialisation and the DTOs; and the errors of the
 * template whose defaults are not valid.
 */
class DefaultValueTemplateTest {

    @BeforeEach
    fun loadLibrary() {
        TestRepositories.registerReference()
        TestRepositories.useLibrary(TestRepositories.referenceRepoPath, true)
    }

    @Test
    fun defaultValuesThroughDifferentialFlatAndOpt() {
        val template = compiledTemplate(TEMPLATE_ID, CompilationState.VALIDATED)
        val flat = template.safeFlatArchetype

        // the template's defaults replace the archetype's: of a primitive constraint, and of an object
        assertEquals("Cigarettes", assertIs<CString>(child(element(flat, TEXT_PATH), "value")).defaultValue)
        val severity = assertNotNull(element(flat, ORDINAL_PATH).defaultObject)
        assertEquals(3, assertIs<CInteger>(child(severity, "value")).singleValue)
        assertEquals("at5", assertIs<CTerminologyCode>(child(severity, "symbol")).constraint)
        // the ordinal keeps its tuple, from the archetype
        assertTrue(element(flat, ORDINAL_PATH).hasAttributeTuples)

        // the archetype's other defaults are inherited
        assertEquals("at1", assertIs<CTerminologyCode>(child(element(flat, CODED_PATH), "defining_code")).defaultValue)

        // the differential form of the template has only its own
        val diff = template.safeDifferentialArchetyped
        assertTrue(diff.hasPath(ORDINAL_PATH))
        assertTrue(!diff.hasPath(CODED_PATH))

        // OPT
        assertEquals(3, assertIs<CInteger>(child(assertNotNull(element(template.opt, ORDINAL_PATH).defaultObject), "value")).singleValue)
    }

    @Test
    fun defaultValuesNotValid() {
        val template = compiledTemplate(BAD_TEMPLATE_ID, CompilationState.VALIDATE_FAILED)
        val errors = template.errors.statuses.values.flatten().map { it -> it.message }
        listOf("VDFCF", "default value 900.0", "default value 9, [at5]").forEach { expected ->
            assertTrue(errors.any { it -> expected in it }, "no error with \"$expected\" in:\n${errors.joinToString("\n")}")
        }
    }

    @Test
    fun defaultValuesRoundTrip() {
        val archetype = compiledTemplate(TEMPLATE_ID, CompilationState.VALIDATED).specialisationParent!!.safeDifferentialArchetyped

        // ADL
        val adl = ArchetypeAdl2Serialiser().serialise(archetype)
        listOf("value matches {\"Snus\", \"Cigarettes\"; = \"Snus\"}", "defining_code matches {[ac1; = at1]}", "}.default matches {", "value matches {2}").forEach { it ->
            assertTrue(it in adl, "no \"$it\" in:\n$adl")
        }

        // DTO
        val bytes = ArchetypeDtoSerialiser.serialise(archetype, AomForm.SRC, AomFormat.JSON)
        val again = assertNotNull(ArchetypeDtoMaterialiser.materialise(bytes, AomFormat.JSON, { _ -> true })).archetyped
        assertEquals("Snus", assertIs<CString>(child(element(again, TEXT_PATH), "value")).defaultValue)
        assertEquals("at1", assertIs<CTerminologyCode>(child(element(again, CODED_PATH), "defining_code")).defaultValue)
        assertEquals(2, assertIs<CInteger>(child(assertNotNull(element(again, ORDINAL_PATH).defaultObject), "value")).singleValue)
    }

    // ---- Implementation ----

    private fun compiledTemplate(id: String, expected: CompilationState): ArchLibTemplate {
        val library = ArchetypeEnv.libraries.currentLibrary
        val compiler = ArchetypeLibraryCompiler()
        compiler.setupBuild(ArchetypeCompilerBuildArgs(library, fromScratch = true))
        compiler.buildMatchingArtefacts(Regex.escape(id))
        compiler.finaliseBuild()
        val template = assertIs<ArchLibTemplate>(library.archetypeWithId(id))
        assertEquals(CompilationState.VALIDATED, template.specialisationParent?.compilationState, template.specialisationParent?.errors?.statuses.toString())
        assertEquals(expected, template.compilationState, template.errors.statuses.toString())
        return template
    }

    private fun element(archetyped: Archetyped, path: String): CComplexObject = assertIs<CComplexObject>(archetyped.objectAtPath(path))

    private fun child(obj: CComplexObject, attrName: String) = obj.attributeWithName(attrName).children.single()

    private companion object {
        const val TEMPLATE_ID: String = "openEHR-EHR-OBSERVATION.t_default_values_test.v1.0.0"
        const val BAD_TEMPLATE_ID: String = "openEHR-EHR-OBSERVATION.t_default_values_bad.v1.0.0"
        const val ITEMS: String = "/data[id2]/events[id3]/data[id4]/items"
        const val TEXT_PATH: String = "$ITEMS[id5]/value[id6]"
        const val CODED_PATH: String = "$ITEMS[id7]/value[id8]"
        const val ORDINAL_PATH: String = "$ITEMS[id15]/value[id16]"
    }
}
