import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Test
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.ArchetypeLibraryCompiler
import org.splashform.archetypeReporting.ArchetypeReportSummary
import org.splashform.archetypeReporting.ReportOutput
import org.splashform.archetypeReporting.TerminologyArchetypeMapReport
import org.splashform.archetypeReporting.ReportFormats
import org.splashform.archetypeLibrary.ArchetypeLibraryInterface
import org.splashform.archetypeStatistics.ArchetypeLibraryStatsReporter
import org.splashform.archetypeStatistics.ArchetypeStatisticalDefinitions
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Archetype library reports and statistics (Task08), run over the openEHR-CKM and
 * splash-archetypes repositories: each report and statistics file is generated for each
 * library, is well-formed, and has the expected content.
 */
class ArchetypeReportingTest {

    // ---------------- Libraries ----------------

    @Test
    fun splashTemplateLibraryReports() {
        TestRepositories.registerTemplates()
        val repoPath = TestRepositories.templateRepoPath.absolutePath
        val summary = report(repoPath)

        // the template's suppliers, missing codes and statistics
        val templateLibDir = ArchetypeLibraryInterface.libraryReportsDir(repoPath)
        val tplMap = readCsv(File(templateLibDir, "Arch_id_to_tpl_id_map.csv"))
        assertEquals(listOf("arch_id", "tpl_id"), tplMap.first())
        val clinicalInfoRows = tplMap.drop(1).filter { it -> it[1] == CLINICAL_INFO_ID }
        assertTrue(clinicalInfoRows.isNotEmpty(), "no suppliers of $CLINICAL_INFO_ID")
        assertTrue(clinicalInfoRows.none { it -> it[0].contains(".t_clinical_info") }, "overlay ids reported: $clinicalInfoRows")

        val missingCodes = readJson(File(templateLibDir, "Template_missing_codes.json"))
        val clinicalInfoMissing = assertNotNull(missingCodes[CLINICAL_INFO_ID], "no missing codes report for $CLINICAL_INFO_ID").jsonObject
        assertTrue(clinicalInfoMissing.isNotEmpty())
        clinicalInfoMissing.values.forEach { it ->
            val archReport = it.jsonObject
            assertTrue(archReport.containsKey("archetype_id") && archReport.containsKey("missing_id_code_bindings") && archReport.containsKey("missing_value_sets"))
        }

        assertTrue(summary.archetypesProcessed > 0)
        println("SPLASH reports: $summary")
    }

