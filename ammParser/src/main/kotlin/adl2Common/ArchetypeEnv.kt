package org.splashform.adl2Common

import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.archetypeCompiler.ArchetypeLibraryCompiler
import org.splashform.archetypeCompiler.ArchetypeLibraryExporter
import org.splashform.archetypeLibrary.ArchetypeLibraryGlobalIndex
import org.splashform.archetypeLibrary.ArchetypeLibraryInterfaces
import org.splashform.archetypeReporting.ArchetypeLibraryReporter
import org.splashform.archetypeRepository.ArchetypeRepositories
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.bmmModel.modelAccess.BmmModelAccess

object ArchetypeEnv {
    val repositoryInterfaces: ArchetypeRepositories = ArchetypeRepositories()
    val libraryInterfaces: ArchetypeLibraryInterfaces = ArchetypeLibraryInterfaces()
    val librariesGlobalIndex: ArchetypeLibraryGlobalIndex = ArchetypeLibraryGlobalIndex()

    val archetypeLibraryCompiler: ArchetypeLibraryCompiler by lazy { ArchetypeLibraryCompiler() }
    val archetypeLibraryExporter: ArchetypeLibraryExporter by lazy { ArchetypeLibraryExporter() }
    val archetypeLibraryReporter: ArchetypeLibraryReporter by lazy { ArchetypeLibraryReporter() }

    fun hasModelForArchetypeId(id: ArchetypeHrid): Boolean =
        BmmModelAccess.bmmModels.values.any { model -> model.hasClassDefinition(id.rmClass) }

    /** The RM model for [id]. Requires [hasModelForArchetypeId]. */
    fun modelForArchetypeId(id: ArchetypeHrid): BmmModel {
        require(hasModelForArchetypeId(id))
        return BmmModelAccess.bmmModels.values.first { model -> model.hasClassDefinition(id.rmClass) }
    }
}