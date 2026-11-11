import org.splashform.adl2Common.ArchetypeEnv
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.splashform.aom2.model.archetype.Archetype
import org.splashform.aom2.model.constraint.CComplexObjectProxy
import org.splashform.aom2.model.constraint.CIterator
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.constraint.SpecialisationStatus
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.ArchetypeLibraryCompiler
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeLibrary.ArchLibArchetype
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

/**
 * Flattening ([amm2Flattener.ArchetypeFlattener], driven by
 * [ArchLibArchetype]'s `validateFlat`), on real CKM archetypes from the external `openEHR-CKM`
 * repository.
 */
class ArchetypeFlattenerTest {

    @BeforeEach
    fun loadLibrary() {
        TestRepositories.registerCkm()
        ArchetypeEnv.libraries.currentLibraryName = CKM_LIBRARY_KEY
        ArchetypeEnv.libraries.useCurrentLibrary(true)
    }

    @Test
    fun flatOfNonSpecialisedArchetypeIsIndependentCopy() {
        val ara = compile(PARENT_ID)
        assertEquals(CompilationState.VALIDATED, ara.compilationState, ara.errors.statuses.toString())
        val diff = ara.safeDifferentialArchetype
        val flat = ara.safeFlatArchetype

        assertTrue(flat.isFlat && flat.isGenerated && flat.isValid)
        assertTrue(diff.isDifferential)
        assertNotSame(diff.definition, flat.definition)
        assertNotSame(diff.terminology, flat.terminology)
        assertEquals(objectPaths(diff), objectPaths(flat))
        assertEquals(diff.terminology.termCodes, flat.terminology.termCodes)
    }

    @Test
    fun specialisedArchetypeIsFlattenedOntoParent() {
        val ara = compile(CHILD_ID)
        assertEquals(CompilationState.VALIDATED, ara.compilationState, ara.errors.statuses.toString())
        val flat = ara.safeFlatArchetype
        val flatParent = ara.ancestors.first().safeFlatArchetype

        // identification comes from the child
        assertTrue(flat.isFlat && flat.isValid)
        assertEquals(CHILD_ID, flat.archetypeId.physicalId)
        assertEquals("id1.1", flat.conceptId)
        assertEquals(PARENT_REF, flat.parentArchetypeId)

        // all parent paths are inherited
        assertTrue(objectPaths(flatParent).all { it -> flat.hasPath(it) }, (objectPaths(flatParent) - objectPaths(flat).toSet()).toString())

        // new nodes are placed by their sibling order markers: id0.1 'after [id6]' (with
        // id0.2 - id0.8 following it), id0.9 'before [id11]', and id0.10 'before [id10]'
        val items = flat.attributeAtPath(ITEMS_PATH).children.map { it -> it.nodeId }
        assertEquals(listOf("id5", "id6") + (1..9).map { it -> "id0.$it" } + listOf("id11", "id0.10", "id10"), items)
        assertEquals(SpecialisationStatus.ADDED, flat.objectAtPath("$ITEMS_PATH[id0.1]").specialisationStatus)
        assertEquals(SpecialisationStatus.INHERITED, flat.objectAtPath("$ITEMS_PATH[id11]").specialisationStatus)

        // the differential-path redefinition replaces the value set constraint, and the value set
        val code = flat.attributeAtPath("$ITEMS_PATH[id5]/value[id27]/defining_code").firstChild() as CTerminologyCode
        assertEquals("ac1.1", code.constraint)
        assertEquals(listOf("at26", "at27"), code.valueSetTerms)
        assertTrue(flat.terminology.hasValueSet("ac1.1"))
        assertFalse(flat.terminology.hasValueSet("ac1"))

        // the terminology has the child's codes as well as the parent's
        assertTrue(flat.terminology.hasCode("id0.1") && flat.terminology.hasCode("id5") && flat.terminology.hasCode("id1.1"))

        // the flat parent is unchanged
        assertEquals("id1", flatParent.conceptId)
        assertEquals(listOf("id5", "id6", "id11", "id10"), flatParent.attributeAtPath(ITEMS_PATH).children.map { it -> it.nodeId })
    }

    /**
     * For every specialised archetype in the library that validates: every (non-prohibited,
     * non-proxy, non-primitive) object node path of its differential is found in its flat form,
     * and all of its terminology codes are in the flat terminology.
     */
    @Test
    fun flatsOfSpecialisedArchetypesContainTheirDifferentials() {
        val compiler = ArchetypeLibraryCompiler()
        compiler.setupBuild(ArchetypeCompilerBuildArgs(ArchetypeEnv.libraries.currentLibrary, fromScratch = true))
        compiler.buildAll()

        val specialised = mutableListOf<ArchLibArchetype>()
        ArchetypeEnv.libraries.currentLibrary.doAllArchetypes { ara ->
            if (ara.isSpecialised && ara.compilationState == CompilationState.VALIDATED) specialised.add(ara)
        }
        assertTrue(specialised.size >= MIN_VALIDATED_SPECIALISED, "only ${specialised.size} specialised archetypes validated")

        val problems = specialised.flatMap { ara ->
            val diff = ara.safeDifferentialArchetype
            val flat = ara.safeFlatArchetype
            objectPaths(diff).filter { it -> !flat.hasPath(it) }.map { it -> "${ara.id.physicalId}: path $it not in flat" } +
                diff.terminology.termCodes.filter { it -> !flat.terminology.hasCode(it) }.map { it -> "${ara.id.physicalId}: code $it not in flat" }
        }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    private fun compile(archetypeId: String): ArchLibArchetype {
        val compiler = ArchetypeLibraryCompiler()
        compiler.setupBuild(ArchetypeCompilerBuildArgs(ArchetypeEnv.libraries.currentLibrary, fromScratch = true))
        compiler.buildMatchingArtefacts(Regex.escape(archetypeId))
        compiler.finaliseBuild()
        return ArchetypeEnv.libraries.currentLibrary.archetypeWithId(archetypeId)
    }

    /** Paths of the object nodes of [archetype], other than primitive, prohibited and proxy nodes (and those under them). */
    private fun objectPaths(archetype: Archetype): List<String> {
        val result = mutableListOf<String>()
        CIterator(archetype.definition).doUntilSurface(
            { node, _ -> if (node is CObject) result.add(node.path) },
            { node -> !(node is CPrimitiveObject || node is CComplexObjectProxy || node.isProhibited) }
        )
        return result
    }

    companion object {
        private const val CKM_LIBRARY_KEY: String = "openEHR-CKM-mirror"

        private const val PARENT_ID: String = "openEHR-EHR-OBSERVATION.fetal_heart.v0.0.1-alpha"
        private const val PARENT_REF: String = "openEHR-EHR-OBSERVATION.fetal_heart.v0"
        private const val CHILD_ID: String = "openEHR-EHR-OBSERVATION.fetal_heart-monitoring.v0.0.1-alpha"
        private const val ITEMS_PATH: String = "/data[id2]/events[id3]/data[id4]/items"

        /** Minimum number of specialised CKM archetypes expected to validate. */
        private const val MIN_VALIDATED_SPECIALISED: Int = 20
    }
}
