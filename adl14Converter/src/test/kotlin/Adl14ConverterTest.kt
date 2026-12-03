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
        val history = File(repo, Adl14RepositoryConverter.HISTORY_FILE)
        val historyLength = if (history.isFile) history.readText().length else 0
        val summary = converter.convert()
        val warnings = sortedMapOf<String, Int>()
        summary.warnings.values.flatten().forEach { it ->
            val key = it.text.replace(Regex("""[0-9]+"""), "N").take(80)
            warnings[key] = (warnings[key] ?: 0) + 1
        }
        warnings.forEach { (text, count) -> println("$count x $text") }
        summary.failures.forEach { (file, messages) -> println("$file: ${messages.take(3)}") }
        println(summary.statistics)
        // a log per conversion (archetypes, OET templates, .t.json templates), each starting with the
        // time, title and statistics; and a line of each in the history
        val time = """\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d"""
        listOf(Adl14RepositoryConverter.ARCHETYPE_LOG_FILE to summary.archetypes, Adl14RepositoryConverter.OET_LOG_FILE to summary.templates,
            Adl14RepositoryConverter.TJSON_LOG_FILE to summary.adJsonTemplates).forEach { (path, report) ->
            val log = File(repo, path).readText()
            assertTrue(Regex("""^$time ${Regex.escape(report.title)}: ${Regex.escape(report.statistics)}\n""").containsMatchIn(log), log.take(200))
        }
        val added = history.readText().substring(historyLength)
        assertEquals(3, added.lines().count { it -> Regex("""^$time .+: .+""").matches(it) }, added)
        // all the .t.json templates of karolinska-models converted, some with errors of their sources
        assertEquals(summary.adJsonTemplates.sourceFiles, summary.adJsonTemplates.converted, summary.adJsonTemplates.failures.toString())
        // the templates converted with errors are in the templates' log
        assertTrue(summary.templates.withErrors.isNotEmpty() && "---------- converted with errors ----------" in File(repo, Adl14RepositoryConverter.OET_LOG_FILE).readText())
        // 3 children whose parents are missing; reference_sequence.v1, whose root code is at0018;
        // person_name-individual_provider.v0 and report-clinical_investigation.v0,
        // report-post_mortem.v0, diverging from their parents; 2 templates whose root archetypes
        // are not found in any version (GECCO core, eReferral)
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

        // the removed (prohibited) nodes of an overlay (of medication_order) are in its flat form, but not in the OPT of its template
        (library.archetypeWithId("openEHR-EHR-COMPOSITION.t_eprescription_fhir.v1.0.0") as? ArchLibTemplate)?.let { template ->
            val overlay = template.overlays.first { it -> it.id.rmClass == "INSTRUCTION" }
            assertTrue(prohibitedObjects(overlay.safeFlatArchetype.definition) > 0, "no prohibited objects in the flat form of ${overlay.id.physicalId}")
            assertEquals(0, prohibitedObjects(template.opt.definition), "prohibited objects in the OPT of ${template.id.physicalId}")
        }

        // the .t.json templates: the version from the sem_ver; a template including another (by its name)
        // valid, with the included template in its OPT; AD's local lists as new codes with their texts,
        // a SNOMED list bound to its codes
        assertTrue(library.hasArchetypeWithId("openEHR-EHR-COMPOSITION.t_partogram_v1.v1.0.0-alpha.37"), "no t_partogram_v1 of version 1.0.0-alpha.37")
        (library.archetypeWithId("openEHR-EHR-COMPOSITION.t_allergies_hypersensitivities_v1.v1.0.0-alpha.8") as ArchLibTemplate).let { template ->
            assertEquals(CompilationState.VALIDATED, template.compilationState, template.errors.statuses.toString())
            val roots = mutableListOf<String>()
            CIterator(template.opt.definition).doAllOnEntry { node, _ -> if (node is org.splashform.aom2.model.constraint.CArchetypeRoot) roots.add(node.archetypeRef) }
            // it includes the template Care unit v2
            assertTrue(roots.any { it -> it.startsWith("openEHR-EHR-CLUSTER.t_care_unit_v2.v2") }, roots.toString())
        }
        val amniotomy = File(repo, "adl2/karolinska/templates/obstetrics/openEHR-EHR-ACTION.t_amniotomy.v1.0.0.adls").readText()
        listOf("Klart", "Svag mekoniumfärgad").forEach { it -> assertTrue("text = <\"$it\">" in amniotomy, "no term $it") }
        val conditions = File(repo, "adl2/karolinska/templates/common/openEHR-EHR-SECTION.t_conditions_and_treatments.v1.0.0-alpha.7.adls").readText()
        assertTrue("<http://snomed.info/id/41291007>" in conditions)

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
        const val EXPECTED_FAILURES: Int = 9

        /**
         * As found in karolinska-models (1310 artefacts, with the templates converted from .oet and
         * .t.json): the others have errors of their sources (e.g. individual_credentials, VACMCO;
         * generic_entry_obx, VDTE; templates replacing a parent's value set with codes not in it).
         */
        const val MIN_VALID: Int = 1256
    }

    private fun loadReferenceModels() {
        if (BmmEnv.bmmModels.isNotEmpty()) return
        val repository = requireNotNull(BmmEnv.registerRepository("openehr", File(System.getProperty("user.home"), "openEHR/openehr-bmm").absolutePath))
        repository.bmmCompiler.loadRepository()
    }
}
