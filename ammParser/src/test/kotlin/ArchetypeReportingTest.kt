import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Test
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeReporting.ArchetypeReportSummary
import org.splashform.archetypeReporting.BindingTerminology
import org.splashform.archetypeReporting.ReportFormats
import org.splashform.archetypeRepository.ArchetypeRepositoryInterface
import org.splashform.archetypeStatistics.ArchetypeLibraryStatsReporter
import org.splashform.archetypeStatistics.ArchetypeStatisticalDefinitions
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Archetype library reports and statistics (Task08), run over the openEHR-CKM and
 * splash-archetypes repositories: each report and statistics file is generated for each
 * library, is well-formed, and has the expected content.
 */
class ArchetypeReportingTest {

    // ---------------- Repositories ----------------

    @Test
    fun splashRepositoryReports() {
        TestRepositories.registerSplash()
        val repoPath = TestRepositories.splashRepoPath.absolutePath
        val summary = report(repoPath)
        val reportsDir = ArchetypeRepositoryInterface.repositoryReportsDir(repoPath)

        // the template library: the template's suppliers, missing codes and statistics
        val templateLibKey = libraryKeys(repoPath).first { it -> it.endsWith(TEMPLATE_LIBRARY_SUFFIX) }
        val templateLibDir = File(reportsDir, templateLibKey)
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
    fun ckmRepositoryReports() {
        TestRepositories.registerCkm()
        val repoPath = TestRepositories.ckmRepoPath.absolutePath
        val summary = report(repoPath)
        val libDir = File(ArchetypeRepositoryInterface.repositoryReportsDir(repoPath), CKM_LIBRARY_KEY)

        // id-coded nodes, including problem_diagnosis's root
        val elements = readCsv(File(libDir, "library_elements_report.csv"))
        assertEquals(listOf("arch_id", "id_code", "path", "use_ref", "description", "snomed_code"), elements.first())
        val problemRoot = elements.drop(1).firstOrNull { it -> it[0] == PROBLEM_DIAGNOSIS_ID && it[2] == "/" }
        assertNotNull(problemRoot, "no root row for $PROBLEM_DIAGNOSIS_ID")
        assertEquals("id1", problemRoot[1])
        assertTrue(elements.drop(1).none { it -> it[4].contains(ITEM_NOT_FOUND) }, "descriptions not found")

        // the SNOMED CT map contains exactly the bound rows of the elements report, among others
        val snomedMap = readCsv(File(libDir, "Snomed_archetype_id_map.csv"))
        assertEquals(listOf("snomed_code", "arch_id", "id_code", "path", "use_ref", "description"), snomedMap.first())
        assertTrue(snomedMap.drop(1).all { it -> it[0].isNotEmpty() })
        val boundElements = elements.drop(1).filter { it -> it[5].isNotEmpty() }.map { it -> listOf(it[5], it[0], it[1], it[2]) }.toSet()
        assertTrue(snomedMap.drop(1).map { it -> it.subList(0, 4) }.toSet().containsAll(boundElements))

        // specialisation lineages
        val specGraph = readCsv(File(libDir, "Specialisation_graph.csv"))
        val library = ArchetypeEnv.librariesGlobalIndex.libraries.getValue(CKM_LIBRARY_KEY)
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
        val problemTerminology = library.archetypeWithId(PROBLEM_DIAGNOSIS_ID).safeDifferentialArchetype.terminology
        assertEquals(problemTerminology.valueSetCodes, problemValueSets.getValue("items").jsonObject.keys)

        assertTrue(summary.archetypesProcessed > 0)
        println("CKM reports: $summary")
    }

    // ---------------- Statistics ----------------

    @Test
    fun ckmLibraryStatistics() {
        TestRepositories.registerCkm()
        val globalIndex = ArchetypeEnv.librariesGlobalIndex
        globalIndex.useLibrary(CKM_LIBRARY_KEY, false)
        val compiler = ArchetypeEnv.archetypeLibraryCompiler
        compiler.setupBuild(ArchetypeCompilerBuildArgs(fromScratch = false))
        compiler.buildAll()
        val library = globalIndex.currentLibrary

        val report = ArchetypeLibraryStatsReporter.statsReport(library, CKM_LIBRARY_KEY)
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
        assertTrue(modelStats.rmClassGroups.getValue("Any").containsKey("CODE_PHRASE") && !locatableGroup.containsKey("CODE_PHRASE"))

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
    fun bindingTerminologyMatchesAliases() {
        val terminology = ArchetypeTerminology.makeDifferentialEmpty("en", 0)
        terminology.termBindings["snomedct"] = mutableMapOf("id1" to "http://snomed.info/id/123")
        terminology.termBindings["LOINC"] = mutableMapOf("id2" to "http://loinc.org/id/456")
        assertEquals("http://snomed.info/id/123", BindingTerminology.SNOMED_CT.binding(terminology, "id1"))
        assertNull(BindingTerminology.SNOMED_CT.binding(terminology, "id2"))
        assertEquals("http://loinc.org/id/456", BindingTerminology.LOINC.binding(terminology, "id2"))
    }

    // ---------------- Implementation ----------------

    /** Report on the repository at [repoPath], and check that every report and statistics file is there and well-formed. */
    private fun report(repoPath: String): ArchetypeReportSummary {
        val summary = ArchetypeEnv.repositoryInterfaces.report(repoPath)
        assertEquals(0, summary.failed, summary.toString())
        val reportsDir = ArchetypeRepositoryInterface.repositoryReportsDir(repoPath)
        val keys = libraryKeys(repoPath)
        assertEquals(keys.size * FILES_PER_LIBRARY, summary.filesWritten)
        keys.forEach { key ->
            val libDir = File(reportsDir, key)
            val expected = REPORT_FILES + listOf(ArchetypeLibraryStatsReporter.FILE_BASE_NAME + ".json", ArchetypeLibraryStatsReporter.FILE_BASE_NAME + ".md")
            assertEquals(expected.toSet(), libDir.listFiles()?.map { it -> it.name }?.toSet(), "files in $libDir")
            libDir.listFiles()?.forEach { file ->
                when (file.extension) {
                    "csv" -> {
                        val rows = readCsv(file)
                        assertTrue(rows.all { it -> it.size == rows.first().size }, "ragged rows in $file")
                    }
                    "json" -> readJson(file)
                }
            }
        }
        return summary
    }

    private fun libraryKeys(repoPath: String): Set<String> = ArchetypeEnv.repositoryInterfaces.item(repoPath).libraryInterfaces.keys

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
        private const val CKM_LIBRARY_KEY: String = "openEHR-CKM"
        private const val TEMPLATE_LIBRARY_SUFFIX: String = "adl2_template"
        private const val PROBLEM_DIAGNOSIS_ID: String = "openEHR-EHR-EVALUATION.problem_diagnosis.v1.1.1"
        private const val CLINICAL_INFO_ID: String = "openEHR-EHR-COMPOSITION.t_clinical_info_ds_sf.v1.0.0"
        private const val ITEM_NOT_FOUND: String = "(ITEM NOT FOUND)"

        private val REPORT_FILES: List<String> = listOf(
            "library_elements_report.csv",
            "Snomed_archetype_id_map.csv",
            "Arch_id_to_tpl_id_map.csv",
            "Value_sets_report.json",
            "Specialisation_graph.csv",
            "Template_missing_codes.json"
        )

        private val FILES_PER_LIBRARY: Int = REPORT_FILES.size + 2
    }
}
