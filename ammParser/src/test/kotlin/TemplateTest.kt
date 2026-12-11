import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.aom2.model.archetype.RmOverlay
import org.splashform.aom2.model.archetype.RmVisibility
import org.splashform.aom2.model.archetype.VisibilityType
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.splashform.amm2Materializer.MATERIALIZER_JSON
import org.splashform.aom2.common.AmmDefinitions
import org.splashform.aom2.model.archetype.OperationalTemplate
import org.splashform.aom2.model.archetype.Template
import org.splashform.aom2.persistence.AomToDto
import org.splashform.aom2.persistence.DtoToAom
import org.splashform.aom2.model.archetype.TemplateOverlay
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CIterator
import org.splashform.aom2.model.constraint.CObject
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.ArchetypeLibraryCompiler
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.archetypeLibrary.ArchLibTemplateOverlay
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Templates, template overlays and operational templates (Task06): shredding, registration of
 * overlays in the library, compilation including phase 4 validation, and generation of
 * operational templates, on the templates of the `adl2_template` library of the external SPLASH
 * regression repository.
 */
class TemplateTest {

    @BeforeEach
    fun loadLibrary() {
        TestRepositories.registerTemplates()
        TestRepositories.useLibrary(TestRepositories.templateRepoPath, true)
    }

    // ---------------- Shredding ----------------

    @Test
    fun templateIsShreddedWithOverlays() {
        val templateDir = shreddedVersionDir(CLINICAL_INFO_ID)
        assertEquals(AmmDefinitions.ARTEFACT_TYPE_TEMPLATE, artefactType(templateDir))
        assertTrue(File(templateDir, "language.json").isFile)

        val overlayDirs = File(templateDir, "overlays").listFiles()?.filter { it -> it.isDirectory }?.sortedBy { it -> it.name } ?: emptyList()
        assertEquals(CLINICAL_INFO_OVERLAY_IDS.map { it -> it.substringBeforeLast(".v1.0.0") }, overlayDirs.map { it -> it.name })
        overlayDirs.forEach { overlayRootDir ->
            val overlayDir = File(overlayRootDir, "v1")
            assertEquals(AmmDefinitions.ARTEFACT_TYPE_TEMPLATE_OVERLAY, artefactType(overlayDir), overlayDir.path)
            assertTrue(File(overlayDir, "id").isFile, overlayDir.path)
            assertTrue(File(overlayDir, "model/definition.cdl").isFile, overlayDir.path)
            assertTrue(File(overlayDir, "terminology/term_definitions/en.json").isFile, overlayDir.path)
            assertFalse(File(overlayDir, "language.json").exists(), overlayDir.path)
            assertFalse(File(overlayDir, "description").exists(), overlayDir.path)
        }
    }

    // ---------------- Library ----------------

    @Test
    fun overlaysAreRegisteredInLibrary() {
        val library = ArchetypeEnv.libraries.currentLibrary
        val template = assertIs<ArchLibTemplate>(library.archetypeWithId(CLINICAL_INFO_ID))
        assertEquals(CLINICAL_INFO_OVERLAY_IDS, template.overlays.map { it -> it.id.physicalId })

        val overlay = assertIs<ArchLibTemplateOverlay>(library.archetypeWithId(CLINICAL_INFO_OVERLAY_IDS.first()))
        assertSame(template, overlay.template)
        assertEquals("openEHR-EHR-EVALUATION.adverse.v1.0.0", overlay.specialisationParent?.id?.physicalId)
        assertEquals("en", overlay.originalLanguage)
        assertEquals(4, library.templateCount)
    }

    // ---------------- Compilation ----------------

    @Test
    fun templateAndOverlaysCompile() {
        val template = compileTemplate(CLINICAL_INFO_ID)
        assertEquals(CompilationState.VALIDATED, template.compilationState, template.errors.statuses.toString())
        assertIs<Template>(template.safeDifferentialArchetyped)
        assertEquals(CLINICAL_INFO_OVERLAY_IDS, (template.safeDifferentialArchetyped as Template).overlays)
        assertIs<Template>(template.flatTemplate)

        template.overlays.forEach { overlay ->
            assertEquals(CompilationState.VALIDATED, overlay.compilationState, "${overlay.id.physicalId}: ${overlay.errors.statuses}")
            assertIs<TemplateOverlay>(overlay.safeDifferentialArchetyped)
        }
    }

    // ---------------- Operational templates ----------------

