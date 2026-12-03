import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.splashform.adl14Coding.Adl14CodeRestorer
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.adl2Shredder.ShreddedArchetypeWriter
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.ArchetypeLibraryCompiler
import org.splashform.archetypeCompiler.ArchetypeExportSummary
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeCompiler.ExportForm
import org.splashform.archetypeCompiler.ExportSyntax
import org.splashform.archetypeLibrary.IdCoding
import org.splashform.archetypeLibrary.ArchetypeLibraryInterface
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Shreds the ADL 1.4-coded CKM-adl2 repository (`~/openEHR/CKM-adl2`, whose library has
 * `"id_coding": "adl14"`) from scratch, converting its codes (Task10), compiles it, and checks the
 * converted codes in the shredded form; and the generated outputs: by default with the ADL 1.4
 * codes restored (Task10), so that a round trip to differential ADL 2 gives the source codes; or
 * with ADL 2 coding, if requested.
 */
class Adl14RepositoryTest {

    @BeforeEach
    fun loadLibrary() {
        TestRepositories.registerCkmAdl2()
        ArchetypeEnv.libraries.currentLibraryName = LIBRARY_KEY
        ArchetypeEnv.libraries.useCurrentLibrary(true)
    }

    @Test
    fun convertsAndCompilesLibrary() {
        val shreddedDir = TestRepositories.shreddedDir(TestRepositories.ckmAdl2RepoPath)
        val definitions = shreddedDir.walkTopDown().filter { it -> it.name == "definition.cdl" }.toList()
        assertTrue(definitions.size >= MIN_SHREDDED, "only ${definitions.size} archetypes shredded")
        val unconverted = definitions.filter { it -> ROOT_CODE_REGEX.find(it.readText())?.groupValues?.get(1)?.startsWith("at") != false }
        assertTrue(unconverted.isEmpty(), "definitions without an id-coded root: ${unconverted.take(5)}")

        val library = ArchetypeEnv.libraries.currentLibrary
        val compiler = ArchetypeLibraryCompiler()
        compiler.setupBuild(ArchetypeCompilerBuildArgs(library, fromScratch = true))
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

        // the conversions are recorded, for restoring the ADL 1.4 codes
        val codeMap = Json.parseToJsonElement(File(archetypeDir(action), ShreddedArchetypeWriter.ADL14_CODES_FILE_PATH).readText()).jsonObject
        assertEquals("at0010", codeMap.getValue("id11").jsonPrimitive.content)
        assertEquals("at0010", codeMap.getValue("at10").jsonPrimitive.content)
        assertEquals("at0000", codeMap.getValue("id1").jsonPrimitive.content)

        // each converted term definition is tagged with its ADL 1.4 code (Task16)
        val actionTerms = Json.parseToJsonElement(termDefinitions(action)).jsonObject
        assertEquals("at0010", actionTerms.getValue("id11").jsonObject.getValue("adl14_code").jsonPrimitive.content)
        assertEquals("at0010", actionTerms.getValue("at10").jsonObject.getValue("adl14_code").jsonPrimitive.content)

        // 9000-range node ids aren't incremented
        assertTrue("DV_CODED_TEXT[id9006]" in File(archetypeDir("entry/observation/openEHR-EHR-OBSERVATION.heartbeat/v0"), "model/definition.cdl").readText())
    }

    @Test
    fun roundTripsToDifferentialAdl2() {
        // the library's coding is ADL 1.4, so its codes are restored by default
        val genDir = File(export(ExportForm.DIFFERENTIAL, ExportSyntax.ADL2, null, null), ArchetypeLibraryInterface.DIFF_FILES_DIR)
        assertNoUnrestoredCodes()

        // the codes of each definition are those of the source
        val mismatches = definitionMismatches(genDir) { src, gen -> gen == src }
        assertTrue(mismatches.isEmpty(), "definitions not matching their source: ${mismatches.take(5)}")
    }

