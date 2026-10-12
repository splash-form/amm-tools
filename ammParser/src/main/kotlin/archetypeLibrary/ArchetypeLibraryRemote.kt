package org.splashform.archetypeLibrary

import kotlinx.serialization.Serializable

/** Part of [ArchetypeLibraryDefinition] recording a remote copy's origin, if any. Converted from the Eiffel `ARCHETYPE_LIBRARY_REMOTE`. */
@Serializable
data class ArchetypeLibraryRemote(
    val url: String = "",
    val custodian: String = ""
)
