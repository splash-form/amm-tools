package archetypeLibrary

import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.archetypeCompiler.ArchetypeCompiler
import org.splashform.archetypeCompiler.ArchetypeExporter
import org.splashform.archetypeLibrary.ArchetypeLibraryInterfaces
import org.splashform.archetypeLibrary.ArchetypeRepositoryInterfaces
import org.splashform.archetypeLibrary.ArchetypeLibraries
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.bmmModel.modelAccess.BmmModelAccess

object ArchetypeEnv {
    val repositoryInterfaces: ArchetypeRepositoryInterfaces = ArchetypeRepositoryInterfaces()
    val libraryInterfaces: ArchetypeLibraryInterfaces = ArchetypeLibraryInterfaces()
    val libraries: ArchetypeLibraries = ArchetypeLibraries()

    val archetypeCompiler: ArchetypeCompiler by lazy { ArchetypeCompiler() }
    val archetypeExporter: ArchetypeExporter by lazy { ArchetypeExporter() }

    fun hasModelForArchetypeId(id: ArchetypeHrid): Boolean =
        BmmModelAccess.bmmModels.values.any { model -> model.hasClassDefinition(id.rmClass) }

    /** The RM model for [id]. Requires [hasModelForArchetypeId]. */
    fun modelForArchetypeId(id: ArchetypeHrid): BmmModel {
        require(hasModelForArchetypeId(id))
        return BmmModelAccess.bmmModels.values.first { model -> model.hasClassDefinition(id.rmClass) }
    }
}