    @Test
    fun exportsWithAdl2Coding() {
        val genDir = export(ExportForm.DIFFERENTIAL, ExportSyntax.ADL2, ADL2_CODED_DIFF_DIR, IdCoding.ADL2)
        try {
            assertFalse(exportSummary.adl14CodesRestored)

            // the codes of each definition are those of the source, converted
            val mismatches = definitionMismatches(File(genDir, ArchetypeLibraryInterface.DIFF_FILES_DIR)) { src, gen -> gen in conversions(src) }
            assertTrue(mismatches.isEmpty(), "definitions not matching their source: ${mismatches.take(5)}")

            // the terms give their ADL 1.4 codes (Task16)
            val action = File(genDir, ArchetypeLibraryInterface.DIFF_FILES_DIR).walkTopDown().first { it -> it.name.startsWith("openEHR-EHR-ACTION.physical_assistance.") }
            assertTrue("adl14_code = <\"at0010\">" in action.readText(), "no adl14_code items in $action")
        } finally {
            genDir.deleteRecursively()
        }
    }

    @Test
    fun restoresCodesInFlatJson() {
        val genDir = export(ExportForm.FLAT, ExportSyntax.JSON, FLAT_JSON_DIR, null)
        try {
            // flat forms include the codes of the specialisation parents, restored from their code maps
            assertNoUnrestoredCodes()
            val files = genDir.walkTopDown().filter { it -> it.isFile && it.name.endsWith(".flat.json") }.toList()
            assertTrue(files.size >= MIN_VALID, "only ${files.size} archetypes exported")
            val adl2Coded = files.mapNotNull { it ->
                ADL2_NODE_ID_REGEX.findAll(it.readText()).map { m -> m.value }.toSet().takeIf { ids -> ids.isNotEmpty() }?.let { ids -> "${it.name}: $ids" }
            }
            assertTrue(adl2Coded.isEmpty(), "flat forms with ADL 2 node ids: ${adl2Coded.take(5)}")

            val heartbeat = files.first { it -> it.name.startsWith("openEHR-EHR-OBSERVATION.heartbeat.v0") }.readText()
            assertTrue("\"node_id\": \"at0000\"" in heartbeat && "\"node_id\": \"at9006\"" in heartbeat)
        } finally {
            genDir.deleteRecursively()
        }
    }

    @Test
    fun restoresCodesInOperationalTemplates() {
        // an ADL 2-coded OPT including an ADL 1.4-coded archetype: below its root, and in its component
        // terminology, the codes are restored from its code map; the template's own codes are not
        val library = ArchetypeEnv.libraries.currentLibrary
        val action = library.archetypeWithId(ACTION_ID)
        val restorer = Adl14CodeRestorer(library)

        val adl = restorer.restoreAdl(OPT_ADL, action)
        assertTrue("\tCOMPOSITION[id1] matches {" in adl)
        assertTrue("ACTION[id2, $ACTION_ID] matches {" in adl)
        assertTrue("ISM_TRANSITION[at0010] matches {" in adl && "careflow_step matches {[at0010]}" in adl, adl)
        assertTrue("\t\t[\"id1\"] = <" in adl)
        assertEquals(1, Regex("""\["at0010"\] = <""").findAll(adl).count(), "dual-use code not merged: $adl")
        assertTrue("\"Completed\"" !in adl, "duplicate entry not dropped: $adl")
        // the adl14_code items dropped (in the component terminologies too), the texts of terms left as they are, and
        // the lines of a string of several lines not taken for ADL (ending the scope of the component terminology)
        assertTrue("adl14_code" !in adl, adl)
        assertTrue("description = <\"at10\">" in adl, adl)
        assertTrue("\n with the continuation of a description.\">" in adl, adl)
        // only the template's own codes (ADL 2-coded) are not restored
        assertEquals(setOf("id1", "id2"), restorer.unrestoredCodes.values.flatten().toSet(), restorer.unrestoredCodes.toString())

        val json = Json.parseToJsonElement(restorer.restoreJson(OPT_JSON.toByteArray(), action).toString(Charsets.UTF_8)).jsonObject
        val opt = json.getValue("archetype").jsonObject
        val root = opt.getValue("definition").jsonObject.getValue("attributes").jsonArray[0].jsonObject.getValue("children").jsonArray[0].jsonObject
        assertEquals("id2", root.getValue("node_id").jsonPrimitive.content)
        val transition = root.getValue("attributes").jsonArray[0].jsonObject.getValue("children").jsonArray[0].jsonObject
        assertEquals("at0010", transition.getValue("node_id").jsonPrimitive.content)
        val component = opt.getValue("component_terminologies").jsonObject.getValue(ACTION_ID).jsonObject
        assertEquals("at0000", component.getValue("concept_code").jsonPrimitive.content)
        assertEquals(listOf("at0010"), component.getValue("term_definitions").jsonObject.getValue("en").jsonObject.keys.toList())
        assertEquals("id1", opt.getValue("terminology").jsonObject.getValue("concept_code").jsonPrimitive.content)
    }

