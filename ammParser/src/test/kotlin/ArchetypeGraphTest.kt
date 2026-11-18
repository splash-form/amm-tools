import org.junit.jupiter.api.Test
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.archetypeGraph.KgLibraryView
import org.splashform.archetypeGraph.KgSourceForm
import org.splashform.archetypeGraph.SlotArchetypeIds
import org.splashform.archetypeLibrary.ArchetypeLibraryInterface
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Knowledge graph export (Task011): the working out of slot include regexes, and the description
 * and relation tables generated for the openEHR-CKM and splash-archetypes repositories.
 */
class ArchetypeGraphTest {

    // ---------------- Slot include regexes ----------------

    @Test
    fun resolvesSlotRegexes() {
        assertResolved(
            """openEHR-EHR-CLUSTER\.anatomical_location(-[a-zA-Z0-9_]+)*\.v1|openEHR-EHR-CLUSTER\.anatomical_location_circle(-[a-zA-Z0-9_]+)*\.v1""",
            setOf("openEHR-EHR-CLUSTER.anatomical_location.v1", "openEHR-EHR-CLUSTER.anatomical_location_circle.v1")
        )
        // other specialisation suffix patterns, and trailing version parts
        assertResolved("""openEHR-EHR-CLUSTER\.medication_substance(-[-a-zA-Z0-9_]+)*\.v0""", setOf("openEHR-EHR-CLUSTER.medication_substance.v0"))
        assertResolved("""openEHR-DEMOGRAPHIC-CLUSTER\.person_identifier[a-zA-Z0-9_-]*\.v0""", setOf("openEHR-DEMOGRAPHIC-CLUSTER.person_identifier.v0"))
        assertResolved("""openEHR-EHR-OBSERVATION\.heart_rate([a-zA-Z0-9_]+)*\.v1\..*""", setOf("openEHR-EHR-OBSERVATION.heart_rate.v1"))

        // alternation in a group
        assertResolved(
            """openEHR-DEMOGRAPHIC-PARTY_IDENTITY\.(person_name|organisation_name)[a-zA-Z0-9_-]*\.v1""",
            setOf("openEHR-DEMOGRAPHIC-PARTY_IDENTITY.person_name.v1", "openEHR-DEMOGRAPHIC-PARTY_IDENTITY.organisation_name.v1")
        )

        // only the most recent major version of each archetype
        assertResolved(
            """openEHR-EHR-CLUSTER\.device(-[a-zA-Z0-9_]+)*\.v1|openEHR-EHR-CLUSTER\.device(-[a-zA-Z0-9_]+)*\.v2|openEHR-EHR-CLUSTER\.media_file(-[a-zA-Z0-9_]+)*\.v1""",
            setOf("openEHR-EHR-CLUSTER.device.v2", "openEHR-EHR-CLUSTER.media_file.v1")
        )
        assertEquals(
            setOf("openEHR-EHR-CLUSTER.device.v10", "openEHR-EHR-CLUSTER.exam.v1"),
            SlotArchetypeIds.latestVersions(listOf("openEHR-EHR-CLUSTER.device.v2", "openEHR-EHR-CLUSTER.exam.v1", "openEHR-EHR-CLUSTER.device.v10"))
        )

        // patterns that name no archetype
        val (ids, unresolved) = SlotArchetypeIds.resolve("""openEHR-EHR-CLUSTER\.device\.v1|.*|openEHR-EHR-CLUSTER\.exam-finger*|openEHR-DEMOGRAPHIC-PERSON\..*""")
        assertEquals(setOf("openEHR-EHR-CLUSTER.device.v1"), ids)
        assertEquals(listOf(".*", "openEHR-EHR-CLUSTER.exam-finger*", "openEHR-DEMOGRAPHIC-PERSON..*"), unresolved)
    }

    @Test
    fun majorVersionIds() {
        assertEquals("openEHR-EHR-CLUSTER.exam.v2", KgLibraryView.majorVersionId("openEHR-EHR-CLUSTER.exam.v2.0.1"))
        assertEquals("openEHR-EHR-CLUSTER.exam.v1", KgLibraryView.majorVersionId("openEHR-EHR-CLUSTER.exam.v1"))
        assertEquals("org.openehr::openEHR-EHR-CLUSTER.exam.v1", KgLibraryView.majorVersionId("org.openehr::openEHR-EHR-CLUSTER.exam.v1.0.0-alpha"))
        assertEquals(null, KgLibraryView.majorVersionId("openEHR-EHR-CLUSTER.exam"))
    }

