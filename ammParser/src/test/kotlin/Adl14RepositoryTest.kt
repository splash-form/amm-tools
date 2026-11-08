import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeCompiler.ExportForm
import org.splashform.archetypeCompiler.ExportSyntax
import org.splashform.archetypeRepository.ArchetypeRepositoryInterface
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Shreds the ADL 1.4-coded CKM-adl2 repository (`~/openEHR/CKM-adl2`) from scratch, converting its
 * codes (Task10), compiles it, and checks the converted codes: in the shredded form, and in a
 * round trip to differential ADL 2, which should differ from the source only in its codes.
 */
class Adl14RepositoryTest {

    @BeforeEach
    fun loadLibrary() {
        TestRepositories.registerCkmAdl2()
        ArchetypeEnv.librariesGlobalIndex.currentLibraryName = LIBRARY_KEY
        ArchetypeEnv.librariesGlobalIndex.useCurrentLibrary(true)
    }

    @Test
    fun convertsAndCompilesLibrary() {
        val shreddedDir = TestRepositories.shreddedDir(TestRepositories.ckmAdl2RepoPath)
        val definitions = shreddedDir.walkTopDown().filter { it -> it.name == "definition.cdl" }.toList()
        assertTrue(definitions.size >= MIN_SHREDDED, "only ${definitions.size} archetypes shredded")
        val unconverted = definitions.filter { it -> ROOT_CODE_REGEX.find(it.readText())?.groupValues?.get(1)?.startsWith("at") != false }
        assertTrue(unconverted.isEmpty(), "definitions without an id-coded root: ${unconverted.take(5)}")

        val library = ArchetypeEnv.librariesGlobalIndex.currentLibrary
        val compiler = ArchetypeEnv.archetypeLibraryCompiler
        compiler.setupBuild(ArchetypeCompilerBuildArgs(fromScratch = true))
        compiler.buildAll()
        var validCount = 0
        library.doAllArchetypes { ara -> if (ara.compilationState == CompilationState.VALIDATED) validCount++ }
        println("CKM-adl2: $validCount of ${library.archetypeCount} archetypes valid")
        assertTrue(validCount >= MIN_VALID, "only $validCount archetypes valid (minimum $MIN_VALID)")
    }

    @Test
    fun convertsCodesByUse() {
        // a code of a specialised archetype only used as a node id in its parent (CLUSTER[at0004])
        assertTrue("\"id5.1\"" in termDefinitions("cluster", "openEHR-EHR-CLUSTER.exam-ears/v1"))

        // a code used both as a node id (ISM_TRANSITION[at0010]) and a value (careflow_step)
        val action = "entry/action/openEHR-EHR-ACTION.physical_assistance/v0"
        assertTrue("\"id11\"" in termDefinitions(action) && "\"at10\"" in termDefinitions(action))
        val definition = File(archetypeDir(action), "model/definition.cdl").readText()
        assertTrue("ISM_TRANSITION[id11]" in definition)
        assertTrue("{[at10]}" in definition)

        // 9000-range node ids aren't incremented
        assertTrue("DV_CODED_TEXT[id9006]" in File(archetypeDir("entry/observation/openEHR-EHR-OBSERVATION.heartbeat/v0"), "model/definition.cdl").readText())
    }

    @Test
    fun roundTripsToDifferentialAdl2() {
        val repoPath = TestRepositories.ckmAdl2RepoPath
        val summary = ArchetypeEnv.repositoryInterfaces.export(repoPath.absolutePath, ExportForm.DIFFERENTIAL, ExportSyntax.ADL2,
            outputDirName = ArchetypeRepositoryInterface.GENERATED_DIFF_FILES_DIR)
        assertEquals(0, summary.failed, "export failures: $summary")

        val genDir = File(repoPath, ArchetypeRepositoryInterface.GENERATED_DIFF_FILES_DIR)
        val srcDir = File(repoPath, ArchetypeRepositoryInterface.LEGACY_FILES_DIR)
        val files = genDir.walkTopDown().filter { it -> it.isFile && it.extension == "adls" }.toList()
        assertTrue(files.size >= MIN_VALID, "only ${files.size} archetypes exported")

        // the codes of each definition are those of the source, converted
        val mismatches = files.mapNotNull { gen ->
            val src = File(srcDir, gen.relativeTo(genDir).path)
            val srcCodes = definitionCodes(src.readText())
            val genCodes = definitionCodes(gen.readText())
            val bad = if (srcCodes.size != genCodes.size) "code count ${srcCodes.size} != ${genCodes.size}"
                else srcCodes.zip(genCodes).firstOrNull { (s, g) -> g !in conversions(s) }?.let { (s, g) -> "$s -> $g" }
            bad?.let { it -> "${gen.name}: $it" }
        }
        assertTrue(mismatches.isEmpty(), "definitions not matching their source: ${mismatches.take(5)}")
    }

    // ---------------- Implementation ----------------

    private fun archetypeDir(relPath: String): File =
        File(TestRepositories.shreddedDir(TestRepositories.ckmAdl2RepoPath), "local/archetypes/$relPath")

    private fun termDefinitions(classDir: String, relPath: String): String = termDefinitions("$classDir/$relPath")

    private fun termDefinitions(relPath: String): String =
        File(archetypeDir(relPath), "terminology/term_definitions/en.json").readText()

    /** The codes in the definition section of the ADL text [text], in order, excluding comments and strings. */
    private fun definitionCodes(text: String): List<String> {
        val start = DEFINITION_HEADER_REGEX.find(text)?.range?.last ?: return emptyList()
        val end = NEXT_SECTION_HEADER_REGEX.find(text, start)?.range?.first ?: text.length
        return TOKEN_REGEX.findAll(text.substring(start, end)).map { it -> it.groupValues[1] }.filter { it -> it.isNotEmpty() }.toList()
    }

    /** The possible conversions of the source code [code]. */
    private fun conversions(code: String): Set<String> = when {
        Adl2TermCodeTools.isAdl14IdCode(code) ->
            setOf(Adl2TermCodeTools.adl14IdCodeToAdl2IdCode(code), Adl2TermCodeTools.adl14ValueCodeToAdl2ValueCode(code))
        Adl2TermCodeTools.isAdl14ValueCode(code) -> setOf(Adl2TermCodeTools.adl14ValueCodeToAdl2ValueCode(code))
        else -> setOf(code)
    }

    private companion object {
        const val LIBRARY_KEY: String = "openEHR-CKM-ADL2-test"

        /** Archetypes shredded, and valid, with the conversion by `bin/prune_archetypes.py --rewrite-codes`. */
        const val MIN_SHREDDED: Int = 1637
        const val MIN_VALID: Int = 1559

        val ROOT_CODE_REGEX: Regex = Regex("""^\s*[A-Z][A-Za-z0-9_<>]*\[((?:id|at)[0-9.]+)\]""")
        val DEFINITION_HEADER_REGEX: Regex = Regex("""^definition\s*$""", RegexOption.MULTILINE)
        val NEXT_SECTION_HEADER_REGEX: Regex =
            Regex("""^(rules|rm_overlay|terminology|annotations|component_terminologies)\s*$""", RegexOption.MULTILINE)
        val TOKEN_REGEX: Regex = Regex("""--[^\n]*|"(?:[^"\\]|\\.)*"|(?<![A-Za-z0-9_])((?:at|ac|id)[0-9]+(?:\.[0-9]+)*)(?![A-Za-z0-9_])""")
    }
}