    @Test
    fun ckmLibraryReports() {
        TestRepositories.registerCkm()
        val repoPath = TestRepositories.ckmRepoPath.absolutePath
        val started = System.currentTimeMillis() / 1000 * 1000 - 1000
        val summary = report(repoPath)
        val libDir = ArchetypeLibraryInterface.libraryReportsDir(repoPath)

        // id-coded nodes, including problem_diagnosis's root
        val elements = readCsv(File(libDir, "library_elements_report.csv"))
        assertEquals(listOf("arch_id", "id_code", "path", "use_ref", "description", "bindings"), elements.first())
        val problemRoot = elements.drop(1).firstOrNull { it -> it[0] == PROBLEM_DIAGNOSIS_ID && it[2] == "/" }
        assertNotNull(problemRoot, "no root row for $PROBLEM_DIAGNOSIS_ID")
        assertEquals("id1", problemRoot[1])
        assertTrue(elements.drop(1).none { it -> it[4].contains(ITEM_NOT_FOUND) }, "descriptions not found")

        // the map of each terminology contains exactly the rows of the elements report bound in it
        val mapFiles = bindingMapFiles(libDir).filter { it -> it.lastModified() >= started }
        assertTrue(mapFiles.size > 1, "terminology maps: $mapFiles")
        val mapped = mapFiles.flatMap { file ->
            val terminologyId = file.name.removeSuffix(TerminologyArchetypeMapReport.FILE_NAME_SUFFIX + ".csv")
            val rows = readCsv(file)
            assertEquals(listOf("code", "arch_id", "id_code", "path", "use_ref", "description"), rows.first())
            assertTrue(rows.drop(1).all { it -> it[0].isNotEmpty() })
            rows.drop(1).map { it -> listOf(terminologyId) + it.subList(0, 4) }
        }.toSet()
        val boundElements = elements.drop(1).flatMap { row ->
            row[5].split("; ").filter { it -> it.isNotEmpty() }.map { it ->
                listOf(it.substringBefore("::").replace(Regex("[^A-Za-z0-9._-]"), "_"), it.substringAfter("::"), row[0], row[1], row[2])
            }
        }.toSet()
        assertTrue(boundElements.isNotEmpty())
        assertTrue(mapped.containsAll(boundElements))

        // specialisation lineages
        val specGraph = readCsv(File(libDir, "Specialisation_graph.csv"))
        val library = ArchetypeEnv.libraries.library(TestRepositories.ckmLibraryKey)
        val specialised = specGraph.drop(1).filter { it -> it[1].isNotEmpty() }
        assertTrue(specialised.isNotEmpty())
        specialised.forEach { it ->
            val ala = library.archetypeWithId(it[0])
            assertEquals(ala.ancestors.joinToString(", ") { anc -> anc.id.physicalId }, it[1])
        }

        // value sets of problem_diagnosis
        val valueSets = readJson(File(libDir, "Value_sets_report.json"))
        assertEquals("Value_sets_report", valueSets.getValue("id").jsonPrimitive.content)
        val problemValueSets = assertNotNull(valueSets.getValue("items").jsonObject[PROBLEM_DIAGNOSIS_ID]).jsonObject
        val problemTerminology = library.archetypeWithId(PROBLEM_DIAGNOSIS_ID).safeDifferentialArchetyped.terminology
        assertEquals(problemTerminology.valueSetCodes, problemValueSets.getValue("items").jsonObject.keys)

        assertTrue(summary.archetypesProcessed > 0)
        println("CKM reports: $summary")
    }

    // ---------------- Statistics ----------------

    @Test
    fun ckmLibraryStatistics() {
        TestRepositories.registerCkm()
        val libraries = ArchetypeEnv.libraries
        libraries.useLibrary(TestRepositories.ckmLibraryKey, false)
        val compiler = ArchetypeLibraryCompiler()
        compiler.setupBuild(ArchetypeCompilerBuildArgs(libraries.currentLibrary, fromScratch = false))
        compiler.buildAll()
        val library = libraries.currentLibrary

        val report = ArchetypeLibraryStatsReporter.statsReport(library, TestRepositories.ckmLibraryKey)
        var validCount = 0
        var specialisedCount = 0
        library.doAllArchetypes { it ->
            if (it.isValid) validCount++
            if (it.isSpecialised) specialisedCount++
        }
        assertEquals(library.archetypeCount, report.compilationStatistics[ArchetypeStatisticalDefinitions.TOTAL_ARCHETYPE_COUNT])
        assertEquals(validCount, report.compilationStatistics[ArchetypeStatisticalDefinitions.VALID_ARCHETYPE_COUNT])
        assertEquals(specialisedCount, report.compilationStatistics[ArchetypeStatisticalDefinitions.SPECIALISED_ARCHETYPE_COUNT])
        assertTrue(report.compilationStatistics.getValue(ArchetypeStatisticalDefinitions.SUPPLIER_ARCHETYPE_COUNT) > 0)
        assertTrue(report.compilationStatistics.getValue(ArchetypeStatisticalDefinitions.CLIENT_ARCHETYPE_COUNT) > 0)

        // one model (the openEHR RM), whose metrics cover all valid archetypes
        val modelStats = report.modelsReports.values.single()
        val nodes = modelStats.modelStatistics.getValue(ArchetypeStatisticalDefinitions.OBJECT_NODE_COUNT)
        val archetypableNodes = modelStats.modelStatistics.getValue(ArchetypeStatisticalDefinitions.ARCHETYPABLE_NODE_COUNT)
        assertEquals(nodes.total / validCount, nodes.average)
        assertTrue(archetypableNodes.total in 1..nodes.total)
        assertTrue(nodes.minimum in 1..nodes.maximum)

        // the RM class breakdown, grouped by archetype parent class, data value class and primitive
        val locatableGroup = modelStats.rmClassGroups.getValue("LOCATABLE")
        assertTrue(locatableGroup.containsKey("OBSERVATION") && locatableGroup.getValue("OBSERVATION").isArchetypeRootClass)
        assertTrue(modelStats.rmClassGroups.getValue("DATA_VALUE").containsKey("DV_CODED_TEXT"))
        assertTrue(modelStats.rmClassGroups.getValue(ArchetypeStatisticalDefinitions.RM_PRIMITIVE_GROUP_KEY).isNotEmpty())
        // CODE_PHRASE, a builtin type of the openEHR RM, with the primitives
        assertTrue(modelStats.rmClassGroups.getValue(ArchetypeStatisticalDefinitions.RM_PRIMITIVE_GROUP_KEY).containsKey("CODE_PHRASE") &&
            !locatableGroup.containsKey("CODE_PHRASE"))

        // terminology bindings and the markdown form
        assertTrue(report.terminologyBindings.isNotEmpty())
        val markdown = ArchetypeLibraryStatsReporter.toMarkdown(report)
        assertTrue(markdown.contains("## Reference model ") && markdown.contains("### RM classes: LOCATABLE"))
    }

