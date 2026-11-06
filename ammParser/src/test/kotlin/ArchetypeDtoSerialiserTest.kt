import org.junit.jupiter.api.Test
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.aom2.model.archetype.Archetype
import org.splashform.aom2.model.archetype.OperationalTemplate
import org.splashform.aom2.persistence.AomArchive
import org.splashform.aom2.persistence.AomForm
import org.splashform.aom2.persistence.AomFormat
import org.splashform.aom2.persistence.AomToDto
import org.splashform.aom2.persistence.ArchetypeDtoMaterialiser
import org.splashform.aom2.persistence.ArchetypeDtoSerialiser
import org.splashform.aom2.serialiser.ArchetypeAdl2Serialiser
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeCompiler.ExportForm
import org.splashform.archetypeCompiler.ExportSyntax
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchLibAuthoredArchetype
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.archetypeRepository.ArchetypeRepositoryInterface
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Generic serialisation of compiled archetypes (Task09): round trips through
 * [ArchetypeDtoSerialiser] and [ArchetypeDtoMaterialiser], checked by comparing the original and
 * materialised archetypes' ADL2 serialisations (the Task07 serialiser as oracle), their DTOs, and
 * their main derived structures (paths, codes, indexes).
 */
class ArchetypeDtoSerialiserTest {

    // ---------------- Single artefacts ----------------

    @Test
    fun archetypesRoundTripInSourceAndFlatForms() {
        useCkmLibrary()
        listOf(PROBLEM_DIAGNOSIS_ID, CERVIX_INSPECTION_ID).forEach { id ->
            val ara = compile(id)
            listOf(AomForm.SRC, AomForm.FLAT).forEach { form -> assertRoundTrips(ara, form, false) }
        }
    }

    @Test
    fun templateRoundTripsInAllFormsWithOverlays() {
        useTemplateLibrary()
        val template = assertIs<ArchLibTemplate>(compile(CLINICAL_INFO_ID))
        listOf(AomForm.SRC, AomForm.FLAT).forEach { form ->
            val archive = assertRoundTrips(template, form, false)
            assertEquals(template.overlays.size, archive.overlays.size)
            assertEquals(CLINICAL_INFO_OVERLAY_COUNT, archive.overlays.size)
        }
        listOf(false, true).forEach { includeRm ->
            val archive = assertRoundTrips(template, AomForm.OPT, includeRm)
            assertIs<OperationalTemplate>(archive.archetype)
            assertEquals(includeRm, archive.rmIncluded)
            assertTrue(archive.overlays.isEmpty())
        }
    }

    @Test
    fun serialisedFormUsesSnakeCaseTypeNames() {
        useTemplateLibrary()
        val template = compile(CLINICAL_INFO_ID)
        val json = template.serialiseDto(AomForm.SRC, AomFormat.JSON).toString(Charsets.UTF_8)
        listOf("Template", "Template_overlay", "C_archetype_root", "C_terminology_code").forEach { typeName ->
            assertTrue(json.contains("\"_type\": \"$typeName\""), "no $typeName")
        }
        assertTrue(json.contains("\"form\": \"src\""))
        assertTrue(json.contains("\"rm_attribute_name\""))
        assertFalse(json.contains("null"), "explicit nulls in output")
    }

    @Test
    fun rmIncludedOnlyInOptForm() {
        useTemplateLibrary()
        val template = compile(CLINICAL_INFO_ID)
        listOf(AomForm.SRC, AomForm.FLAT).forEach { form ->
            assertTrue(runCatching { template.serialiseDto(form, AomFormat.JSON, includeRm = true) }.isFailure, "includeRm accepted for $form")
        }
    }

    @Test
    fun nothingMaterialisedWithoutReferenceModel() {
        useCkmLibrary()
        val content = compile(PROBLEM_DIAGNOSIS_ID).serialiseDto(AomForm.FLAT, AomFormat.JSON)
        val errors = mutableListOf<String>()
        assertNull(ArchetypeDtoMaterialiser.materialise(content, AomFormat.JSON, { _ -> false }, { it -> errors.add(it) }))
        assertEquals(1, errors.size)
        assertTrue(errors.first().contains("no reference model"), errors.first())
    }

    // ---------------- Bulk ----------------

