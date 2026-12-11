import org.splashform.adl2Common.ArchetypeEnv
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.antlr.v4.kotlinruntime.CharStreams
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.splashform.adl2Shredder.Adl2Shredder
import org.splashform.adl2Shredder.Adl2ShredderListener
import org.splashform.adl2Shredder.ArchetypeShredder
import org.splashform.amm2Materializer.ArchetypeMaterializer
import org.splashform.amm2Materializer.MATERIALIZER_JSON
import org.splashform.aom2.common.AmmDefinitions
import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.serialiser.Cadl2SyntaxSerialiser
import org.splashform.aom2.serialiser.ArchetypeAdl2Serialiser
import org.splashform.aom2.model.archetype.RmVisibility
import org.splashform.aom2.model.archetype.VisibilityType
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CIterator
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.model.primitive.ConstraintStatus
import org.splashform.aom2.visitor.CObjectVisitorIterator
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.ArchetypeLibraryCompiler
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.grammarUtils.logger.CompileStatusReporter
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Serialisation of archetypes, templates and operational templates to ADL2 (Task07). The
 * serialised forms are checked by comparison with the shredded originals: the definition (cADL)
 * text directly, ignoring comments and treating any whitespace as equal to any other; whole
 * archetypes by shredding the serialised text again, and comparing the result with the original
 * shredded form.
 */
class ArchetypeSerialiserTest {

    @TempDir
    lateinit var tempDir: File

    // ---------------- Definition ----------------

    @Test
    fun definitionSerialisesToOriginalCdl() {
        useCkmLibrary()
        listOf(PROBLEM_DIAGNOSIS_ID, CERVIX_INSPECTION_ID).forEach { id -> assertDefinitionMatchesOriginal(compile(id), TestRepositories.ckmRepoPath) }
    }

    @Test
    fun templateAndOverlayDefinitionsSerialiseToOriginalCdl() {
        useTemplateLibrary()
        val template = assertIs<ArchLibTemplate>(compile(CLINICAL_INFO_ID))
        assertDefinitionMatchesOriginal(template, TestRepositories.templateRepoPath)
        template.overlays.forEach { overlay -> assertDefinitionMatchesOriginal(overlay, TestRepositories.templateRepoPath) }
    }

    // ---------------- Whole archetypes ----------------

    @Test
    fun differentialArchetypeRoundTrips() {
        useCkmLibrary()
        listOf(PROBLEM_DIAGNOSIS_ID, CERVIX_INSPECTION_ID).forEach { id ->
            val adl = compile(id).serialiseDifferentialAdl2()
            assertShreddedDirsEqual(originalShreddedDir(TestRepositories.ckmRepoPath, id), reshred(adl, id))
        }
    }

    @Test
    fun templateWithOverlaysRoundTrips() {
        useTemplateLibrary()
        val adl = compile(CLINICAL_INFO_ID).serialiseDifferentialAdl2()
        assertEquals(8, Regex("^template_overlay$", RegexOption.MULTILINE).findAll(adl).count())
        assertShreddedDirsEqual(originalShreddedDir(TestRepositories.templateRepoPath, CLINICAL_INFO_ID), reshred(adl, CLINICAL_INFO_ID))
    }

    /** The flat form of a specialised archetype, shredded and materialised again, has the same definition. */
    @Test
    fun flatArchetypeRoundTrips() {
        useCkmLibrary()
        val ara = compile(CERVIX_INSPECTION_ID)
        listOf(false, true).forEach { includeRm ->
            val flat = ara.flatArchetypeProcessed(includeRm)
            val adl = ara.serialiseFlatAdl2(includeRm = includeRm)
            assertTrue(adl.startsWith("archetype (adl_version=2.3.0; "), adl.lineSequence().first())

            val reporter = CompileStatusReporter(CERVIX_INSPECTION_ID)
            val materialised = ArchetypeMaterializer(AmmDefinitions.ARTEFACT_TYPE_ARCHETYPE, reshred(adl, CERVIX_INSPECTION_ID, "flat-$includeRm").path).materialize(reporter)
            assertNotNull(materialised, reporter.statuses.toString())
            assertEquals(definitionText(flat), definitionText(materialised))
            assertEquals(flat.allPaths, materialised.allPaths)
            assertEquals(flat.terminology.termCodes, materialised.terminology.termCodes)
        }
    }

