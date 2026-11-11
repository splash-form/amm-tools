package org.splashform.adl2Common

import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.archetypeLibrary.ArchetypeLibraries
import org.splashform.archetypeLibrary.ArchetypeWorkspace
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.bmmModel.modelAccess.BmmModelAccess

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

    fun hasModelForArchetypeId(id: ArchetypeHrid): Boolean =
        BmmModelAccess.bmmModels.values.any { model -> model.hasClassDefinition(id.rmClass) }

    /** The RM model for [id]. Requires [hasModelForArchetypeId]. */
    fun modelForArchetypeId(id: ArchetypeHrid): BmmModel {
        require(hasModelForArchetypeId(id))
        return BmmModelAccess.bmmModels.values.first { model -> model.hasClassDefinition(id.rmClass) }
    }
}