    // ---------------- Repositories ----------------

    @Test
    fun ckmKnowledgeGraph() {
        TestRepositories.registerCkm()
        val repoPath = TestRepositories.ckmRepoPath.absolutePath
        val libDir = ArchetypeLibraryInterface.libraryKgDir(repoPath)
        // the knowledge graph replaces its own files in kg/, not others (e.g. the IKM ontologies)
        libDir.mkdirs()
        val other = File(libDir, "other-file.owl")
        other.writeText("kept")
        val summary = try {
            library(repoPath).exportKnowledgeGraph().also { _ -> assertTrue(other.isFile, "$other removed") }
        } finally {
            other.delete()
        }
        assertEquals(0, summary.failed)

        val descriptions = readCsv(File(libDir, DESCRIPTION_FILE))
        assertEquals(listOf("node_id", "path", "data_type", "description"), descriptions.first())
        val descriptionRows = descriptions.drop(1)
        assertTrue(descriptionRows.size > 1000, "only ${descriptionRows.size} description rows")
        val nodeIds = descriptionRows.map { it -> it[0] }
        val tags = nodeIds.map { it -> it.substringAfter('#') }
        assertTrue(tags.all { it -> IDENTIFIER_REGEX.matches(it) }, "tags not identifiers: ${tags.filterNot { it -> IDENTIFIER_REGEX.matches(it) }.take(5)}")
        assertEquals(nodeIds.size, nodeIds.toSet().size, "duplicate node ids: ${nodeIds.groupingBy { it -> it }.eachCount().filterValues { it -> it > 1 }.keys.take(5)}")

        // a terminal DV_QUANTITY, described by its nearest identified node, Systolic
        val systolic = descriptionRows.first { it -> it[0] == "$BLOOD_PRESSURE_URI#History_Any_event_data_Systolic_value" }
        assertEquals(SYSTOLIC_VALUE_PATH, systolic[1])
        assertEquals("DV_QUANTITY", systolic[2])
        assertTrue(systolic[3].startsWith("Peak systemic arterial blood pressure"), systolic[3])
        // alternative types of one element are told apart by their RM types
        assertEquals("DV_CODED_TEXT", descriptionRows.first { it -> it[0] == "$BLOOD_PRESSURE_URI#Tree_Location_of_measurement_value_DV_CODED_TEXT" }[2])
        assertEquals("DV_TEXT", descriptionRows.first { it -> it[0] == "$BLOOD_PRESSURE_URI#Tree_Location_of_measurement_value_DV_TEXT" }[2])
        // a non-terminal node (the ELEMENT) is not described
        assertTrue(descriptionRows.none { it -> it[0] == "$BLOOD_PRESSURE_URI#History_Any_event_data_Systolic" })

        val relations = readCsv(File(libDir, RELATION_FILE))
        assertEquals(listOf("source", "relation", "target"), relations.first())
        val relationRows = relations.drop(1).map { it -> Triple(it[0], it[1], it[2]) }.toSet()
        assertTrue(Triple("$CKM_URI/openEHR-EHR-CLUSTER.exam.v2", "uses", "$CKM_URI/openEHR-EHR-CLUSTER.anatomical_location_circle.v1") in relationRows)
        assertTrue(Triple("$CKM_URI/openEHR-EHR-CLUSTER.exam-inspection.v0", "specialises", "$CKM_URI/openEHR-EHR-CLUSTER.exam.v1") in relationRows)
        assertTrue(Triple("$CKM_URI/openEHR-EHR-CLUSTER.exam.v2", "has_rm_type", "$BMM_URI/representation/data_structures/CLUSTER") in relationRows)
        assertTrue(relationRows.any { it -> it.first == "$BMM_URI/representation/data_structures/CLUSTER" && it.second == "is_a" })
        assertEquals(relations.size - 1, relationRows.size, "duplicate relations")
        println("CKM knowledge graph: ${descriptionRows.size} descriptions, ${relationRows.size} relations; $summary")
    }

