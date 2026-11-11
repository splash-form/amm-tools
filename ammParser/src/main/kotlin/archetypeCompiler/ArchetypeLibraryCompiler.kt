package org.splashform.archetypeCompiler

import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchetypeLibrary
import org.splashform.grammarUtils.compilerUtils.BuildManager
import org.splashform.grammarUtils.logger.CompilerOptions
import java.util.regex.PatternSyntaxException

/**
 * Build-setup arguments for [ArchetypeLibraryCompiler]: the [library] to compile, and whether to
 * compile it [fromScratch]. Converted from Eiffel's `TUPLE[from_scratch: BOOLEAN]`, with the
 * library added (the Eiffel original compiles the current library).
 */
data class ArchetypeCompilerBuildArgs(val library: ArchetypeLibrary, val fromScratch: Boolean)

/**
 * Archetype compiler interface. This object knows how to compile a system of archetypes found in
 * an [ArchetypeLibrary], the one given at build setup ([ArchetypeCompilerBuildArgs.library]).
 * Converted from the Eiffel `ARCHETYPE_COMPILER`, which compiles the current library, and is
 * shared. Here a compiler holds only the state of a compile run, so a new one can be created for
 * each run (as [org.splashform.archetypeLibrary.ArchetypeLibraryInterface] does).
 *
 * Per-archetype compilation is done by each [ArchLibArchetype]'s own state machine
 * ([ArchLibArchetype.compile]); [buildArchetype] drives it, including the two-phase handshake
 * with suppliers ([ArchLibArchetype.signalSuppliersCompiled]), and logs each archetype's
 * accumulated errors once it can go no further.
 *
 * Not converted: the Eiffel original's exception-handling `rescue`/`retry` around the compile
 * call (exceptions are caught by [ArchLibArchetype.compile] itself), its
 * `global_error_reporting_level = Error_type_debug` branches (a GUI app-settings concern —
 * `SHARED_ADL_APP_RESOURCES.compiler_quiet`/debug-logging toggle), and the
 * `update_compilation_status` agent (dead in the Eiffel original, its one call site already
 * commented out there).
 *
 * [checkFileSystemCurrency] only handles the rebuild-from-scratch case: the source-edited case
 * depends on source-change detection on the shredded form (not yet developed), and on
 * `ArchetypeLibrary.renameArchetype` (an editing-workflow command; [ArchetypeLibrary] is
 * deliberately a read-only catalogue for now — see its own doc).
 *
 * [notifyBuildActivity] is not overridden (unlike the Eiffel original, which delegates to
 * `current_library.notify_compile_activity`): no such notification method exists yet on
 * [ArchetypeLibrary], and [BuildManager]'s default is already a no-op.
 */
class ArchetypeLibraryCompiler : BuildManager<ArchLibArchetype>() {

    // ------------ Notifications ------------

    private lateinit var archetypeVisualUpdateAgent: (ArchLibArchetype) -> Unit

    /**
     * Set [archetypeVisualUpdateAgent] to [agent] — called whenever an archetype compilation is
     * attempted; can be used to drive GUI updates.
     */
    fun setArchetypeVisualUpdateAgent(agent: (ArchLibArchetype) -> Unit) {
        archetypeVisualUpdateAgent = agent
    }

    private fun callArchetypeVisualUpdateAgent(ara: ArchLibArchetype) {
        if (::archetypeVisualUpdateAgent.isInitialized)
            archetypeVisualUpdateAgent(ara)
    }

    // ------------ Commands ------------

    /** Top entry point into a compile run. */
    override fun buildArtefact(artefact: ArchLibArchetype) {
        runList.clear()
        buildLineage(artefact, 0)
    }

    /** Top entry point into a compile run for archetypes whose id matches [idRegex]. */
    fun buildMatchingArtefacts(idRegex: String) {
        val regex = try {
            Regex(idRegex, RegexOption.IGNORE_CASE)
        } catch (e: PatternSyntaxException) {
            callConsoleUpdateAgent("Invalid archetype id pattern: $idRegex")
            return
        }
        runList.clear()
        library.doAllArchetypes { ara ->
            if (regex.containsMatchIn(ara.qualifiedName))
                buildLineage(ara, 0)
        }
    }

    // ------------ Build State ------------

    /** Library being compiled, set at build setup. */
    private lateinit var library: ArchetypeLibrary

    /** Build parameter indicating to rebuild all archetypes from scratch. */
    private var fromScratch: Boolean = false

