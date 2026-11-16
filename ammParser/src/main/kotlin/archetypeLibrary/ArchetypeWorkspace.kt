package org.splashform.archetypeLibrary

/**
 * A workspace: a set of archetype [libraries] in use together, e.g. those of one project of an
 * IDE, where each project (= IDE window) would hold its own workspace (e.g. in a project-level
 * service). The libraries of different workspaces are independent of each other.
 *
 * The compiler, exporter and reporter are not part of a workspace: [ArchetypeLibraryInterface]
 * creates them for each operation on a library. The reference models (the repositories of
 * `BmmEnv`) are shared by all workspaces.
 */
class ArchetypeWorkspace {

    /** The archetype libraries (repositories) of this workspace, and the current one. */
    val libraries: ArchetypeLibraries = ArchetypeLibraries()
}