    // ---------------- Implementation ----------------

    /** Summary of the last [export]. */
    private var exportSummary: ArchetypeExportSummary = ArchetypeExportSummary()

    /** Export the library in [form] and [syntax] to [dirName], with [idCoding]; return the output directory. */
    /** Export to [dirName] under the library root, else to the generated-files directory of [syntax]; return that directory. */
    private fun export(form: ExportForm, syntax: ExportSyntax, dirName: String?, idCoding: IdCoding?): File {
        val repoPath = TestRepositories.ckmAdl2RepoPath
        val summary = TestRepositories.libraryInterface(repoPath).export(form, syntax, includeRm = false,
            outputDirName = dirName, idCoding = idCoding)
        assertEquals(0, summary.failed, "export failures: $summary")
        exportSummary = summary
        return dirName?.let { it -> File(repoPath, it) } ?: ArchetypeLibraryInterface.libraryGeneratedDir(repoPath.path, syntax)
    }

    private fun assertNoUnrestoredCodes() {
        assertTrue(exportSummary.adl14CodesRestored, "ADL 1.4 codes not restored")
        val unrestored = exportSummary.unrestoredCodes
        assertTrue(unrestored.isEmpty(), "codes not restored: ${unrestored.entries.take(5)}")
    }

    /**
     * The differential ADL 2 files in [genDir] whose definition codes don't match those of their
     * source according to [matches] (source code, generated code), each with the first mismatch.
     */
    private fun definitionMismatches(genDir: File, matches: (String, String) -> Boolean): List<String> {
        val srcDir = File(TestRepositories.ckmAdl2RepoPath, ArchetypeLibraryInterface.LEGACY_FILES_DIR)
        val files = genDir.walkTopDown().filter { it -> it.isFile && it.extension == "adls" }.toList()
        assertTrue(files.size >= MIN_VALID, "only ${files.size} archetypes exported")
        return files.mapNotNull { gen ->
            val src = File(srcDir, gen.relativeTo(genDir).path)
            val srcCodes = definitionCodes(src.readText())
            val genCodes = definitionCodes(gen.readText())
            val bad = if (srcCodes.size != genCodes.size) "code count ${srcCodes.size} != ${genCodes.size}"
                else srcCodes.zip(genCodes).firstOrNull { (s, g) -> !matches(s, g) }?.let { (s, g) -> "$s -> $g" }
            bad?.let { it -> "${gen.name}: $it" }
        }
    }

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

        /** Output directories of exports made only for the tests. */
        const val ADL2_CODED_DIFF_DIR: String = "test-adl2-coded-diff"
        const val FLAT_JSON_DIR: String = "test-flat-json"

        const val ACTION_ID: String = "openEHR-EHR-ACTION.physical_assistance.v0.0.1-alpha"