    /** A constraint strength (`matches {preferred ...}`) is read into its attribute, and serialised again. */
    @Test
    fun constraintStrengthRoundTrips() {
        useCkmLibrary()
        val ara = compile(CERVIX_INSPECTION_ID)
        val adl = ara.serialiseFlatAdl2(includeRm = false)
        val marker = "defining_code matches {["
        assertTrue(marker in adl, "no terminology constraint in $CERVIX_INSPECTION_ID")
        val withStrength = adl.replaceFirst(marker, "defining_code matches {preferred [")

        val reporter = CompileStatusReporter(CERVIX_INSPECTION_ID)
        val materialised = assertNotNull(ArchetypeMaterializer(AmmDefinitions.ARTEFACT_TYPE_ARCHETYPE,
            reshred(withStrength, CERVIX_INSPECTION_ID, "strength").path).materialize(reporter), reporter.statuses.toString())
        val attrs = mutableListOf<CAttribute>()
        CIterator(materialised.definition).doAllOnEntry { node, _ -> (node as? CAttribute)?.let { it -> attrs.add(it) } }
        val preferred = attrs.filter { it -> it.constraintStatus == ConstraintStatus.PREFERRED }
        assertEquals(1, preferred.size)
        assertEquals(ConstraintStatus.PREFERRED, (preferred[0].children.single() as CTerminologyCode).effectiveConstraintStatus)
        assertTrue("defining_code matches {preferred [" in definitionText(materialised), definitionText(materialised))
    }

    /** An rm_overlay section is read into the archetype's [RmOverlay], and serialised again. */
    @Test
    fun rmOverlayRoundTrips() {
        useCkmLibrary()
        val ara = compile(CERVIX_INSPECTION_ID)
        val flat = ara.flatArchetypeProcessed(false)
        val path = flat.allPaths.first { it -> it.count { c -> c == '/' } >= 2 }
        val section = "rm_overlay\n\trm_visibility = <\n\t\t[\"$path\"] = <\n\t\t\tvisibility = <\"hide\">\n\t\t\talias = <[local::at3]>\n\t\t>\n" +
            "\t\t[\"/subject\"] = <\n\t\t\tvisibility = <\"show\">\n\t\t>\n\t>\n\n"
        val adl = ara.serialiseFlatAdl2(includeRm = false).replaceFirst("\nterminology\n", "\n$section" + "terminology\n")

        val reporter = CompileStatusReporter(CERVIX_INSPECTION_ID)
        val materialised = assertNotNull(ArchetypeMaterializer(AmmDefinitions.ARTEFACT_TYPE_ARCHETYPE,
            reshred(adl, CERVIX_INSPECTION_ID, "rm-overlay").path).materialize(reporter), reporter.statuses.toString())
        val rmOverlay = assertNotNull(materialised.rmOverlay)
        assertEquals(RmVisibility(VisibilityType.HIDE, "local::at3"), rmOverlay.rmVisibility[path])
        assertEquals(RmVisibility(VisibilityType.SHOW, null), rmOverlay.rmVisibility["/subject"])

        val serialised = ArchetypeAdl2Serialiser().serialise(materialised)
        assertTrue("\nrm_overlay\n" in serialised && "alias = <[local::at3]>" in serialised && "visibility = <\"show\">" in serialised, serialised)
    }

    /**
     * The flat form of a template includes the flat forms of its overlays, as template overlays;
     * shredded and materialised again, the template and each overlay have the same definition.
     */
    @Test
    fun flatTemplateWithOverlaysRoundTrips() {
        useTemplateLibrary()
        val template = assertIs<ArchLibTemplate>(compile(CLINICAL_INFO_ID))
        listOf(false, true).forEach { includeRm ->
            val adl = template.serialiseFlatAdl2(includeRm = includeRm)
            assertTrue(adl.startsWith("template (adl_version=2.3.0; "), adl.lineSequence().first())
            assertEquals(template.overlays.size, Regex("^template_overlay$", RegexOption.MULTILINE).findAll(adl).count())

            val reporter = CompileStatusReporter(CLINICAL_INFO_ID)
            val materializer = ArchetypeMaterializer(AmmDefinitions.ARTEFACT_TYPE_TEMPLATE, reshred(adl, CLINICAL_INFO_ID, "flat-tpl-$includeRm").path)
            val materialised = assertNotNull(materializer.materialize(reporter), reporter.statuses.toString())
            assertEquals(definitionText(template.flatArchetypeProcessed(includeRm)), definitionText(materialised))

            val overlayDirs = materializer.overlayDirs()
            assertEquals(template.overlays.size, overlayDirs.size)
            template.overlays.forEach { overlay ->
                val overlayDir = assertNotNull(overlayDirs.firstOrNull { it -> File(it, "id").readText().trim() == overlay.id.physicalId }, "overlay ${overlay.id.physicalId} not shredded")
                val ovlReporter = CompileStatusReporter(overlay.id.physicalId)
                val ovlMaterialised = ArchetypeMaterializer(AmmDefinitions.ARTEFACT_TYPE_TEMPLATE_OVERLAY, overlayDir.path)
                    .materializeOverlay(ovlReporter, materialised.originalLanguage)
                assertNotNull(ovlMaterialised, ovlReporter.statuses.toString())
                assertEquals(definitionText(overlay.flatArchetypeProcessed(includeRm)), definitionText(ovlMaterialised), overlay.id.physicalId)
            }
        }
    }