    @Test
    fun ckmAdl14CodedKnowledgeGraph() {
        TestRepositories.registerCkmAdl2()
        val repoPath = TestRepositories.ckmAdl2RepoPath.absolutePath
        val summary = library(repoPath).exportKnowledgeGraph()
        assertEquals(0, summary.failed)
        val libDir = ArchetypeLibraryInterface.libraryKgDir(repoPath)

        // paths have the ADL 1.4 codes of the source
        val descriptionRows = readCsv(File(libDir, DESCRIPTION_FILE)).drop(1)
        val systolic = descriptionRows.first { it -> it[0] == "$CKM_ADL2_BLOOD_PRESSURE_URI#History_Any_event_data_Systolic_value" }
        assertEquals(ADL14_SYSTOLIC_VALUE_PATH, systolic[1])
        assertTrue(descriptionRows.none { it -> ADL2_ID_CODE_REGEX.containsMatchIn(it[1]) }, "ADL 2 codes in paths: ${descriptionRows.map { it -> it[1] }.filter { it -> ADL2_ID_CODE_REGEX.containsMatchIn(it) }.take(5)}")
    }

    @Test
    fun splashKnowledgeGraph() {
        TestRepositories.registerTemplates()
        val repoPath = TestRepositories.templateRepoPath.absolutePath
        val summary = library(repoPath).exportKnowledgeGraph(KgSourceForm.FLAT)
        assertEquals(0, summary.failed)
        val libDir = ArchetypeLibraryInterface.libraryKgDir(repoPath)

        // a template uses the archetypes its overlays specialise, not the overlays
        val relationRows = readCsv(File(libDir, RELATION_FILE)).drop(1)
        val templateUses = relationRows.filter { it -> it[0] == CLINICAL_INFO_URI && it[1] == "uses" }.map { it -> it[2] }
        assertTrue(templateUses.isNotEmpty(), "no uses relations of $CLINICAL_INFO_URI")
        assertTrue(templateUses.none { it -> ".t_" in it.substringAfterLast('/') && "-" !in it }, "overlays used: $templateUses")
        assertTrue(readCsv(File(libDir, DESCRIPTION_FILE)).drop(1).any { it -> it[0].startsWith("$CLINICAL_INFO_URI#") })
    }

    // ---------------- Implementation ----------------

    private fun assertResolved(regex: String, expected: Set<String>) {
        val (ids, unresolved) = SlotArchetypeIds.resolve(regex)
        assertEquals(expected, ids, regex)
        assertTrue(unresolved.isEmpty(), "$regex: unresolved $unresolved")
    }

    private fun library(repoPath: String): ArchetypeLibraryInterface = ArchetypeEnv.libraries.itemAtPath(repoPath)

    /** Rows of the CSV (RFC 4180) [file]; quoted fields may contain delimiters, quotes and line breaks. */
    private fun readCsv(file: File): List<List<String>> {
        assertTrue(file.isFile, "$file not generated")
        val text = file.readText()
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && i + 1 < text.length && text[i + 1] == '"' -> { field.append('"'); i++ }
                c == '"' -> quoted = !quoted
                quoted -> field.append(c)
                c == ',' -> { row.add(field.toString()); field.clear() }
                c == '\r' -> {}
                c == '\n' -> { row.add(field.toString()); field.clear(); rows.add(row); row = mutableListOf() }
                else -> field.append(c)
            }
            i++
        }
        return rows
    }

    private companion object {
        const val DESCRIPTION_FILE: String = "description.csv"
        const val RELATION_FILE: String = "relation.csv"
        val IDENTIFIER_REGEX: Regex = Regex("[A-Za-z_][A-Za-z0-9_]*")

        const val CKM_URI: String = "http://openEHR.org/CKM-mirror"
        const val BMM_URI: String = "http://openEHR.org/bmm"
        const val BLOOD_PRESSURE_URI: String = "$CKM_URI/openEHR-EHR-OBSERVATION.blood_pressure.v2"
        const val SYSTOLIC_VALUE_PATH: String = "/data[id2]/events[id7]/data[id4]/items[id5]/value[id1061]"

        const val CKM_ADL2_BLOOD_PRESSURE_URI: String = "http://openEHR.org/CKM-ADL2-test/openEHR-EHR-OBSERVATION.blood_pressure.v2"
        const val ADL14_SYSTOLIC_VALUE_PATH: String = "/data[at0001]/events[at0006]/data[at0003]/items[at0004]/value[at9010]"
        val ADL2_ID_CODE_REGEX: Regex = Regex("""\[id[0-9]""")

        const val CLINICAL_INFO_URI: String = "http://splashform.org/SPLASH-ADL2-TPL/openEHR-EHR-COMPOSITION.t_clinical_info_ds_sf.v1"
    }
}