        /** An operational template (ADL 2-coded) including the ADL 1.4-coded [ACTION_ID], as serialised (`\t`: a tab). */
        val OPT_ADL: String = """
            |operational_template (adl_version=2.0.6; generated)
            |\topenEHR-EHR-COMPOSITION.t_test.v1.0.0
            |
            |definition
            |\tCOMPOSITION[id1] matches {
            |\t\tcontent matches {
            |\t\t\tACTION[id2, $ACTION_ID] matches {
            |\t\t\t\tism_transition matches {
            |\t\t\t\t\tISM_TRANSITION[id11] matches {
            |\t\t\t\t\t\tcareflow_step matches {[at10]}
            |\t\t\t\t\t}
            |\t\t\t\t}
            |\t\t\t}
            |\t\t}
            |\t}
            |
            |terminology
            |\tterm_definitions = <
            |\t\t["en"] = <
            |\t\t["id1"] = <
            |\t\t\ttext = <"Test">
            |\t\t\tdescription = <"at10">
            |\t\t>
            |\t\t>
            |\t>
            |
            |component_terminologies
            |\tcomponent_terminologies = <
            |\t\t["$ACTION_ID"] = <
            |\t\t\tterm_definitions = <
            |\t\t\t\t["en"] = <
            |\t\t\t\t\t["id11"] = <
            |\t\t\t\t\t\ttext = <"Planned">
            |\t\t\t\t\t\tdescription = <"Planned,
            | with the continuation of a description.">
            |\t\t\t\t\t\tadl14_code = <"at0010">
            |\t\t\t\t\t>
            |\t\t\t\t\t["at10"] = <
            |\t\t\t\t\t\ttext = <"Completed">
            |\t\t\t\t\t>
            |\t\t\t\t>
            |\t\t\t>
            |\t\t>
            |\t>
            |""".trimMargin().replace("\\t", "\t")

        /** The JSON form of an OPT like [OPT_ADL]. */
        val OPT_JSON: String = """
            {
              "format": "splash-aom2", "format_version": "1.0", "form": "opt",
              "archetype": {
                "_type": "Operational_template",
                "archetype_id": "openEHR-EHR-COMPOSITION.t_test.v1.0.0",
                "definition": { "_type": "C_complex_object", "rm_type_name": "COMPOSITION", "node_id": "id1", "attributes": [
                  { "rm_attribute_name": "content", "children": [
                    { "_type": "C_archetype_root", "rm_type_name": "ACTION", "node_id": "id2", "archetype_ref": "$ACTION_ID", "attributes": [
                      { "rm_attribute_name": "ism_transition", "children": [
                        { "_type": "C_complex_object", "rm_type_name": "ISM_TRANSITION", "node_id": "id11" }
                      ] }
                    ] }
                  ] }
                ] },
                "terminology": { "original_language": "en", "concept_code": "id1" },
                "component_terminologies": {
                  "$ACTION_ID": { "original_language": "en", "concept_code": "id1",
                    "term_definitions": { "en": { "id11": { "text": "Planned", "description": "" }, "at10": { "text": "Completed", "description": "" } } } }
                }
              }
            }
        """.trimIndent()

        /** An ADL 2 node id; primitive objects' node ids are not serialised, so there are no exceptions. */
        val ADL2_NODE_ID_REGEX: Regex = Regex(""""node_id": "id[0-9.]+"""")

        val ROOT_CODE_REGEX: Regex = Regex("""^\s*[A-Z][A-Za-z0-9_<>]*\[((?:id|at)[0-9.]+)\]""")
        val DEFINITION_HEADER_REGEX: Regex = Regex("""^definition\s*$""", RegexOption.MULTILINE)
        val NEXT_SECTION_HEADER_REGEX: Regex =
            Regex("""^(rules|rm_overlay|terminology|annotations|component_terminologies)\s*$""", RegexOption.MULTILINE)
        val TOKEN_REGEX: Regex = Regex("""--[^\n]*|"(?:[^"\\]|\\.)*"|(?<![A-Za-z0-9_])((?:at|ac|id)[0-9]+(?:\.[0-9]+)*)(?![A-Za-z0-9_])""")
    }
}
