import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestMethodOrder
import org.splashform.adl14Converter.Adl14RepositoryConverter
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.bmmCompiler.BmmEnv
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.ArchetypeLibraryCompiler
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.archetypeLibrary.ArchetypeLibraryInterface
import org.splashform.grammarUtils.LogLevel
import org.splashform.terminology.TerminologyEnv
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CIterator
import org.splashform.aom2.model.constraint.CObject

/**
 * Converts the non-specialised ADL 1.4 archetypes of the Karolinska test repository (`adl14/`)
 * to legacy ADL 2 (`adl2/`), and compiles the result.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class Adl14ConverterTest {

    @Test
    @Order(1)
    fun convertsRepository() {
        val repo = File(Adl14TestRepositories.karolinskaRepoPath)
        val converter = Adl14RepositoryConverter(repo, TerminologyEnv.availableAccess)
        assumeTrue(converter.isValid, "no repository $repo")
        loadReferenceModels()
        val log = File(repo, Adl14RepositoryConverter.LOG_FILE)
        val logLength = if (log.isFile) log.readText().length else 0
        val summary = converter.convert()
        val warnings = sortedMapOf<String, Int>()
        summary.warnings.values.flatten().forEach { it ->
            val key = it.text.replace(Regex("""[0-9]+"""), "N").take(80)
            warnings[key] = (warnings[key] ?: 0) + 1
        }
        warnings.forEach { (text, count) -> println("$count x $text") }
        summary.failures.forEach { (file, messages) -> println("$file: ${messages.take(3)}") }
        println(summary.statistics)
        // the conversion's entry is appended to the log, starting with the time and statistics
        val entry = log.readText().substring(logLength).trimStart()
        assertTrue(Regex("""^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d ADL 1.4 conversion: ${Regex.escape(summary.statistics)}\n""").containsMatchIn(entry), entry.take(200))
        // 3 children whose parents are missing; reference_sequence.v1, whose root code is at0018;
        // person_name-individual_provider.v0, diverging from its parent; 2 templates whose root
        // archetypes are not found in any version (GECCO core, eReferral)
        assertTrue(summary.failures.size <= EXPECTED_FAILURES, "${summary.failures.size} archetypes not converted")
    }

    /** Compiles the library converted by [convertsRepository] (ADL 1.4-coded, so its codes are converted when shredded). */
    @Test
    @Order(2)
    fun compilesConvertedRepository() {
        val repo = File(Adl14TestRepositories.karolinskaRepoPath)
        assumeTrue(File(repo, "adl2").isDirectory, "no converted repository $repo")
        loadReferenceModels()
        ArchetypeLibraryInterface.libraryShreddedDir(repo.absolutePath).deleteRecursively()
        val libraries = ArchetypeEnv.libraries
        if (!libraries.hasPath(repo.absolutePath))
            libraries.extend(repo.absolutePath)
        val key = libraries.itemAtPath(repo.absolutePath).key
        libraries.useLibrary(key, true)
        val library = libraries.currentLibrary
        val compiler = ArchetypeLibraryCompiler()
        compiler.setupBuild(ArchetypeCompilerBuildArgs(library, fromScratch = true))
        compiler.buildAll()

        var validCount = 0
        val errorCounts = sortedMapOf<String, Int>()
        val examples = linkedMapOf<String, String>()
        library.doAllArchetypes { ara ->
            if (ara.compilationState == CompilationState.VALIDATED) validCount++
            ara.errors.statuses.values.flatten().filter { it -> it.level != LogLevel.WARN }.forEach { status ->
                val key = status.message.replace(Regex("""[0-9]+"""), "N").take(100)
                errorCounts[key] = (errorCounts[key] ?: 0) + 1
                examples.putIfAbsent(key, "${ara.id.physicalId}: ${status.message.take(300)}")
            }
        }
        errorCounts.entries.sortedByDescending { it -> it.value }.forEach { (key, count) -> println("$count x ${examples[key]}") }
        // the operational templates of the valid templates, with the rm_overlay settings of the template merged in
        var opts = 0
        var optsWithRmOverlay = 0
        val optFailures = mutableListOf<String>()
        library.doAllArchetypes { ara ->
            if (ara is ArchLibTemplate && ara.compilationState == CompilationState.VALIDATED) {
                try {
                    val opt = ara.opt
                    opts++
                    if (opt.rmOverlay?.isEmpty == false) optsWithRmOverlay++
                } catch (e: Exception) {
                    optFailures.add("${ara.id.physicalId}: ${e::class.simpleName}: ${e.message}")
                }
            }
        }
        optFailures.take(10).forEach { it -> println("OPT not generated: $it") }
        val templateStates = sortedMapOf<String, Int>()
        library.doAllArchetypes { ara -> if (ara is ArchLibTemplate) templateStates.merge(ara.compilationState.displayName, 1, Int::plus) }
        println("template states: $templateStates")
        val templateErrors = sortedMapOf<String, Int>()
        library.doAllArchetypes { ara ->
            if (ara is ArchLibTemplate && ara.compilationState != CompilationState.VALIDATED)
                ara.errors.statuses.values.flatten().filter { it -> it.level != LogLevel.WARN }.forEach { st ->
                    templateErrors.merge(st.message.replace(Regex("""[0-9]+"""), "N").take(160), 1, Int::plus)
                }
        }
        templateErrors.entries.sortedByDescending { it -> it.value }.take(15).forEach { (m, n) -> println("TEMPLATE ERROR $n x $m") }
        println("$opts OPTs generated ($optsWithRmOverlay with rm_overlay), ${optFailures.size} failed")
        assertTrue(optFailures.isEmpty(), "${optFailures.size} OPTs not generated")

        // the removed (prohibited) nodes of an overlay are in its flat form, but not in the OPT of its template
        library.archetypeWithId("openEHR-EHR-INSTRUCTION.t_eprescription_fhir-1.v1.0.0")?.let { overlay ->
            val flat = overlay.safeFlatArchetype
            assertTrue(prohibitedObjects(flat.definition) > 0, "no prohibited objects in the flat form of ${overlay.id.physicalId}")
        }
        (library.archetypeWithId("openEHR-EHR-COMPOSITION.t_eprescription_fhir.v1.0.0") as? ArchLibTemplate)?.let { template ->
            assertEquals(0, prohibitedObjects(template.opt.definition), "prohibited objects in the OPT of ${template.id.physicalId}")
        }

        val libraryIds = mutableSetOf<String>()
        library.doAllArchetypes { ara -> libraryIds.add(ara.id.physicalId) }
        val fileIds = File(repo, "adl2").walkTopDown().filter { it -> it.extension == "adls" }.map { it -> it.nameWithoutExtension }.toSet()
        (fileIds - libraryIds).forEach { it -> println("not in the library: $it") }
        println("Karolinska: $validCount of ${library.archetypeCount} archetypes valid")
        assertTrue(validCount >= MIN_VALID, "only $validCount archetypes valid (minimum $MIN_VALID)")
    }

    private fun prohibitedObjects(root: CComplexObject): Int {
        var count = 0
        CIterator(root).doAllOnEntry { node, _ -> if (node is CObject && node.isProhibited) count++ }
        return count
    }

    private companion object {
        const val EXPECTED_FAILURES: Int = 7

        /** All but individual_credentials (VACMCO) and composition_metadata_tc (VDTE), errors of their sources. */
        const val MIN_VALID: Int = 687
    }

    private fun loadReferenceModels() {
        if (BmmEnv.bmmModels.isNotEmpty()) return
        val repository = requireNotNull(BmmEnv.registerRepository("openehr", File(System.getProperty("user.home"), "openEHR/openehr-bmm").absolutePath))
        repository.bmmCompiler.loadRepository()
    }
}