    /** Every valid archetype and template in the SPLASH repository round trips, in every form. */
    @Test
    fun allSplashArchetypesRoundTrip() {
        TestRepositories.registerSplash()
        val repoIf = ArchetypeEnv.repositoryInterfaces.item(TestRepositories.splashRepoPath.absolutePath)
        var count = 0
        var compileNanos = 0L
        var materialiseNanos = 0L
        repoIf.libraryInterfaces.keys.forEach { key ->
            ArchetypeEnv.librariesGlobalIndex.useLibrary(key, true)
            compileNanos += timed {
                val compiler = ArchetypeEnv.archetypeLibraryCompiler
                compiler.setupBuild(ArchetypeCompilerBuildArgs(fromScratch = true))
                compiler.buildAll()
            }
            ArchetypeEnv.librariesGlobalIndex.currentLibrary.doAllArchetypes { ara ->
                if (ara is ArchLibAuthoredArchetype && ara.isValid) {
                    listOf(AomForm.SRC, AomForm.FLAT).forEach { form ->
                        val content = ara.serialiseDto(form, AomFormat.JSON)
                        var archive: AomArchive? = null
                        materialiseNanos += timed { archive = materialise(content) }
                        assertMatches(ara, form, false, assertNotNull(archive, ara.id.physicalId))
                    }
                    if (ara is ArchLibTemplate)
                        assertRoundTrips(ara, AomForm.OPT, false)
                    count++
                }
            }
        }
        assertTrue(count > 150, "only $count archetypes round-tripped")
        println("DTO round trip: $count archetypes; compile ${compileNanos / 1_000_000} ms (all forms); " +
            "materialise ${materialiseNanos / 1_000_000} ms (source + flat)")
    }

    // ---------------- Export ----------------

    @Test
    fun repositoryExportsAsJson() {
        TestRepositories.registerSplash()
        val repoPath = TestRepositories.splashRepoPath.absolutePath
        listOf(false, true).forEach { includeRm ->
            val summary = ArchetypeEnv.repositoryInterfaces.export(repoPath, ExportForm.FLAT, ExportSyntax.JSON, includeRm)
            assertEquals(0, summary.failed, summary.toString())
            val genDir = ArchetypeRepositoryInterface.repositoryGeneratedDir(repoPath, includeRm, ExportSyntax.JSON)
            assertEquals(if (includeRm) ArchetypeRepositoryInterface.GENERATED_JSON_FILES_WITH_RM_DIR else ArchetypeRepositoryInterface.GENERATED_JSON_FILES_DIR, genDir.name)
            val files = genDir.walkTopDown().filter { it -> it.isFile && it.name.endsWith(".json") && !it.name.startsWith("_repo_lib") }.toList()
            assertEquals(summary.filesWritten, files.size)
            assertTrue(files.all { it -> it.name.endsWith(".flat.json") || it.name.endsWith(".opt.json") }, files.map { it -> it.name }.toString())

            val optFile = files.single { it -> it.name == "$CLINICAL_INFO_ID.opt.json" }
            val archive = assertNotNull(materialise(optFile.readBytes()))
            assertIs<OperationalTemplate>(archive.archetype)
            assertEquals(includeRm, archive.rmIncluded)
        }
    }

    // ---------------- Implementation ----------------

    /** Serialise [ara] in [form], materialise it again, and check the result; return the materialised archive. */
    private fun assertRoundTrips(ara: ArchLibArchetype, form: AomForm, includeRm: Boolean): AomArchive {
        val content = ara.serialiseDto(form, AomFormat.JSON, includeRm)
        val archive = assertNotNull(materialise(content), "${ara.id.physicalId} ($form) not materialised")
        assertMatches(ara, form, includeRm, archive)
        return archive
    }

    /** Check that [archive] matches the form [form] of [ara]. */
    private fun assertMatches(ara: ArchLibArchetype, form: AomForm, includeRm: Boolean, archive: AomArchive) {
        val what = "${ara.id.physicalId} ($form${if (includeRm) " with RM" else ""})"
        assertEquals(form, archive.form)
        assertTrue(archive.archetype.isValid)
        assertEquals(form == AomForm.SRC, archive.archetype.isDifferential, what)

        val original: Archetype = when (form) {
            AomForm.SRC -> ara.safeDifferentialArchetype
            AomForm.FLAT -> ara.safeFlatArchetype
            AomForm.OPT -> (ara as ArchLibTemplate).let { it -> if (includeRm) it.optWithRm else it.opt }
        }
        assertSameArchetype(original, archive.archetype, form, what)

        val originalOverlays: List<Archetype> = (ara as? ArchLibTemplate)?.takeIf { form != AomForm.OPT }?.overlays
            ?.map { it -> if (form == AomForm.SRC) it.safeDifferentialArchetype else it.safeFlatArchetype } ?: emptyList()
        assertEquals(originalOverlays.size, archive.overlays.size, what)
        originalOverlays.zip(archive.overlays).forEach { (orig, mat) -> assertSameArchetype(orig, mat, form, "$what overlay ${orig.archetypeId}") }
    }

