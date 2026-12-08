package org.splashform.adl2Common

import org.splashform.bmmCompiler.BmmEnv
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.archetypeLibrary.ArchetypeLibraries
import org.splashform.archetypeLibrary.ArchetypeWorkspace
import org.splashform.bmmModel.metaModel.model.BmmModel
import java.io.File

/**
 * Application-wide archetype environment: the default [workspace], for applications that use a
 * single one (e.g. the archetype workbench), and access to the reference models loaded.
 */
object ArchetypeEnv {

    /** The default workspace. */
    val workspace: ArchetypeWorkspace = ArchetypeWorkspace()

    /** The archetype libraries of the default [workspace], and the current one. */
    val libraries: ArchetypeLibraries
        get() = workspace.libraries

    /**
     * Load the reference models: the BMM repositories of the config file [configFile] of the
     * SPLASH tools (see [BmmEnv.readConfig]), each compiled (unless compiled already). Returns the problems found:
     * why the file could not be read, the reference models that are not directories, those whose
     * repository could not be compiled; empty if none.
     */
    fun loadReferenceModels(configFile: File = BmmEnv.DEFAULT_CONFIG_FILE): List<String> {
        val configError = BmmEnv.readConfig(configFile)
        val failed = BmmEnv.bmmRepositories.values.distinct()
            .filter { it -> it.bmmModels.isEmpty() }
            .mapNotNull { repository ->
                repository.clear()
                repository.bmmCompiler.loadRepository()
                if (repository.bmmCompiler.phaseFailed) "${repository.key}: ${repository.absSrcRepoDir.path} does not contain a valid BMM repository" else null
            }
        return listOfNotNull(configError) + failed
    }

    fun hasModelForArchetypeId(id: ArchetypeHrid): Boolean =
        BmmEnv.bmmModels.any { model -> model.hasClassDefinition(id.rmClass) }

    /** The RM model for [id]. Requires [hasModelForArchetypeId]. */
    fun modelForArchetypeId(id: ArchetypeHrid): BmmModel {
        require(hasModelForArchetypeId(id))
        return BmmEnv.bmmModels.first { model -> model.hasClassDefinition(id.rmClass) }
    }
}
