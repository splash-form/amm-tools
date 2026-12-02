import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.aom2.model.archetype.Archetype
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CDefaultValue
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The default values of the reference library's test archetype (`adl2/archetypes/features/
 * default_values`) and the template specialising it (`adl2/templates`): in their differential and
 * flat forms, the template's OPT, the ADL serialisation and the DTOs.
 */
class DefaultValueTemplateTest {

    @BeforeEach
    fun loadLibrary() {
        TestRepositories.registerReference()
        TestRepositories.useLibrary(TestRepositories.referenceRepoPath, true)
    }

    @Test
    fun defaultValuesThroughDifferentialFlatAndOpt() {
        val template = compiledTemplate()

        // the template's own: the redefined default of the text, and one of the weight pinned at a path from the root
        val diff = template.safeDifferentialArchetype
        assertEquals("Cigarettes", text(assertNotNull(text(diff))))
        assertEquals(listOf(WEIGHT_VALUE_PATH), diff.definition.defaultValues.keys.toList())

        // flat: the template's defaults replace the archetype's; the archetype's others are inherited;
        // the pinned defaults are on the objects at their paths
        val flat = template.safeFlatArchetype
        assertEquals("Cigarettes", text(assertNotNull(text(flat))))
        assertTrue(flat.definition.defaultValues.isEmpty(), flat.definition.defaultValues.toString())
        val weight = assertNotNull(element(flat, "$WEIGHT_VALUE_PATH[id10]").defaultValue)
        assertEquals("70", (weight.value["magnitude"] as JsonPrimitive).content)
        assertEquals(WEIGHT_VALUE_PATH, weight.sourcePath)
        // the more specialised default wins: the template's own on the value, over the archetype's pinned there
        val timing = assertNotNull(element(flat, "/data[id2]/events[id3]/data[id4]/items[id7]/value[id8]").defaultValue)
        assertEquals("3 months before", text(timing))
        assertEquals("DV_CODED_TEXT", assertNotNull(element(template.specialisationParent!!.safeFlatArchetype,
            "/data[id2]/events[id3]/data[id4]/items[id7]/value[id8]").defaultValue).typeName)
        assertTrue(element(flat, "/data[id2]/events[id3]/data[id4]/items[id7]").defaultValues.isEmpty())
        assertEquals("P14D", text(assertNotNull(element(flat, "/data[id2]/events[id3]/data[id4]/items[id11]/value[id12]").defaultValue)))

        // OPT
        assertEquals("Cigarettes", text(assertNotNull(text(template.opt))))
        assertEquals("70", (assertNotNull(element(template.opt, "$WEIGHT_VALUE_PATH[id10]").defaultValue).value["magnitude"] as JsonPrimitive).content)
    }

    @Test
    fun defaultValueOfWhatTheArchetypeDoesNotConstrain() {
        val template = compiledTemplate(BAD_PATH_TEMPLATE_ID, CompilationState.VALIDATE_FAILED)
        val errors = template.errors.statuses.values.flatten().map { it -> it.message }
        assertTrue(errors.any { it -> "VDFPA" in it && "/null_flavour" in it }, errors.joinToString("\n"))
    }

    @Test
    fun defaultValuesRoundTrip() {
        val template = compiledTemplate()
        val parent = template.specialisationParent!!
        val archetype = parent.safeDifferentialArchetype

        // ADL: written as _default blocks
        val adl = ArchetypeAdl2Serialiser().serialise(archetype)
        assertTrue("_default = (json) {" in adl, adl)
        assertTrue("/value/_default = (json) {" in adl, adl)
        assertTrue("\"_type\": \"DV_CODED_TEXT\"" in adl, adl)

        // DTO: the same default values once materialised
        val bytes = ArchetypeDtoSerialiser.serialise(archetype, AomForm.SRC, AomFormat.JSON)
        val archive = assertNotNull(ArchetypeDtoMaterialiser.materialise(bytes, AomFormat.JSON, { _ -> true }))
        val path = "/data[id2]/events[id3]/data[id4]/items[id7]"
        assertEquals(listOf("/value"), element(archive.archetype, path).defaultValues.keys.toList())
        assertEquals(element(archetype, path).defaultValues, element(archive.archetype, path).defaultValues)
        assertNull(archive.archetype.definition.defaultValue)
    }

    // ---- Implementation ----

    private fun compiledTemplate(id: String = TEMPLATE_ID, expected: CompilationState = CompilationState.VALIDATED): ArchLibTemplate {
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

    /** The complex object at [path] in [archetype]. */
    private fun element(archetype: Archetype, path: String): CComplexObject = assertIs<CComplexObject>(archetype.objectAtPath(path))

    /** The default value of the text of the tobacco product, in [archetype]. */
    private fun text(archetype: Archetype): CDefaultValue? =
        element(archetype, "/data[id2]/events[id3]/data[id4]/items[id5]/value[id6]").defaultValue

    /** The `value` of [defaultValue]. */
    private fun text(defaultValue: CDefaultValue): String = (defaultValue.value["value"] as JsonPrimitive).content

    private companion object {
        const val TEMPLATE_ID: String = "openEHR-EHR-OBSERVATION.t_default_values_test.v1.0.0"
        const val BAD_PATH_TEMPLATE_ID: String = "openEHR-EHR-OBSERVATION.t_default_values_bad_path.v1.0.0"
        const val WEIGHT_VALUE_PATH: String = "/data[id2]/events[id3]/data[id4]/items[id9]/value"
    }
}
