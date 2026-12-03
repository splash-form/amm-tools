import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.splashform.adl14Converter.Adl14Reader
import java.io.File
import kotlin.test.assertTrue

/** Reads every ADL 1.4 archetype of the Karolinska test repository (`adl14/`). */
class Adl14ReaderTest {

    @Test
    fun readsRepository() {
        val dir = File(Adl14TestRepositories.karolinskaRepoPath, "adl14")
        assumeTrue(dir.isDirectory, "no repository $dir")
        val files = dir.walkTopDown().filter { it -> it.isFile && it.extension == "adl" }.sorted().toList()
        val failures = files.mapNotNull { file ->
            val (source, errors) = Adl14Reader.readText(file.readText(), file.name)
            val missing = listOfNotNull(
                "language".takeIf { _ -> source.language == null },
                "description".takeIf { _ -> source.description == null },
                "definition".takeIf { _ -> source.definition == null },
                "ontology".takeIf { _ -> source.ontology == null })
            if (errors.hasErrors() || missing.isNotEmpty()) "${file.name}: missing $missing\n$errors" else null
        }
        val counts = sortedMapOf<String, Int>()
        files.forEach { file ->
            val (source, _) = Adl14Reader.readText(file.readText(), file.name)
            source.definition?.let { it -> countNodes(it, counts) }
        }
        println(counts)
        failures.take(10).forEach { it -> println(it) }
        println("${files.size - failures.size} of ${files.size} archetypes read")
        assertTrue(failures.isEmpty(), "${failures.size} archetypes not read")
    }
}

private fun countNodes(tree: org.antlr.v4.kotlinruntime.tree.ParseTree, counts: MutableMap<String, Int>) {
    val name = tree::class.simpleName ?: ""
    if (name in COUNTED) counts[name] = (counts[name] ?: 0) + 1
    if (tree is org.antlr.v4.kotlinruntime.tree.TerminalNode && tree.symbol.type == org.splashform.adl14Converter.generated.Cadl14Lexer.Tokens.TERM_CODE_CONSTRAINT)
        counts["TERM_CODE_CONSTRAINT"] = (counts["TERM_CODE_CONSTRAINT"] ?: 0) + 1
    for (i in 0 until tree.childCount) countNodes(tree.getChild(i)!!, counts)
}

private val COUNTED = setOf("CDomainTypeContext", "COrdinalContext", "OrdinalTermContext", "ArchetypeSlotContext",
    "CComplexObjectProxyContext", "CTerminologyCodeContext", "CComplexObjectContext", "CObjectTypeContext", "CArchetypeRootContext")

object Adl14TestRepositories {
    val karolinskaRepoPath: String = System.getProperty("user.home") + "/dev/karolinska/karolinska-models"
}
