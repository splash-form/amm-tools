package awb

import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.awb.AppConfig
import org.splashform.awb.AppConfig.CURRENT_LIBRARY_NAME
import org.splashform.awb.AppConfig.REPOSITORY_LOCATIONS
import org.splashform.awb.AwbAppSettings
import org.splashform.bmmCompiler.BmmEnv
import org.splashform.grammarUtils.LogLevel
import org.splashform.grammarUtils.Logger
import org.splashform.grammarUtils.LoggerConfig
import org.splashform.grammarUtils.config.SplashConfig
import java.io.File

object AppShell {

    fun initialise() {
        // set up logging, unless an embedding host has already installed a sink
        // (the IntelliJ BMML plugin routes this to its tool-window console)
        if (Logger.sink == null)
            LoggerConfig.autoDetect(LogLevel.entries.firstOrNull { it ->
                it.name.equals(AwbAppSettings.logging, ignoreCase = true)
            } ?: LogLevel.WARN)

        // -------------------- Set up config file access --------------------
        // the config file of the SPLASH tools (while there is no default one, the legacy files are read)
        val cfgFileFile = AwbAppSettings.cfgFile?.let { it -> File(it) }?.let { it -> if (it.isDirectory) File(it, SplashConfig.DEFAULT_FILE.name) else it }
            ?: SplashConfig.DEFAULT_FILE
        val cfgFilePath = cfgFileFile.path
        if (cfgFileFile != SplashConfig.DEFAULT_FILE && !cfgFileFile.isFile)
            throw IllegalArgumentException("Error: '$cfgFilePath' is not a valid config file")
        AppConfig.init(cfgFileFile)

        // -------------------- read RMs: the reference models of the config file --------------------
        ArchetypeEnv.loadReferenceModels(cfgFileFile).forEach { it -> Logger.warn { it } }
        if (BmmEnv.bmmModels.isEmpty())
            throw RuntimeException("Error: no reference models loaded from $cfgFilePath (${BmmEnv.REFERENCE_MODELS})")

        // ---------- Read archetype libraries - each is a repository, usually a Git repository root point -----------
        if (AppConfig.hasPath(REPOSITORY_LOCATIONS)) {
            val repos = AppConfig.getStringMap(REPOSITORY_LOCATIONS)
            repos.values.forEach { path ->
                Logger.trace{"========= READ library at $path ========="}
                if (ArchetypeEnv.libraries.validCandidateLibrary(path))
                    // This will shred the library's legacy files.
                    ArchetypeEnv.libraries.extend(path)
                else
                    Logger.warn{"No valid archetype library found at $path, or a library with the same key is already loaded; check ${AppConfig.cfgFilePath}"}
            }
        } else
            throw RuntimeException("Error: '$cfgFilePath' does not contain $REPOSITORY_LOCATIONS (Map<String, String>)")

        // ---------- Library interfaces should be set up by here ----------
        val libraries = ArchetypeEnv.libraries
        if (AppConfig.hasPath(CURRENT_LIBRARY_NAME)) {
            val currentLibraryName = AppConfig.getString(CURRENT_LIBRARY_NAME)
            if (libraries.has(currentLibraryName))
                libraries.currentLibraryName = currentLibraryName
            else
                AppConfig.forgetPath(CURRENT_LIBRARY_NAME)
        }

        // Build the full hierarchy (file-system and semantic trees) of every library
        if (!libraries.isEmpty) {
            if (!libraries.hasCurrentLibrary)
                libraries.currentLibraryName = libraries.keys.first()
            libraries.populateAll()
        }

        // TODO: initialise terminology

    }


}