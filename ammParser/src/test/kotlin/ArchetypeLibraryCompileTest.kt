import org.splashform.adl2Common.ArchetypeEnv
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.ArchetypeLibraryCompiler
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchetypeLibrary
import org.splashform.grammarUtils.LogLevel
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Compiles the whole external `openEHR-CKM` archetype repository (hard-wired at
 * `~/openEHR/openEHR-CKM`, compiled from its `adl2-shredded` area) through
 * [org.splashform.archetypeCompiler.ArchetypeLibraryCompiler], as the AWB does on a compile
 * request, against the real `openehr-bmm` reference models.
 *
 * Flattening isn't converted yet, so specialised archetypes stop at
 * [CompilationState.READY_TO_VALIDATE] (see [ArchLibArchetype]'s class doc); this checks that
 * every other archetype reaches a terminal state, that no archetype hits an internal exception
 * ([CompilationState.INVALID]), and that a good proportion validate.
 */
class ArchetypeLibraryCompileTest {

    @BeforeEach
    fun loadLibrary() {
        TestRepositories.registerCkm()
        ArchetypeEnv.libraries.currentLibraryName = CKM_LIBRARY_KEY
        ArchetypeEnv.libraries.useCurrentLibrary(true)
    }

    @Test
    fun compilesCkmLibrary() {
        val library = ArchetypeEnv.libraries.currentLibrary
        val compiler = ArchetypeLibraryCompiler()
        compiler.setupBuild(ArchetypeCompilerBuildArgs(library, fromScratch = true))
        compiler.buildAll()

        val byState = archetypesByState(library)
        println("CKM compilation: " + byState.entries.joinToString { (state, aras) -> "${state.displayName}=${aras.size}" })

        // no internal (toolchain) exceptions
        val invalid = byState[CompilationState.INVALID].orEmpty()
        assertTrue(invalid.isEmpty(), "archetypes with internal compile exceptions: ${invalid.map { it -> it.id.physicalId }}")

        // every archetype either finished, or is a specialised one waiting for the flattener
        byState.forEach { (state, aras) ->
            aras.forEach { ara ->
                assertTrue(
                    state.isTerminal || ara.isSpecialised && state == CompilationState.READY_TO_VALIDATE,
                    "${ara.id.physicalId} stopped in non-terminal state ${state.displayName}"
                )
            }
        }

        val validCount = byState[CompilationState.VALIDATED].orEmpty().size
        val nonSpecialisedCount = library.archetypeCount - byState.values.flatten().count { it -> it.isSpecialised }
        assertTrue(validCount > nonSpecialisedCount / 2, "only $validCount of $nonSpecialisedCount non-specialised archetypes validated")
    }

    @Test
    fun specialisedArchetypesAreAttachedToTheirParents() {
        val library = ArchetypeEnv.libraries.currentLibrary
        val specialised = library.archetypeWithId(SPECIALISED_ARCHETYPE_ID)
        assertTrue(specialised.isSpecialised)
        val parent = assertNotNull(specialised.specialisationParent)
        assertEquals(SPECIALISED_ARCHETYPE_PARENT_ID, parent.id.physicalId)
    }

    @Test
    fun compileErrorsAreRetainedPerArchetype() {
        val library = ArchetypeEnv.libraries.currentLibrary
        val compiler = ArchetypeLibraryCompiler()
        compiler.setupBuild(ArchetypeCompilerBuildArgs(library, fromScratch = true))
        compiler.buildMatchingArtefacts(BLOOD_PRESSURE_ID_PATTERN)
        compiler.finaliseBuild()

        val bloodPressure = library.archetypeWithId(BLOOD_PRESSURE_ID)
        assertTrue(bloodPressure.compileAttempted)
        // whatever the outcome, a failed state must come with recorded errors
        if (bloodPressure.compilationState.isFailed) {
            assertTrue(bloodPressure.errors.hasStatuses(LogLevel.ERROR), "${bloodPressure.compilationState} without errors")
        }
    }

    @Test
    fun tupleConstraintsAreBuilt() {
        val library = ArchetypeEnv.libraries.currentLibrary
        val compiler = ArchetypeLibraryCompiler()
        compiler.setupBuild(ArchetypeCompilerBuildArgs(library, fromScratch = true))
        compiler.buildMatchingArtefacts(BODY_TEMPERATURE_ID_PATTERN)
        compiler.finaliseBuild()

        val bodyTemperature = library.archetypeWithId(BODY_TEMPERATURE_ID)
        assertEquals(CompilationState.VALIDATED, bodyTemperature.compilationState, bodyTemperature.errors.statuses.toString())
        val archetype = assertNotNull(bodyTemperature.differentialArchetype)

        // [magnitude, units, precision] matches {[{|0.0..<100.0|}, {"Cel"}, {1}], [{|30.0..<200.0|}, {"[degF]"}, {1}]}
        val tupleParent = archetype.tupleParentIndex.first()
        val attrTuple = tupleParent.attributeTuples.single()
        assertEquals("[magnitude, units, precision]", attrTuple.signature)
        assertEquals(2, attrTuple.tupleCount)
        attrTuple.members.forEach { ca ->
            assertTrue(tupleParent.hasAttribute(ca.rmAttributeName))
            assertEquals(2, ca.children.size)
            assertTrue(ca.isSecondOrderConstrained)
        }
        // each tuple's i-th member is the same object as a child of the tuple's i-th attribute
        attrTuple.tuples.forEachIndexed { row, primitiveTuple ->
            primitiveTuple.members.forEachIndexed { column, cpo -> assertTrue(attrTuple.member(column).children[row] === cpo) }
        }
    }

    private fun archetypesByState(library: ArchetypeLibrary): Map<CompilationState, List<ArchLibArchetype>> {
        val result = sortedMapOf<CompilationState, MutableList<ArchLibArchetype>>()
        library.doAllArchetypes { ara -> result.getOrPut(ara.compilationState) { mutableListOf() }.add(ara) }
        return result
    }

    companion object {
        private const val CKM_LIBRARY_KEY: String = "openEHR-CKM-mirror"

        private const val BODY_TEMPERATURE_ID: String = "openEHR-EHR-OBSERVATION.body_temperature.v2.1.3"
        private const val BODY_TEMPERATURE_ID_PATTERN: String = "openEHR-EHR-OBSERVATION\\.body_temperature\\.v2.*"

        private const val SPECIALISED_ARCHETYPE_ID: String = "openEHR-DEMOGRAPHIC-PERSON.person-patient.v0.0.1-alpha"
        private const val SPECIALISED_ARCHETYPE_PARENT_ID: String = "openEHR-DEMOGRAPHIC-PERSON.person.v0.0.1-alpha"

        private const val BLOOD_PRESSURE_ID: String = "openEHR-EHR-OBSERVATION.blood_pressure.v2.0.8"
        private const val BLOOD_PRESSURE_ID_PATTERN: String = "openEHR-EHR-OBSERVATION\\.blood_pressure\\.v2"
    }
}
