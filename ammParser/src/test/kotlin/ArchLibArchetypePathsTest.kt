import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.aom2.common.AmmDefinitions
import org.splashform.aom2.model.constraint.CObject
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeLibrary.ArchLibArchetype
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The path features of [ArchLibArchetype] (`all_paths`, `data_value_paths`, `locatable_paths`,
 * `locatable_path_map`, `primitive_paths`, `interface_paths`, `locatable_descriptions`), on the
 * openEHR-CKM blood pressure archetype.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ArchLibArchetypePathsTest {

    private lateinit var ala: ArchLibArchetype

    @BeforeAll
    fun compile() {
        TestRepositories.registerCkm()
        val globalIndex = ArchetypeEnv.librariesGlobalIndex
        globalIndex.useLibrary(CKM_LIBRARY_KEY, false)
        val compiler = ArchetypeEnv.archetypeLibraryCompiler
        compiler.setupBuild(ArchetypeCompilerBuildArgs(fromScratch = false))
        compiler.buildAll()
        ala = globalIndex.currentLibrary.archetypeWithId(BLOOD_PRESSURE_ID)
        assertTrue(ala.isValid, "$BLOOD_PRESSURE_ID is not valid")
    }

    @Test
    fun allPaths() {
        listOf(true, false).forEach { it ->
            val paths = ala.allPaths(it)
            assertTrue(listOf("/", SYSTOLIC_PATH, SYSTOLIC_VALUE_PATH, "$SYSTOLIC_VALUE_PATH/magnitude").all { p -> p in paths }, "differential = $it")
            assertTrue(paths.none { p -> p.endsWith("[id9999]") }, "primitive object paths included")
        }
        // use_node proxies are paths of the differential form; the flat form has copies of their targets instead
        assertTrue(USE_NODE_PATH in ala.allPaths(true) && USE_NODE_PATH !in ala.allPaths(false))
        assertTrue("$USE_NODE_PARENT_PATH/data[id4]/items[id5]" in ala.allPaths(false))
    }

    @Test
    fun primitivePaths() {
        val paths = ala.primitivePaths(true)
        assertTrue("$SYSTOLIC_VALUE_PATH/magnitude" in paths && "$SYSTOLIC_VALUE_PATH/units" in paths)
        assertFalse(SYSTOLIC_PATH in paths || "$SYSTOLIC_PATH/value" in paths)
        assertTrue(ala.allPaths(true).containsAll(paths))
    }

    @Test
    fun locatableAndDataValuePaths() {
        val locatable = ala.locatablePaths(true)
        assertTrue("/" in locatable && SYSTOLIC_PATH in locatable)
        assertFalse(SYSTOLIC_VALUE_PATH in locatable)

        val dataValue = ala.dataValuePaths(true)
        assertTrue(SYSTOLIC_VALUE_PATH in dataValue)
        assertTrue(dataValue.none { it -> it in locatable }, "paths both LOCATABLE and DATA_VALUE")

        val pathMap = ala.locatablePathMap(true)
        assertEquals(locatable, pathMap.keys.toList())
        assertTrue(pathMap.values.all { it -> it is CObject })
    }

    @Test
    fun interfacePathsAndDescriptions() {
        val tags = ala.interfacePaths(true, LANGUAGE, "_")
        // an addressable segment's term text, or for one with no term (id4), its attribute name
        assertEquals("History_Any_event_data_Systolic", tags[SYSTOLIC_PATH])
        assertFalse("/" in tags, "root path included")
        assertTrue(ala.allPaths(true).containsAll(tags.keys))
        val tagCharacters = AmmDefinitions.ADL_TAG_REMOVE_CHARACTERS + AmmDefinitions.ADL_TAG_UNDERSCORE_CHARACTERS +
            AmmDefinitions.ADL_TAG_CHARACTER_REPLACEMENTS.keys.joinToString("")
        assertTrue(tags.values.none { it -> it.any { c -> c in tagCharacters } }, "untransformed tag characters")

        val descriptions = ala.locatableDescriptions(true, LANGUAGE, "/")
        assertEquals("History/Any event/data/Systolic", descriptions[SYSTOLIC_PATH])
        assertTrue(ala.locatablePaths(true).containsAll(descriptions.keys))
    }

    private companion object {
        const val CKM_LIBRARY_KEY: String = "openEHR-CKM"
        const val BLOOD_PRESSURE_ID: String = "openEHR-EHR-OBSERVATION.blood_pressure.v2.0.8"
        const val LANGUAGE: String = "en"
        const val SYSTOLIC_PATH: String = "/data[id2]/events[id7]/data[id4]/items[id5]"
        const val SYSTOLIC_VALUE_PATH: String = "$SYSTOLIC_PATH/value[id1061]"
        const val USE_NODE_PARENT_PATH: String = "/data[id2]/events[id1043]"
        const val USE_NODE_PATH: String = "$USE_NODE_PARENT_PATH/data[id1073]"
    }
}