    @Test
    fun operationalTemplateIsGenerated() {
        val opt = compileTemplate(CLINICAL_INFO_ID).opt

        // the terminologies of all fillers, including those of the nested template t_patient_event_info_ds_sf
        assertTrue(opt.componentTerminologies.keys.containsAll(CLINICAL_INFO_OVERLAY_IDS + PATIENT_EVENT_INFO_ID), opt.componentTerminologies.keys.toString())
        assertTrue(opt.componentTerminologies.keys.containsAll(listOf("openEHR-EHR-ADMIN_ENTRY.t_patient_event_info_ds_sf-1.v1.0.0", "openEHR-EHR-ADMIN_ENTRY.t_patient_event_info_ds_sf-2.v1.0.0")))

        // the removed (prohibited) objects and attributes of the flat forms are not in the OPT
        CIterator(opt.definition).doAllOnEntry { node, _ ->
            if (node is CObject || node is CAttribute) assertTrue(!node.isProhibited, "prohibited node in the OPT: ${node.path}")
        }

        // every use_archetype node refers to a full archetype id, and has the filler's structure grafted in
        val cArchRoots = archetypeRoots(opt.definition)
        assertTrue(cArchRoots.isNotEmpty())
        cArchRoots.forEach { car ->
            assertTrue(car.archetypeRef.endsWith(".v1.0.0"), car.archetypeRef)
            assertTrue(car.hasAttributes || car.isProhibited, "${car.path} (${car.archetypeRef}) not expanded")
        }

        // an overlay constraint (ELEMENT[id11] occurrences matches {0} in t_clinical_info_ds_sf-1, which
        // removes the node in the flat overlay) is in the OPT
        val adverse = ArchetypeEnv.libraries.currentLibrary.archetypeWithId("openEHR-EHR-EVALUATION.adverse.v1.0.0").safeFlatArchetype
        assertTrue(adverse.hasPath("/data[id3]/items[id11]"))
        assertTrue(opt.hasPath("/content[id0.2]/data[id3]"))
        assertFalse(opt.hasPath("/content[id0.2]/data[id3]/items[id11]"))

        // OPT paths
        assertEquals("/content[Allergies & adverse reactions]", opt.annotatedPath("/content[id0.2]", "en", false))
        assertEquals("/content[id0.2]/data[id3:openEHR-EHR-EVALUATION.t_clinical_info_ds_sf-1.v1.0.0]", opt.optPath("/content[id0.2]/data[id3]"))
    }

    /**
     * An OPT is an archetyped artefact, not an authored resource: it has the adl_version,
     * rm_release, uid and build_uid of its template, no description or translations, and keeps
     * them through its ADL2 form and its DTO (JSON) form.
     */
    @Test
    fun operationalTemplateHasArtefactParts() {
        val template = compileTemplate(CLINICAL_INFO_ID)
        val opt = template.opt
        val flat = template.flatTemplate
        assertEquals(flat.rmRelease, opt.rmRelease)
        assertEquals(flat.uid, opt.uid)
        assertEquals(flat.buildUid, opt.buildUid)

        val header = template.serialiseOptAdl2().lineSequence().first()
        assertTrue(header.contains("rm_release=${opt.rmRelease}"), header)
        opt.uid?.let { it -> assertTrue(header.contains("uid=$it"), header) }
        // no original language, translations or description: just its languages
        val adl = template.serialiseOptAdl2()
        assertFalse(adl.lineSequence().any { it -> it.trim() == "description" })
        assertFalse(adl.contains("original_language"))
        assertTrue(adl.contains("languages = <" + opt.languagesAvailable.sorted().joinToString { it -> "[ISO_639-1::$it]" }), adl.substringBefore("definition"))
        val dto = AomToDto.archetype(opt) as org.splashform.aom2.persistence.OperationalTemplateDto
        assertEquals(null, dto.terminology.originalLanguage)
        assertTrue(dto.componentTerminologies.values.all { it -> it.originalLanguage == null })
        assertEquals("en", opt.defaultLanguage)

        val copy = assertIs<OperationalTemplate>(DtoToAom.archetype(AomToDto.archetype(opt), false))
        assertEquals(opt.adlVersion, copy.adlVersion)
        assertEquals(opt.rmRelease, copy.rmRelease)
        assertEquals(opt.uid, copy.uid)
        assertEquals(opt.buildUid, copy.buildUid)
        assertEquals(opt.annotations?.isEmpty() ?: true, copy.annotations?.isEmpty() ?: true)
        assertEquals(opt.componentTerminologies.keys, copy.componentTerminologies.keys)
    }

