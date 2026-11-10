package org.splashform.archetypeGraph

import org.splashform.archetypeReporting.TableReport

/** A set of knowledge graph tables generated together, e.g. a description and a relation table. */
abstract class KgExportProfile {

    abstract val name: String

    /** New tables of this profile, for [view]. */
    abstract fun tables(view: KgLibraryView): List<TableReport>
}

/**
 * The standard knowledge graph: a [KgDescriptionTable] of the terminal nodes, and a
 * [KgRelationTable] of specialisation, use, RM type and RM class inheritance relations.
 */
class StandardKgExportProfile : KgExportProfile() {

    override val name: String = "standard"

    override fun tables(view: KgLibraryView): List<TableReport> = listOf(
        KgDescriptionTable(view),
        KgRelationTable(view, listOf(SpecialisationRelations, UsesRelations, RmTypeRelations, BmmIsARelations()))
    )
}
