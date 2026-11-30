import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestMethodOrder
import org.splashform.adl14Converter.Adl14ArchetypeConverter
import org.splashform.adl14Converter.Adl14Conversion
import org.splashform.adl14Converter.Adl14Source
import org.splashform.adl14Converter.Adl14Reader
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.bmmCompiler.BmmEnv
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.ArchetypeLibraryCompiler
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeLibrary.ArchetypeLibraryInterface
import org.splashform.grammarUtils.LogLevel
import org.splashform.terminology.TerminologyEnv
import java.io.File
import kotlin.test.assertTrue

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
        val sourceDir = File(repo, "adl14")
        assumeTrue(sourceDir.isDirectory, "no repository $sourceDir")
        loadReferenceModels()
        val targetDir = File(repo, "adl2")
        targetDir.deleteRecursively()

        val files = sourceDir.walkTopDown().filter { it -> it.isFile && it.extension == "adl" }.sorted().toList()
        val failures = mutableListOf<String>()
        val warnings = sortedMapOf<String, Int>()
        val sources = linkedMapOf<String, Pair<File, Adl14Source>>()
        files.forEach { file ->
            val (source, errors) = Adl14Reader.readText(file.readText(), file.name)
            if (errors.hasErrors()) failures.add("${file.name}: not read") else sources[source.archetypeId] = Pair(file, source)
        }

        // parents first
        val conversions = mutableMapOf<String, Adl14Conversion>()
        fun conversion(id: String): Adl14Conversion? = conversions[id] ?: sources[id]?.let { (_, source) ->
            val parent = source.parentId?.let { it -> conversion(it) }
            val rmModel = ArchetypeEnv.modelForArchetypeId(ArchetypeHrid.makeFromString("$id.0.0"))
            Adl14ArchetypeConverter(rmModel, TerminologyEnv.availableAccess).convert(source, parent).also { it -> conversions[id] = it }
        }

        var converted = 0
        var specialised = 0
        sources.forEach { (id, pair) ->
            val (file, source) = pair
            val conversion = conversion(id) ?: return@forEach
            conversion.messages.messages.filter { it -> !it.isError }.forEach { it ->
                val key = it.text.replace(Regex("""[0-9]+"""), "N").take(80)
                warnings[key] = (warnings[key] ?: 0) + 1
            }
            val text = conversion.legacyAdl2()
            if (text == null || conversion.messages.hasErrors) {
                failures.add("${file.name}: ${conversion.messages.messages.filter { it -> it.isError }.take(3)}")
                return@forEach
            }
            val relativeDir = file.parentFile.relativeTo(sourceDir)
            val target = File(File(targetDir, relativeDir.path), conversion.archetype!!.archetypeId.physicalId + ".adls")
            target.parentFile.mkdirs()
            target.writeText(text)
            converted++
            if (source.parentId != null) specialised++
        }
        warnings.forEach { (text, count) -> println("$count x $text") }
        failures.take(20).forEach { it -> println(it) }
        println("$converted converted ($specialised specialised), ${failures.size} failed, of ${files.size}")
        // 3 children whose parents are missing; reference_sequence.v1, whose root code is at0018;
        // person_name-individual_provider.v0, diverging from its parent
        assertTrue(failures.size <= EXPECTED_FAILURES, "${failures.size} archetypes not converted")
    }

    /** Compiles the library converted by [convertsRepository] (ADL 1.4-coded, so its codes are converted when shredded). */
    @Test
    @Order(2)
    fun compilesConvertedRepository() {
        val repo = File(Adl14TestRepositories.karolinskaRepoPath)
        assumeTrue(File(repo, "adl2").isDirectory, "no converted repository $repo")
        loadReferenceModels()
        markAdl14Coded(repo)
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
        val libraryIds = mutableSetOf<String>()
        library.doAllArchetypes { ara -> libraryIds.add(ara.id.physicalId) }
        val fileIds = File(repo, "adl2").walkTopDown().filter { it -> it.extension == "adls" }.map { it -> it.nameWithoutExtension }.toSet()
        (fileIds - libraryIds).forEach { it -> println("not in the library: $it") }
        println("Karolinska: $validCount of ${library.archetypeCount} archetypes valid")
        assertTrue(validCount >= MIN_VALID, "only $validCount archetypes valid (minimum $MIN_VALID)")
    }

    /** Add `"id_coding": "adl14"` to the library definition of [repo], if not there. */
    private fun markAdl14Coded(repo: File) {
        val file = File(repo, "_repo.json")
        val text = file.readText()
        if (!text.contains("\"id_coding\""))
            file.writeText(text.trimEnd().removeSuffix("}").trimEnd() + ",\n    \"id_coding\": \"adl14\"\n}\n")
    }

    private companion object {
        const val EXPECTED_FAILURES: Int = 5

        /** All but individual_credentials (VACMCO) and composition_metadata_tc (VDTE), errors of their sources. */
        const val MIN_VALID: Int = 687
    }

    private fun loadReferenceModels() {
        if (BmmEnv.bmmModels.isNotEmpty()) return
        val repository = requireNotNull(BmmEnv.registerRepository("openehr", File(System.getProperty("user.home"), "openEHR/openehr-bmm").absolutePath))
        repository.bmmCompiler.loadRepository()
    }
}