    // ---------------- Formats ----------------

    @Test
    fun csvFieldsQuotedAsPerRfc4180() {
        assertEquals("plain", ReportFormats.csvField("plain"))
        assertEquals("\"a, b\"", ReportFormats.csvField("a, b"))
        assertEquals("\"say \"\"hi\"\"\"", ReportFormats.csvField("say \"hi\""))
        val csv = ReportFormats.toCsv(listOf("x", "y"), listOf(listOf("1", "a,\nb")))
        assertEquals(listOf(listOf("x", "y"), listOf("1", "a,\nb")), parseCsv(csv))
    }

    @Test
    fun terminologyMapFilesAreNamedByTerminologyId() {
        val report = TerminologyArchetypeMapReport()
        assertEquals("SNOMED-CT-archetype_id_map.csv", report.fileName("SNOMED-CT"))
        assertEquals("ICD_10-archetype_id_map.csv", report.fileName("ICD 10"))
        assertTrue(ReportOutput.TERMINOLOGY_BINDINGS.isOutputFile("LOINC-archetype_id_map.csv"))
        assertFalse(ReportOutput.TERMINOLOGY_BINDINGS.isOutputFile("library_elements_report.csv"))
        assertTrue(ReportOutput.STATS_MARKDOWN.isOutputFile("library-statistics.md"))
        assertFalse(ReportOutput.STATS_MARKDOWN.isOutputFile("library-statistics.json"))
        assertEquals("<terminology_id>-archetype_id_map.csv", ReportOutput.TERMINOLOGY_BINDINGS.fileName)
    }

    @Test
    fun onlyTheReportsChosenAreWritten() {
        TestRepositories.registerTemplates()
        val repoPath = TestRepositories.templateRepoPath.absolutePath
        val reportsDir = ArchetypeLibraryInterface.libraryReportsDir(repoPath)
        val libraryInterface = ArchetypeEnv.libraries.itemAtPath(repoPath)
        libraryInterface.report()
        val earlier = reportsDir.listFiles()?.associate { it -> it.name to it.lastModified() } ?: emptyMap()
        val elements = File(reportsDir, "library_elements_report.csv")
        val valueSets = File(reportsDir, "Value_sets_report.json")
        elements.setLastModified(0)
        valueSets.setLastModified(0)

        val summary = libraryInterface.report(setOf(ReportOutput.VALUE_SETS, ReportOutput.STATS_MARKDOWN))
        assertEquals(2, summary.filesWritten)
        assertEquals(earlier.keys, reportsDir.listFiles()?.map { it -> it.name }?.toSet(), "files in $reportsDir")
        assertEquals(0, elements.lastModified(), "report not chosen was written")
        assertTrue(valueSets.lastModified() > 0, "report chosen not written")
    }