    /**
     * The rm_overlay settings of the template and of the overlays it includes are in the OPT, those
     * of an overlay at their paths from its root (`use_archetype` node) in the template.
     */
    @Test
    fun operationalTemplateHasRmOverlays() {
        val template = compileTemplate(CLINICAL_INFO_ID)
        val library = ArchetypeEnv.libraries.currentLibrary
        template.safeFlatArchetype.rmOverlay = RmOverlay().also { it ->
            it.rmVisibility["/content[id0.3]"] = RmVisibility(VisibilityType.HIDE, null)
        }
        library.archetypeWithId(CLINICAL_INFO_OVERLAY_IDS.first()).safeFlatArchetype.rmOverlay = RmOverlay().also { it ->
            it.rmVisibility["/data[id3]"] = RmVisibility(VisibilityType.SHOW, "local::at1")
            it.rmVisibility["/content[id0.3]"] = RmVisibility(VisibilityType.SHOW, null)
        }
        val rmOverlay = assertNotNull(template.opt.rmOverlay)
        assertEquals(RmVisibility(VisibilityType.HIDE, null), rmOverlay.rmVisibility["/content[id0.3]"])
        assertEquals(RmVisibility(VisibilityType.SHOW, "local::at1"), rmOverlay.rmVisibility["/content[id0.2]/data[id3]"])
        assertEquals(RmVisibility(VisibilityType.SHOW, null), rmOverlay.rmVisibility["/content[id0.2]/content[id0.3]"])
    }

    @Test
    fun nestedTemplatesAreExpanded() {
        val opt = compileTemplate(DISCHARGE_SUMMARY_ID).opt
        assertTrue(
            opt.componentTerminologies.keys.containsAll(listOf(CLINICAL_INFO_ID, PATIENT_ID, PATIENT_EVENT_INFO_ID) + CLINICAL_INFO_OVERLAY_IDS),
            opt.componentTerminologies.keys.toString()
        )
        val compositionRoot = archetypeRoots(opt.definition).first { it -> it.archetypeRef == CLINICAL_INFO_ID }
        assertTrue(archetypeRoots(compositionRoot).any { it -> it.archetypeRef == PATIENT_EVENT_INFO_ID && it.hasAttributes })
    }

    @Test
    fun operationalTemplateWithRmHasRmMultiplicities() {
        val opt = compileTemplate(CLINICAL_INFO_ID).optWithRm
        CIterator(opt.definition).doAllOnEntry { node, _ ->
            when {
                node is CAttribute -> assertTrue(node.existence != null, "no existence on ${node.path}")
                node is CObject && !(node is ArchetypeSlot && node.isClosed) -> assertTrue(node.occurrences != null, "no occurrences on ${node.path}")
            }
        }
    }

    // ---------------- Implementation ----------------

    private fun compileTemplate(templateId: String): ArchLibTemplate {
        val compiler = ArchetypeLibraryCompiler()
        compiler.setupBuild(ArchetypeCompilerBuildArgs(ArchetypeEnv.libraries.currentLibrary, fromScratch = true))
        compiler.buildMatchingArtefacts(Regex.escape(templateId))
        compiler.finaliseBuild()
        val template = assertIs<ArchLibTemplate>(ArchetypeEnv.libraries.currentLibrary.archetypeWithId(templateId))
        assertEquals(CompilationState.VALIDATED, template.compilationState, template.errors.statuses.toString())
        return template
    }

    /** The outermost [CArchetypeRoot]s below [root]. */
    private fun archetypeRoots(root: CComplexObject): List<CArchetypeRoot> {
        val result = mutableListOf<CArchetypeRoot>()
        CIterator(root).doAtSurface({ node, _ -> if (node is CArchetypeRoot && node !== root) result.add(node) }, { node -> node is CArchetypeRoot && node !== root })
        return result
    }

    private fun shreddedVersionDir(archetypeId: String): File =
        TestRepositories.shreddedDir(TestRepositories.templateRepoPath).walkTopDown()
            .first { it -> it.isFile && it.name == "id" && it.readText().trim() == archetypeId }
            .parentFile

    private fun artefactType(versionDir: File): String? =
        MATERIALIZER_JSON.parseToJsonElement(File(versionDir, "metadata.json").readText()).jsonObject["artefact_type"]?.jsonPrimitive?.content

    companion object {

        private const val CLINICAL_INFO_ID: String = "openEHR-EHR-COMPOSITION.t_clinical_info_ds_sf.v1.0.0"
        private const val PATIENT_EVENT_INFO_ID: String = "openEHR-EHR-SECTION.t_patient_event_info_ds_sf.v1.0.0"
        private const val PATIENT_ID: String = "openEHR-DEMOGRAPHIC-PERSON.t_patient_ds_sf.v1.0.0"
        private const val DISCHARGE_SUMMARY_ID: String = "openEHR-EHR_EXTRACT-EXTRACT.t_basic_discharge_summary_sf.v1.0.0"

        private val CLINICAL_INFO_OVERLAY_IDS: List<String> = (1..8).map { it -> "openEHR-EHR-EVALUATION.t_clinical_info_ds_sf-$it.v1.0.0" }
    }
}