    // ---------------- Operational templates ----------------

    @Test
    fun operationalTemplateSerialises() {
        useTemplateLibrary()
        val template = assertIs<ArchLibTemplate>(compile(CLINICAL_INFO_ID))
        val existenceCounts = listOf(false, true).map { includeRm ->
            val adl = template.serialiseOptAdl2(includeRm = includeRm)
            assertTrue(adl.startsWith("operational_template (adl_version=2.3.0; "), adl.lineSequence().first())

            // parse it, including the cADL and ODIN sections; the cADL2 grammar doesn't yet support
            // the OPT form of use_archetype (full archetype id, followed by 'matches {...}'), so
            // errors in the definition section are not checked
            val reader = Adl2Shredder(false, false)
            val listener = Adl2ShredderListener(false, false, reader.errors, 0)
            reader.read(CharStreams.fromString(adl, "opt"), "operational_template", 0, listener)
            val errors = reader.errors.errors().map { it -> it.qualifiedMessage() }.filterNot { it -> it.startsWith("[definition]") }
            assertTrue(errors.isEmpty(), errors.joinToString("\n"))
            assertNotNull(reader.resultTree?.operationalTemplate())
            assertNotNull(listener.result.componentTerminologies)

            // the use_archetype nodes are expanded in the OPT
            val expandedRoots = Regex("""^\s*use_archetype \w+\[id[0-9.]+, [^]]+\] (occurrences matches \{[^}]+\} )?matches \{$""", RegexOption.MULTILINE)
            assertTrue(expandedRoots.findAll(adl).any(), "no expanded use_archetype nodes")

            EXISTENCE.findAll(adl).count()
        }

        // RM multiplicities are only included if requested
        assertTrue(existenceCounts[1] > existenceCounts[0], "existence constraints without / with RM: $existenceCounts")
    }

    // ---------------- Implementation ----------------

    private fun useCkmLibrary() {
        TestRepositories.registerCkm()
        ArchetypeEnv.libraries.useLibrary(TestRepositories.ckmLibraryKey, true)
    }

    private fun useTemplateLibrary() {
        TestRepositories.registerTemplates()
        TestRepositories.useLibrary(TestRepositories.templateRepoPath, true)
    }

    private fun compile(archetypeId: String): ArchLibArchetype {
        val compiler = ArchetypeLibraryCompiler()
        compiler.setupBuild(ArchetypeCompilerBuildArgs(ArchetypeEnv.libraries.currentLibrary, fromScratch = true))
        compiler.buildMatchingArtefacts(Regex.escape(archetypeId))
        compiler.finaliseBuild()
        val ara = ArchetypeEnv.libraries.currentLibrary.archetypeWithId(archetypeId)
        assertEquals(CompilationState.VALIDATED, ara.compilationState, ara.errors.statuses.toString())
        return ara
    }

    private fun definitionText(archetyped: Archetyped): String {
        val serialiser = Cadl2SyntaxSerialiser(archetyped, archetyped.defaultLanguage)
        CObjectVisitorIterator(archetyped.definition, serialiser).doAll()
        return serialiser.result.toString()
    }

    private fun assertDefinitionMatchesOriginal(ara: ArchLibArchetype, repoPath: File) {
        val id = ara.id.physicalId
        val original = File(originalShreddedDir(repoPath, id), DEFINITION_FILE).readText()
        assertNormalisedCadlEquals(original, definitionText(ara.safeDifferentialArchetyped), id)
    }

    /** Shred [adl] (the text of the archetype [archetypeId]) under [subDir] of [tempDir]; the shredded archetype's directory. */
    private fun reshred(adl: String, archetypeId: String, subDir: String = "reshredded"): File {
        val outDir = File(tempDir, subDir)
        val sourceFile = File(tempDir, "$archetypeId-$subDir.adls").also { it -> it.writeText(adl) }
        ArchetypeShredder.shred(sourceFile, outDir)
        return findShreddedDir(outDir, archetypeId) ?: fail("serialised $archetypeId could not be shredded:\n$adl")
    }