    // ---------------- Implementation ----------------

    /**
     * Report on the library at [repoPath], and check that every report and statistics file is
     * there and well-formed (other files may be there, e.g. of reports since renamed).
     */
    private fun report(repoPath: String): ArchetypeReportSummary {
        // file times are to the second, or coarser
        val started = System.currentTimeMillis() / 1000 * 1000 - 1000
        val summary = ArchetypeEnv.libraries.itemAtPath(repoPath).report()
        assertEquals(0, summary.failed, summary.toString())
        val reportsDir = ArchetypeLibraryInterface.libraryReportsDir(repoPath)
        val expected = REPORT_FILES + listOf(ArchetypeLibraryStatsReporter.FILE_BASE_NAME + ".json", ArchetypeLibraryStatsReporter.FILE_BASE_NAME + ".md")
        val mapFiles = bindingMapFiles(reportsDir).filter { it -> it.lastModified() >= started }
        val written = reportsDir.listFiles()?.filter { it -> it.lastModified() >= started }?.map { it -> it.name }?.toSet() ?: emptySet()
        assertEquals(expected.toSet() + mapFiles.map { it -> it.name }, written, "files written in $reportsDir")
        assertEquals(expected.size + mapFiles.size, summary.filesWritten)
        reportsDir.listFiles()?.filter { it -> it.name in written }?.forEach { file ->
            when (file.extension) {
                "csv" -> {
                    val rows = readCsv(file)
                    assertTrue(rows.all { it -> it.size == rows.first().size }, "ragged rows in $file")
                }
                "json" -> readJson(file)
            }
        }
        return summary
    }

    /** The files of the terminology maps in [reportsDir]. */
    private fun bindingMapFiles(reportsDir: File): List<File> =
        reportsDir.listFiles()?.filter { it -> ReportOutput.TERMINOLOGY_BINDINGS.isOutputFile(it.name) } ?: emptyList()

    private fun readJson(file: File): JsonObject = Json.parseToJsonElement(file.readText()).jsonObject

    private fun readCsv(file: File): List<List<String>> = parseCsv(file.readText())

    /** Minimal RFC 4180 parser. */
    private fun parseCsv(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                inQuotes && c == '"' && i + 1 < text.length && text[i + 1] == '"' -> {
                    field.append('"')
                    i++
                }
                c == '"' -> inQuotes = !inQuotes
                inQuotes -> field.append(c)
                c == ',' -> {
                    row.add(field.toString())
                    field.clear()
                }
                c == '\r' -> {}
                c == '\n' -> {
                    row.add(field.toString())
                    field.clear()
                    rows.add(row)
                    row = mutableListOf()
                }
                else -> field.append(c)
            }
            i++
        }
        return rows
    }

    companion object {
        private const val PROBLEM_DIAGNOSIS_ID: String = "openEHR-EHR-EVALUATION.problem_diagnosis.v1.1.1"
        private const val CLINICAL_INFO_ID: String = "openEHR-EHR-COMPOSITION.t_clinical_info_ds_sf.v1.0.0"
        private const val ITEM_NOT_FOUND: String = "(ITEM NOT FOUND)"

        private val REPORT_FILES: List<String> = listOf(
            "library_elements_report.csv",
            "Arch_id_to_tpl_id_map.csv",
            "Value_sets_report.json",
            "Specialisation_graph.csv",
            "Template_missing_codes.json"
        )
    }
}
