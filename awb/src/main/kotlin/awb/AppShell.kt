package awb

import archetypeLibrary.ArchetypeEnv
import org.splashform.adl2Shredder.RepositoryShredder
import org.splashform.awb.AppConfig
import org.splashform.awb.AppConfig.CURRENT_LIBRARY_NAME
import org.splashform.awb.AppConfig.REFERENCE_MODELS
import org.splashform.awb.AppConfig.REPOSITORY_LOCATIONS
import org.splashform.awb.AppDefinitions.AWB_CFG_FILENAME
import org.splashform.awb.AwbAppSettings
import org.splashform.bmmCompiler.BmmCompiler
import org.splashform.grammarUtils.LogLevel
import org.splashform.grammarUtils.Logger
import org.splashform.grammarUtils.LoggerConfig
import java.io.File

object AppShell {

    fun initialise() {
        // set up logging, unless an embedding host has already installed a sink
        // (the IntelliJ BMML plugin routes this to its tool-window console)
        if (Logger.sink == null)
            LoggerConfig.autoDetect(LogLevel.entries.firstOrNull { it ->
                it.name.equals(AwbAppSettings.logging, ignoreCase = true)
            } ?: LogLevel.WARN)

        // Set up config file access
        // check if source directory actually valid
        val cfgFilePath = "${AwbAppSettings.cfgFileDir}${File.separator}$AWB_CFG_FILENAME"
        val cfgFileFile = File(cfgFilePath)
        if (!cfgFileFile.exists() || !cfgFileFile.isFile)
            throw IllegalArgumentException("Error: '$cfgFilePath' is not a valid config file")
        AppConfig.init(cfgFileFile)

        // read RMs, and also profiles
        if (AppConfig.hasPath(REFERENCE_MODELS)) {
            val rms = AppConfig.getStringMap(REFERENCE_MODELS)
            rms.values.forEach { path ->
                BmmCompiler.loadRepository(path)
            }
        } else
            throw RuntimeException("Error: '$cfgFilePath' does not contain $REFERENCE_MODELS (Map<String, String>)")

        // read archetype repositories - these are usually Git repository root points
        if (AppConfig.hasPath(REPOSITORY_LOCATIONS)) {
            val repos = AppConfig.getStringMap(REPOSITORY_LOCATIONS)
            repos.values.forEach { path ->
                Logger.trace{"========= READ repository at $path ========"}
                if (ArchetypeEnv.repositoryInterfaces.repositoryExistsAtPath(path))
                    ArchetypeEnv.repositoryInterfaces.extend(path)
                else
                    Logger.warn{"No repository found at $path ; check ${AppConfig.cfgFilePath}"}
            }
        } else
            throw RuntimeException("Error: '$cfgFilePath' does not contain $REPOSITORY_LOCATIONS (Map<String, String>)")

        // Repository and library interfaces should be set up by here
        if (AppConfig.hasPath(CURRENT_LIBRARY_NAME) &&
                !ArchetypeEnv.libraryInterfaces.has(AppConfig.getString(CURRENT_LIBRARY_NAME)))
            AppConfig.forgetPath(CURRENT_LIBRARY_NAME)

        // ---------------------------- shred the repos ----------------------------
        // iterate on repositories, and process those ones that have a /adl2 directory at the top;
        // this will become the src dir for the shredder; the output dir will be /adl2-shredded
        ArchetypeEnv.repositoryInterfaces.repositories.forEach { (key, repo) ->
            if (repo.hasLibraries) {
                println("\n\n================== repository $key =================\n")

                // TODO: shredding
                RepositoryShredder.shred(repo)
            }
        }

        // Build the full hierarchy (file-system and semantic trees) for every discovered library, not just whichever
        // one ends up current
        // TODO: when shredding implemented, we perform this part on the shredded area
        if (!ArchetypeEnv.libraryInterfaces.isEmpty) {
            if (!ArchetypeEnv.libraries.hasCurrentLibrary)
                ArchetypeEnv.libraries.currentLibraryName = ArchetypeEnv.libraryInterfaces.keys.first()
            ArchetypeEnv.libraries.populateAll()
        }

        // TODO: initialise terminology

    }


}