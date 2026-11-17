import org.splashform.bmmCompiler.BmmEnv
import org.splashform.grammarUtils.LogLevel
import org.splashform.grammarUtils.LoggerConfig
import java.io.File

/**
 * Loads the real `openehr-bmm` RM/profile repository (a sibling checkout under `~/openEHR`) once
 * per test JVM, for tests that need reference models loaded — shredding (which skips archetypes
 * whose RM isn't known), materialisation and compilation.
 */
object TestReferenceModels {

    val bmmRepoPath: File = File(System.getProperty("user.home"), "openEHR/openehr-bmm")

    fun load() {
        LoggerConfig.autoDetect(LogLevel.WARN)
        if (BmmEnv.bmmModels.isNotEmpty()) return
        val repository = requireNotNull(BmmEnv.registerRepository("openehr", bmmRepoPath.absolutePath)) {
            "openehr-bmm sibling checkout not found at $bmmRepoPath"
        }
        repository.bmmCompiler.loadRepository()
        require(BmmEnv.bmmModels.isNotEmpty())
    }
}