    /** Archetypes attempted in the current compile run. */
    private val runList: LinkedHashSet<ArchLibArchetype> = LinkedHashSet()

    // ------------ Commands (BuildManager hooks) ------------

    override fun consoleStartProgressMessage(): String = "Building archetype system"

    override fun consoleFinishProgressMessage(): String =
        "Finished building archetype system (${library.archetypeCount} archetypes)"

    override fun consoleInterruptedMessage(): String = "Archetype build interrupted"

    override fun doSetupBuild(args: Any) {
        val compilerArgs = args as ArchetypeCompilerBuildArgs
        library = compilerArgs.library
        fromScratch = compilerArgs.fromScratch
        artefactCount = library.archetypeCount
    }

    override fun doBuildAll() {
        runList.clear()
        library.doAllArchetypes { ara -> checkFileSystemCurrency(ara) }
        library.doAllArchetypes { ara -> buildArchetype(ara, 0) }
    }

    // ------------ Implementation ------------

    /**
     * Check [ara] for anything that would require recompilation: editing changes (including
     * anything that might cause reparenting), or a user request to start from scratch.
     *
     * Only the from-scratch case is converted — see this class's own doc.
     */
    private fun checkFileSystemCurrency(ara: ArchLibArchetype) {
        if (!isInterrupted && ara.compileAttempted) {
            // TODO: once source-change detection on the shredded form exists, port the Eiffel
            // original's editing case here, ahead of the from-scratch case:
            //   if ara.file_mgr.is_source_modified then
            //       ara.signal_source_edited
            //       if ara.semantic_parent_changed then current_library.rename_archetype(ara) end
            if (fromScratch)
                ara.signalFromScratch()
        }
    }

    /**
     * Build the archetypes in the lineage containing [ara], except those that seem to be built
     * already. Goes down as far as [ara]. Doesn't build sibling branches, since that would create
     * errors in unrelated archetypes. [dependencyDepth] indicates how many dependency
     * relationships away from the original artefact this call is.
     */
    private fun buildLineage(ara: ArchLibArchetype, dependencyDepth: Int) {
        val prevState = executionState
        changeStateTo(ExecutionState.BUILDING)
        library.doArchetypeLineage(ara) { it -> checkFileSystemCurrency(it) }
        library.doArchetypeLineage(ara) { it -> buildArchetype(it, dependencyDepth) }
        changeStateTo(prevState)
        notifyBuildActivity()
    }

    /**
     * Build [ara] if [fromScratch] is true, or if it has changed since it was last successfully
     * built: compile it as far as it can go on its own, then build each of its suppliers
     * (recursively, via [buildLineage]), signal it that they are done, and complete its
     * compilation. Its accumulated errors are logged once it can go no further.
     */
    private fun buildArchetype(ara: ArchLibArchetype, dependencyDepth: Int) {
        runList.add(ara)

        if (dependencyDepth <= MAX_DEPENDENCY_DEPTH) {
            if (!isInterrupted) {
                // only compile (and report) archetypes not yet compiled, or out of date: compiling
                // an already compiled archetype updates its compile timestamp, which would make
                // its already compiled children and clients out of date on the next build
                val needsCompile = !ara.isInTerminalCompilationState || ara.isOutOfDate
                if (needsCompile) {
                    callConsoleUpdateAgent("Compiling ${ara.artefactType.uppercase()} ${ara.qualifiedName}")

                    ara.checkCompilationCurrency()

                    // first phase: compile self
                    ara.compile()
                    // (the Eiffel original's `id_changed`/`move_archetype` step is part of the
                    // not-yet-converted editing workflow - see ArchetypeLibrary's class doc)

                    if (ara.compilationState == CompilationState.VALIDATED_SELF) {
                        ara.suppliersIndex.values.forEach { supplier ->
                            if (supplier !in runList)
                                buildLineage(supplier, dependencyDepth + 1)
                        }
                        ara.signalSuppliersCompiled()
                        if (ara.compilationState == CompilationState.VALIDATED_CLOSURE)
                            ara.compile()
                    }

                    ara.logErrors(CompilerOptions.reportingLevel)
                }

                callArchetypeVisualUpdateAgent(ara)
                updateProgress()
            }
        } else {
            callArchetypeVisualUpdateAgent(ara)
            callConsoleUpdateAgent("Infinite regress building ${ara.qualifiedName} at dependency depth $dependencyDepth")
        }
    }

    companion object {
        const val MAX_DEPENDENCY_DEPTH: Int = 20
    }
}
