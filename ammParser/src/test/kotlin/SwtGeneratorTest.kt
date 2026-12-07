import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Test
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.ArchetypeLibraryCompiler
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeCompiler.ExportOutput
import org.splashform.archetypeLibrary.ArchLibTemplate
import org.splashform.swt.SwtGenerator
import org.splashform.swt.SwtRmAttributes
import org.splashform.swt.SwtWriter
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Checks the SPLASH web template generator ([SwtGenerator]): the ids of path elements, and, for
 * every validated template of the karolinska-models and SPLASH template libraries, in each choice of RM
 * attributes, that the same swt is generated each time, that its paths start with its root id,
 * and that its flat and structured forms have the same values; and that the generator names no
 * RM class.
 */
class SwtGeneratorTest {

    @Test
    fun nodeIds() {
        mapOf(
            "Blood Pressure" to "blood_pressure",
            "Any event" to "any_event",
            "Systolic (mm[Hg])" to "systolic_mm_hg",
            "  __x--y.z__ " to "x--y.z",
            "Größe" to "größe",
            "123 abc" to "a123_abc",
            "()" to "id"
        ).forEach { (text, expected) -> assertEquals(expected, SwtGenerator.nodeId(text), text) }
    }

    @Test
    fun noRmClassNames() {
        // the generator works the same way for any RM: no openEHR class name in its source
        val source = File("src/main/kotlin/swt/SwtGenerator.kt").readText()
        listOf("COMPOSITION", "OBSERVATION", "ELEMENT", "CLUSTER", "HISTORY", "ITEM_TREE", "DV_", "CODE_PHRASE", "LOCATABLE", "PARTY_")
            .forEach { it -> assertTrue(it !in source.lines().filter { line -> !line.trim().startsWith("*") && !line.trim().startsWith("//") }.joinToString("\n"), it) }
    }

    @Test
    fun karolinskaTemplates() {
        templates(KAROLINSKA_REPO_PATH) {
            TestReferenceModels.load()
            val libraries = ArchetypeEnv.libraries
            if (!libraries.hasPath(KAROLINSKA_REPO_PATH.absolutePath))
                libraries.extend(KAROLINSKA_REPO_PATH.absolutePath)
        }
    }

    @Test
    fun splashTemplates() {
        templates(TestRepositories.templateRepoPath, TestRepositories::registerTemplates)
        // the exports: a file of each form per template, in gen/swt/opt
        val repoPath = TestRepositories.templateRepoPath
        if (!repoPath.isDirectory)
            return
        val summary = TestRepositories.libraryInterface(repoPath).export(listOf(ExportOutput.SWT_FLAT, ExportOutput.SWT_STRUCTURED))
        val dir = File(repoPath, "gen/swt/opt")
        val files = dir.walkTopDown().filter { it -> it.isFile }.map { it -> it.name }.toList()
        assertTrue(files.any { it -> it.endsWith(".swt.flat.json") } && files.any { it -> it.endsWith(".swt.structured.json") }, files.toString())
        assertEquals(summary.filesWritten, files.size, files.toString())
    }

    // ---------------- Implementation ----------------

    private fun templates(repoPath: File, register: () -> Unit) {
        if (!repoPath.isDirectory)
            return
        register()
        val library = TestRepositories.useLibrary(repoPath, false)
        val compiler = ArchetypeLibraryCompiler()
        compiler.setupBuild(ArchetypeCompilerBuildArgs(library, fromScratch = true))
        compiler.buildAll()
        val templates = mutableListOf<ArchLibTemplate>()
        library.doAllArchetypes { it -> if (it is ArchLibTemplate && it.compilationState == CompilationState.VALIDATED) templates.add(it) }
        assertTrue(templates.isNotEmpty(), "no validated templates in ${repoPath.name}")
        println("SWT ${repoPath.name}: ${templates.size} templates")
        val problems = templates.flatMap { template ->
            SwtRmAttributes.entries.mapNotNull { choice ->
                runCatching { check(template, choice) }.exceptionOrNull()?.let { it -> "${template.id.physicalId} ($choice): ${it.message}" }
            }
        }
        // the depth limit: no path deeper, the elements left out counted
        templates.first().let { it ->
            val limited = SwtGenerator(it.opt, it.refModel, "en", SwtRmAttributes.MANDATORY, maxPathDepth = 3)
            val keys = SwtWriter.flat(limited.generate()).keys
            assertTrue(keys.all { k -> k.split('/').size <= 3 } && limited.pathsTruncated > 0, "depth limit: ${limited.pathsTruncated}, $keys")
        }
        val deepest = templates.maxOf { it ->
            SwtWriter.flat(SwtGenerator(it.opt, it.refModel, "en", SwtRmAttributes.ALL).generate()).keys.maxOfOrNull { k -> k.split('/').size } ?: 0
        }
        val truncated = templates.sumOf { it -> SwtGenerator(it.opt, it.refModel, "en", SwtRmAttributes.ALL).also { g -> g.generate() }.pathsTruncated }
        println("SWT ${repoPath.name}: deepest path $deepest segments; $truncated elements left out")
        assertTrue(problems.isEmpty(), "${problems.size} problems in ${templates.size} templates:\n" + problems.take(20).joinToString("\n"))
    }

    private fun check(template: ArchLibTemplate, choice: SwtRmAttributes) {
        fun generate() = SwtGenerator(template.opt, template.refModel, "en", choice).generate()
        val root = generate()
        val flat = SwtWriter.flat(root)
        assertEquals(flat, SwtWriter.flat(generate()), "not the same each time")
        assertTrue(flat.isNotEmpty(), "empty")
        // the values of non-atomic builtin types with an as_string function (e.g. CODE_PHRASE) are strings
        flat.entries.firstOrNull { (path, value) -> path.endsWith(".language") && value !is JsonPrimitive }?.let { it -> throw AssertionError("not a string: $it") }
        // no path deeper than the limit
        flat.keys.firstOrNull { it -> it.split('/').size > SwtGenerator.MAX_PATH_DEPTH }?.let { it -> throw AssertionError("path deeper than ${SwtGenerator.MAX_PATH_DEPTH}: $it") }
        val rootId = "${template.id.conceptId}.v${template.id.majorVersion}"
        flat.keys.firstOrNull { it -> !it.startsWith(rootId) }?.let { it -> throw AssertionError("path not from the root $rootId: $it") }
        // the flat values, without the instance indexes, are those of the structured form
        val structured = SwtWriter.structured(root)
        assertEquals(flat.mapKeys { (path, _) -> path.replace(Regex(":0(?=/|\\.|$)"), "") }, flatOf(structured), "flat and structured differ")
    }

    /** The values of the [structured] form by path, without instance indexes. */
    private fun flatOf(structured: JsonObject): Map<String, JsonElement> {
        val result = linkedMapOf<String, JsonElement>()
        fun walk(path: String, content: JsonElement) {
            when (content) {
                is JsonObject -> content.forEach { (key, value) ->
                    when {
                        key.startsWith(SwtGenerator.SUFFIX_SEPARATOR) -> result["$path$key"] = value
                        else -> (value as JsonArray).forEach { it -> walk("$path/$key", it) }
                    }
                }
                else -> result[path] = content
            }
        }
        structured.forEach { (key, value) -> walk(key, value) }
        return result
    }

    companion object {
        /** The repository of the templates converted from OET and Archetype Designer templates. */
        val KAROLINSKA_REPO_PATH: File = File(System.getProperty("user.home"), "dev/karolinska/karolinska-models")
    }
}