    private fun assertSameArchetype(original: Archetype, materialised: Archetype, form: AomForm, what: String) {
        assertEquals(original::class, materialised::class, what)

        // the DTOs, i.e. all of the primary state, are the same
        assertEquals(AomToDto.archetype(original), AomToDto.archetype(materialised), "$what: DTOs differ")

        // ADL2 serialisation as oracle
        val serialiser = ArchetypeAdl2Serialiser()
        val lang = original.originalLanguage
        assertEquals(serialiser.serialise(original, lang), serialiser.serialise(materialised, lang), "$what: ADL2 differs")

        // derived structures
        assertEquals(original.allPaths, materialised.allPaths, "$what: paths differ")
        assertEquals(original.terminology.termCodes, materialised.terminology.termCodes, "$what: term codes differ")
        assertEquals(original.idCodesIndex.keys, materialised.idCodesIndex.keys, "$what: id codes index differs")
        assertEquals(original.valueCodesIndex.keys, materialised.valueCodesIndex.keys, "$what: value codes index differs")
        assertEquals(original.useNodeIndex.keys, materialised.useNodeIndex.keys, "$what: use node index differs")
        assertEquals(original.suppliersIndex.keys, materialised.suppliersIndex.keys, "$what: suppliers index differs")
        assertEquals(original.slotIndex.map { it -> it.path }, materialised.slotIndex.map { it -> it.path }, "$what: slot index differs")
        assertEquals(original.tupleParentIndex.map { it -> it.path }, materialised.tupleParentIndex.map { it -> it.path }, "$what: tuple index differs")
        assertEquals(original.highestAddedIdCode, materialised.highestAddedIdCode, "$what: highest added id code differs")
        if (form == AomForm.SRC)
            assertTrue(materialised.isDifferential)
    }

    private fun materialise(content: ByteArray): AomArchive? =
        ArchetypeDtoMaterialiser.materialise(content, AomFormat.JSON, { it -> ArchetypeEnv.hasModelForArchetypeId(it) }, { it -> println("materialisation error: $it") })

    private inline fun timed(action: () -> Unit): Long {
        val start = System.nanoTime()
        action()
        return System.nanoTime() - start
    }

    private fun useCkmLibrary() {
        TestRepositories.registerCkm()
        ArchetypeEnv.librariesGlobalIndex.useLibrary(CKM_LIBRARY_KEY, true)
    }

    private fun useTemplateLibrary() {
        TestRepositories.registerSplash()
        val repositoryInterface = ArchetypeEnv.repositoryInterfaces.item(TestRepositories.splashRepoPath.absolutePath)
        ArchetypeEnv.librariesGlobalIndex.useLibrary(repositoryInterface.libraryInterfaces.keys.first { it -> it.endsWith(TEMPLATE_LIBRARY_SUFFIX) }, true)
    }

    private fun compile(archetypeId: String): ArchLibArchetype {
        val compiler = ArchetypeEnv.archetypeLibraryCompiler
        compiler.setupBuild(ArchetypeCompilerBuildArgs(fromScratch = true))
        compiler.buildMatchingArtefacts(Regex.escape(archetypeId))
        compiler.finaliseBuild()
        val ara = ArchetypeEnv.librariesGlobalIndex.currentLibrary.archetypeWithId(archetypeId)
        assertEquals(CompilationState.VALIDATED, ara.compilationState, ara.errors.statuses.toString())
        return ara
    }

    companion object {
        private const val CKM_LIBRARY_KEY: String = "openEHR-CKM"
        private const val TEMPLATE_LIBRARY_SUFFIX: String = "adl2_template"

        private const val PROBLEM_DIAGNOSIS_ID: String = "openEHR-EHR-EVALUATION.problem_diagnosis.v1.1.1"
        private const val CERVIX_INSPECTION_ID: String = "openEHR-EHR-CLUSTER.exam-inspection-cervix.v0.0.1-alpha"
        private const val CLINICAL_INFO_ID: String = "openEHR-EHR-COMPOSITION.t_clinical_info_ds_sf.v1.0.0"
        private const val CLINICAL_INFO_OVERLAY_COUNT: Int = 8
    }
}