    private fun originalShreddedDir(repoPath: File, archetypeId: String): File =
        checkNotNull(findShreddedDir(TestRepositories.shreddedDir(repoPath), archetypeId)) { "no shredded form of $archetypeId" }

    private fun findShreddedDir(root: File, archetypeId: String): File? =
        root.walkTopDown().firstOrNull { it -> it.isFile && it.name == "id" && it.readText().trim() == archetypeId }?.parentFile

    /** Compare the shredded archetype directories: JSON files by content, cADL files by [normaliseCadl], others by text. */
    private fun assertShreddedDirsEqual(expectedDir: File, actualDir: File) {
        val expectedFiles = relativeFiles(expectedDir)
        assertEquals(expectedFiles, relativeFiles(actualDir), "files of ${expectedDir.path}")
        expectedFiles.forEach { relPath ->
            val expected = File(expectedDir, relPath).readText()
            val actual = File(actualDir, relPath).readText()
            when {
                relPath.endsWith(".json") ->
                    assertEquals(comparableJson(relPath, expected), comparableJson(relPath, actual), "$relPath of ${expectedDir.path}")
                relPath.endsWith(".cdl") ->
                    assertNormalisedCadlEquals(expected, actual, "$relPath of ${expectedDir.path}")
                else ->
                    assertEquals(expected.trim(), actual.trim(), "$relPath of ${expectedDir.path}")
            }
        }
    }

    /**
     * The JSON of the shredded file [relPath], without the items that the model doesn't keep:
     * in description details, `copyright` (not part of RESOURCE_DESCRIPTION_ITEM) and `language`
     * (the model uses the language key of the details, which some archetypes contradict, e.g.
     * `["zh"]` with language `zh-cn`).
     */
    private fun comparableJson(relPath: String, text: String): JsonElement {
        val json = MATERIALIZER_JSON.parseToJsonElement(text)
        return if (relPath.startsWith(DESCRIPTION_DETAILS_DIR) && json is JsonObject)
            JsonObject(json.filterKeys { it -> it !in UNMODELLED_DETAILS_KEYS })
        else
            json
    }

    private fun relativeFiles(dir: File): Set<String> =
        dir.walkTopDown().filter { it -> it.isFile }.map { it -> it.relativeTo(dir).path }.toSortedSet()

    private fun assertNormalisedCadlEquals(expected: String, actual: String, what: String) {
        val expectedNorm = normaliseCadl(expected)
        val actualNorm = normaliseCadl(actual)
        if (expectedNorm != actualNorm) {
            val pos = expectedNorm.zip(actualNorm).indexOfFirst { (e, a) -> e != a }.let { it -> if (it < 0) minOf(expectedNorm.length, actualNorm.length) else it }
            val from = (pos - 120).coerceAtLeast(0)
            fail("cADL of $what differs at $pos:\n  expected: ...${expectedNorm.substring(from, minOf(pos + 120, expectedNorm.length))}\n  actual:   ...${actualNorm.substring(from, minOf(pos + 120, actualNorm.length))}")
        }
    }

    /** [text] with comments removed, and all whitespace sequences reduced to single spaces. */
    private fun normaliseCadl(text: String): String =
        text.lines().joinToString(" ") { line -> stripComment(line) }.trim().split(WHITESPACE).joinToString(" ")

    /** [line] up to any `--` comment outside a string. */
    private fun stripComment(line: String): String {
        var inString = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '\\' && inString -> i++
                c == '"' -> inString = !inString
                !inString && c == '-' && line.startsWith("--", i) -> return line.substring(0, i)
            }
            i++
        }
        return line
    }

    companion object {
        private const val DEFINITION_FILE: String = "model/definition.cdl"
        private const val DESCRIPTION_DETAILS_DIR: String = "description/details/"

        private val UNMODELLED_DETAILS_KEYS: Set<String> = setOf("copyright", "language")

        private const val PROBLEM_DIAGNOSIS_ID: String = "openEHR-EHR-EVALUATION.problem_diagnosis.v1.1.1"
        private const val CERVIX_INSPECTION_ID: String = "openEHR-EHR-CLUSTER.exam-inspection-cervix.v0.0.1-alpha"
        private const val CLINICAL_INFO_ID: String = "openEHR-EHR-COMPOSITION.t_clinical_info_ds_sf.v1.0.0"

        private val WHITESPACE: Regex = Regex("\\s+")

        private val EXISTENCE: Regex = Regex("existence matches \\{")
    }
}
