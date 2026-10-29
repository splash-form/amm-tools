import archetypeLibrary.ArchetypeEnv
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.splashform.amm2Materializer.MATERIALIZER_JSON
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeLibrary.ArchLibArchetype
import java.io.File
import kotlin.test.assertTrue

/**
 * Compiles the whole SPLASH regression test archetype library (the external `splash-archetypes`
 * repository, hard-wired at `~/Splash/splashlang/splash-archetypes`), whose archetypes constrain
 * the `test` component of the openEHR BMM, and compares each archetype's result with its
 * expected result: the `regression` tag in `other_details` of its `description/description.json`,
 * which is either `PASS` or the code of the (first) error it is expected to produce.
 *
 * The expected codes come from the Eiffel ADL Workbench, and won't all line up with this
 * compiler (some checks are made at different points, some aren't converted yet, and
 * specialised archetypes can't be validated until the flattener is converted), so this reports
 * every mismatch, and asserts only that there are no internal compile exceptions and that a
 * minimum number of archetypes behave as expected (a ratchet, to be raised as the compiler
 * catches up).
 */
class SplashRegressionTest {

    @BeforeEach
    fun loadLibrary() {
        TestRepositories.registerSplash()
        val repositoryInterface = ArchetypeEnv.repositoryInterfaces.item(TestRepositories.splashRepoPath.absolutePath)
        ArchetypeEnv.libraries.currentLibraryName = repositoryInterface.libraryInterfaces.keys.first()
        ArchetypeEnv.libraries.useCurrentLibrary(true)
    }

    @Test
    fun compilesSplashLibraryAsExpected() {
        val library = ArchetypeEnv.libraries.currentLibrary
        val compiler = ArchetypeEnv.archetypeLibraryCompiler
        compiler.setupBuild(ArchetypeCompilerBuildArgs(fromScratch = true))
        compiler.buildAll()

        val expectedResults = readRegressionTags(TestRepositories.shreddedDir(TestRepositories.splashRepoPath))
        val outcomes = mutableListOf<Outcome>()
        library.doAllArchetypes { ara -> outcomes.add(Outcome(ara, expectedResults[ara.id.physicalId])) }

        printReport(outcomes)

        // no internal (toolchain) exceptions
        val invalid = outcomes.filter { it -> it.ara.compilationState == CompilationState.INVALID }
        assertTrue(invalid.isEmpty(), "archetypes with internal compile exceptions: ${invalid.map { it -> it.ara.id.physicalId }}")

        val asExpected = outcomes.count { it -> it.kind == OutcomeKind.PASSED_AS_EXPECTED || it.kind == OutcomeKind.FAILED_AS_EXPECTED }
        assertTrue(asExpected >= MIN_AS_EXPECTED, "only $asExpected archetypes compiled as expected (minimum $MIN_AS_EXPECTED)")
    }

    // ---------------- Outcomes ----------------

    private enum class OutcomeKind(val description: String) {
        PASSED_AS_EXPECTED("passed, as expected"),
        FAILED_AS_EXPECTED("failed with the expected error"),
        AWAITING_FLATTENER("specialised, not validated yet (flattener not converted)"),
        FAILED_DIFFERENTLY("failed as expected, but without the expected error"),
        UNEXPECTED_PASS("passed, but expected to fail"),
        UNEXPECTED_FAILURE("failed, but expected to pass"),
        NO_REGRESSION_TAG("no regression tag")
    }

    private class Outcome(ara: ArchLibArchetype, expected: String?) {
        val ara: ArchLibArchetype = ara

        /** Expected result: [PASS], or an error code. */
        val expected: String? = expected

        /** Codes of the errors (not warnings) recorded for [ara]. */
        val errorCodes: Set<String> = ara.errors.statuses.values.flatten()
            .filter { it -> !it.isWarning }
            .mapNotNull { it -> MESSAGE_CODE.find(it.message)?.groupValues?.get(1) }
            .toSet()

        val kind: OutcomeKind
            get() {
                val state = ara.compilationState
                return when {
                    expected == null -> OutcomeKind.NO_REGRESSION_TAG
                    state == CompilationState.READY_TO_VALIDATE && ara.isSpecialised -> OutcomeKind.AWAITING_FLATTENER
                    expected == PASS && state == CompilationState.VALIDATED -> OutcomeKind.PASSED_AS_EXPECTED
                    expected == PASS -> OutcomeKind.UNEXPECTED_FAILURE
                    state == CompilationState.VALIDATED -> OutcomeKind.UNEXPECTED_PASS
                    expected in errorCodes || expected == FAIL -> OutcomeKind.FAILED_AS_EXPECTED
                    else -> OutcomeKind.FAILED_DIFFERENTLY
                }
            }
    }

    private fun printReport(outcomes: List<Outcome>) {
        val byKind = outcomes.groupBy { it -> it.kind }.toSortedMap()
        println("\n================== SPLASH regression: ${outcomes.size} archetypes ==================")
        byKind.forEach { (kind, kindOutcomes) -> println("  %-60s %4d".format(kind.description, kindOutcomes.size)) }
        listOf(OutcomeKind.UNEXPECTED_FAILURE, OutcomeKind.UNEXPECTED_PASS, OutcomeKind.FAILED_DIFFERENTLY, OutcomeKind.NO_REGRESSION_TAG).forEach { kind ->
            val kindOutcomes = byKind[kind].orEmpty()
            if (kindOutcomes.isNotEmpty()) {
                println("\n---------- ${kind.description} ----------")
                kindOutcomes.sortedBy { it -> it.ara.id.physicalId }.forEach { outcome ->
                    println("  %-75s expected %-8s got %s %s".format(
                        outcome.ara.id.physicalId, outcome.expected ?: "-", outcome.ara.compilationState.displayName,
                        outcome.errorCodes.sorted().takeIf { it -> it.isNotEmpty() } ?: ""
                    ))
                }
            }
        }
    }

    /** Regression tags of the shredded archetypes under [shreddedDir], keyed by archetype id. */
    private fun readRegressionTags(shreddedDir: File): Map<String, String> =
        shreddedDir.walkTopDown()
            .filter { it -> it.isFile && it.name == ID_FILE }
            .mapNotNull { idFile ->
                val descriptionFile = File(idFile.parentFile, DESCRIPTION_FILE)
                val tag = runCatching {
                    MATERIALIZER_JSON.parseToJsonElement(descriptionFile.readText()).jsonObject[OTHER_DETAILS_KEY]
                        ?.jsonObject?.get(REGRESSION_KEY)?.jsonPrimitive?.content
                }.getOrNull()
                tag?.let { it -> idFile.readText().trim() to it }
            }
            .toMap()

    companion object {
        private const val PASS: String = "PASS"
        private const val FAIL: String = "FAIL"

        private const val ID_FILE: String = "id"
        private const val DESCRIPTION_FILE: String = "description/description.json"
        private const val OTHER_DETAILS_KEY: String = "other_details"
        private const val REGRESSION_KEY: String = "regression"

        /** The code that [org.splashform.archetypeCompiler.AdlMessages.message] appends to each message, e.g. ` [VCARM]`. */
        private val MESSAGE_CODE: Regex = Regex("""\[(\w+)]$""")

        /** Minimum number of archetypes that must compile as expected; raise as the compiler catches up. */
        private const val MIN_AS_EXPECTED: Int = 120
    }
}
