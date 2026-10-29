package org.splashform.archetypeCompiler

import archetypeLibrary.ArchetypeEnv
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchetypeLibrary
import org.splashform.grammarUtils.compilerUtils.BuildManager
import java.io.File

/**
 * Build-setup arguments for [ArchetypeLibraryExporter]. Converted from Eiffel's
 * `TUPLE[export_dir, syntax: STRING; export_flat, export_with_rm, opts_only: BOOLEAN]`.
 */
data class ArchetypeExporterBuildArgs(
    val exportDir: String,
    val syntax: String,
    val exportFlat: Boolean,
    val exportWithRm: Boolean,
    val optsOnly: Boolean
)

/**
 * Archetype exporter interface. This object knows how to export a system of archetypes found in
 * the current [ArchetypeLibrary]. Converted from the Eiffel `ARCHETYPE_EXPORTER`.
 *
 * As with [ArchetypeLibraryCompiler], the Eiffel original's per-archetype work (`process_archetype`)
 * can't be ported with real behaviour yet: it dispatches on `{ARCH_LIB_TEMPLATE}`/
 * `{ARCH_LIB_AUTHORED_ARCHETYPE}` and their `is_valid`/`save_opt_as`/`save_flat_as`/
 * `save_differential_as` — none of which exist (no template subtype, no compile state, no
 * serialiser at all yet). [processArchetype] keeps the convertible outer shell (the interrupted
 * check and progress update) and marks where the real dispatch/serialisation plugs in, the same
 * way [ArchetypeLibraryCompiler.buildArchetype] does — see that class's own doc for the general rationale.
 *
 * [validSetupArgs] drops the Eiffel original's `has_serialiser_format(args.syntax)` check (the
 * `SHARED_ARCHETYPE_SERIALISERS` registry it queries doesn't exist either); it still creates and
 * checks the export directory, which is a pure file-system concern and fully convertible.
 *
 * The exception-handling `rescue`/`retry` around the (currently absent) save calls is omitted for
 * the same reason as in [ArchetypeLibraryCompiler]: nothing here can yet throw.
 */
class ArchetypeLibraryExporter : BuildManager<ArchLibArchetype>() {

    // ------------ Build State ------------

    /** Export directory. */
    private var outputDir: String = ""

    /** Syntax to export in. */
    private var syntax: String = ""

    /** True if exporting flat-form archetypes. */
    private var exportFlat: Boolean = false

    /** True if exporting flat form with the RM included. */
    private var exportWithRm: Boolean = false

    /** True if we only want templates. */
    private var optsOnly: Boolean = false

    // ------------ Commands ------------

    override fun buildArtefact(artefact: ArchLibArchetype) {
        processArchetype(artefact)
    }

    // ------------ Commands (BuildManager hooks) ------------

    override fun doSetupBuild(args: Any) {
        val exportArgs = args as ArchetypeExporterBuildArgs
        outputDir = exportArgs.exportDir
        syntax = exportArgs.syntax
        exportFlat = exportArgs.exportFlat
        exportWithRm = exportArgs.exportWithRm
        optsOnly = exportArgs.optsOnly

        artefactCount = currentLibrary.archetypeCount
    }

    override fun validSetupArgs(args: Any): Boolean {
        val exportArgs = args as ArchetypeExporterBuildArgs
        val dir = File(exportArgs.exportDir)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        // TODO: once a serialiser registry exists, also require
        // SharedArchetypeSerialisers.hasSerialiserFormat(exportArgs.syntax)
        return dir.isDirectory
    }

    override fun doBuildAll() {
        val root = currentLibrary.libraryAccess.source.itemTree
        currentLibrary.doArchetypes(root) { ara -> processArchetype(ara) }
    }

    override fun consoleStartProgressMessage(): String = "Exporting archetypes as $syntax to $outputDir"

    override fun consoleFinishProgressMessage(): String = "Finished exporting archetypes"

    override fun consoleInterruptedMessage(): String = "Archetype export interrupted"

    // ------------ Implementation ------------

    private val currentLibrary: ArchetypeLibrary
        get() = ArchetypeEnv.libraries.currentLibrary

    /**
     * Generate serialised output under [outputDir] from [ara].
     *
     * Not converted beyond this shell — see this class's own doc.
     */
    private fun processArchetype(ara: ArchLibArchetype) {
        if (!isInterrupted) {
            // TODO: once a template subtype, compile state (`isValid`), and a serialiser exist,
            // port the Eiffel original's dispatch here:
            //   if opts_only then
            //       if attached {ARCH_LIB_TEMPLATE} ara as ara_tpl and then ara_tpl.is_valid then
            //           filename := file_system.pathname(output_dir, ara.id.as_filename) + ext
            //           ara_tpl.save_opt_as(filename, syntax, export_with_rm)
            //       end
            //   elseif attached {ARCH_LIB_AUTHORED_ARCHETYPE} ara as auth_ara and then auth_ara.is_valid then
            //       filename := file_system.pathname(output_dir, ara.id.as_filename) + ext
            //       if export_flat then auth_ara.save_flat_as(filename, syntax, export_with_rm)
            //       else auth_ara.save_differential_as(filename, syntax) end
            //   end
            updateProgress()
        }
    }
}
