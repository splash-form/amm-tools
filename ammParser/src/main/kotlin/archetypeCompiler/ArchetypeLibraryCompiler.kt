package org.splashform.archetypeCompiler

import archetypeLibrary.ArchetypeEnv
import org.splashform.archetypeLibrary.ArchLibArchetype
import org.splashform.archetypeLibrary.ArchetypeLibrary
import org.splashform.grammarUtils.compilerUtils.BuildManager
import java.util.regex.PatternSyntaxException

/** Build-setup arguments for [ArchetypeLibraryCompiler]. Converted from Eiffel's `TUPLE[from_scratch: BOOLEAN]`. */
data class ArchetypeCompilerBuildArgs(val fromScratch: Boolean)

/**
 * Archetype compiler interface. This object knows how to compile a system of archetypes found in
 * the current [ArchetypeLibrary]. Converted from the Eiffel `ARCHETYPE_COMPILER`.
 *
 * The Eiffel original's per-archetype build logic (`build_archetype`) drives a real parse/validate
 * state machine on each [ArchLibArchetype] — `check_compilation_currency`, `compile`,
 * `compilation_state`, `suppliers_index`, `signal_suppliers_compiled`, `errors`/`error_strings` —
 * none of which exist on [ArchLibArchetype] yet (see its own class doc: no ADL2 parser/flattener
 * exists in this toolchain as of Task04/05). [buildArchetype] here keeps the convertible outer
 * shell (dependency-depth guard, run-list bookkeeping, console/visual-update notifications,
 * progress reporting) and marks where that state machine plugs in once it exists, rather than
 * fabricating placeholder compile state on [ArchLibArchetype] itself (out of scope for this task).
 * The Eiffel original's exception-handling `rescue`/`retry` around the (currently absent) compile
 * call, and its `global_error_reporting_level = Error_type_debug` branches (a GUI app-settings
 * concern — `SHARED_ADL_APP_RESOURCES.compiler_quiet`/debug-logging toggle, also not converted),
 * are both omitted for the same reason: nothing here can yet throw or produce debug output. The
 * `update_compilation_status` agent is omitted too — it's dead in the Eiffel original, its one
 * call site already commented out there.
 *
 * [checkFileSystemCurrency] is similarly not converted beyond its signature: it depends on
 * `AuthArchPersistenceMgr.isSourceModified` (explicitly not converted — see that class's doc) and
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
        if (::archetypeVisualUpdateAgent.isInitialized) {
            archetypeVisualUpdateAgent(ara)
        }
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
        currentLibrary.doArchetypes(currentLibrary.libraryAccess.source.itemTree) { ara ->
            if (regex.containsMatchIn(ara.qualifiedName)) {
                buildLineage(ara, 0)
            }
        }
    }

    // ------------ Build State ------------

    /** Build parameter indicating to rebuild all archetypes from scratch. */
    private var fromScratch: Boolean = false

    /** Archetypes attempted in the current compile run. */
    private val runList: LinkedHashSet<ArchLibArchetype> = LinkedHashSet()

    // ------------ Commands (BuildManager hooks) ------------

    override fun consoleStartProgressMessage(): String = "Building archetype system"

    override fun consoleFinishProgressMessage(): String =
        "Finished building archetype system (${currentLibrary.archetypeCount} archetypes)"

    override fun consoleInterruptedMessage(): String = "Archetype build interrupted"

    override fun doSetupBuild(args: Any) {
        val compilerArgs = args as ArchetypeCompilerBuildArgs
        fromScratch = compilerArgs.fromScratch
        artefactCount = currentLibrary.archetypeCount
    }

    override fun doBuildAll() {
        runList.clear()
        val root = currentLibrary.libraryAccess.source.itemTree
        currentLibrary.doArchetypes(root) { ara -> checkFileSystemCurrency(ara) }
        currentLibrary.doArchetypes(root) { ara -> buildArchetype(ara, 0) }
    }

    // ------------ Implementation ------------

    private val currentLibrary: ArchetypeLibrary
        get() = ArchetypeEnv.libraries.currentLibrary

    /**
     * Check [ara] for anything that would require recompilation: editing changes (including
     * anything that might cause reparenting), or a user request to start from scratch.
     *
     * Not converted — see this class's own doc.
     */
    private fun checkFileSystemCurrency(ara: ArchLibArchetype) {
        // TODO: once AuthArchPersistenceMgr.isSourceModified and ArchetypeLibrary.renameArchetype
        // exist, port the Eiffel original here:
        //   if not is_interrupted then
        //       if ara.compile_attempted then
        //           if ara.file_mgr.is_source_modified then
        //               ara.signal_source_edited
        //               if ara.semantic_parent_changed then current_library.rename_archetype(ara) end
        //           elseif from_scratch then
        //               ara.signal_from_scratch
        //           end
        //       end
        //   end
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
        currentLibrary.doArchetypeLineage(ara) { it -> checkFileSystemCurrency(it) }
        currentLibrary.doArchetypeLineage(ara) { it -> buildArchetype(it, dependencyDepth) }
        changeStateTo(prevState)
        notifyBuildActivity()
    }

    /**
     * Build [ara] if [fromScratch] is true, or if it has changed since it was last successfully
     * built — once that compile/currency state machine exists; see this class's own doc.
     */
    private fun buildArchetype(ara: ArchLibArchetype, dependencyDepth: Int) {
        runList.add(ara)

        if (dependencyDepth <= MAX_DEPENDENCY_DEPTH) {
            if (!isInterrupted) {
                callConsoleUpdateAgent("Compiling ${ara.artefactType.uppercase()} ${ara.qualifiedName}")

                // TODO: once a real ADL2 parser/compiler exists (ArchLibArchetype.compile(),
                // .compilationState, .suppliersIndex, .errors — see this class's own doc), this is
                // where the Eiffel original performed:
                //   ara.check_compilation_currency
                //   ara.compile                                    -- first phase: compile self
                //   if ara.id_changed then current_library.move_archetype(ara) end
                //   if ara.compilation_state = Cs_validated_self then
                //       across ara.suppliers_index as suppliers_csr loop
                //           if not run_list.has(suppliers_csr.item) then
                //               build_lineage(suppliers_csr.item, dependency_depth + 1)
                //           end
                //       end
                //       ara.signal_suppliers_compiled
                //       if ara.compilation_state = Cs_validated_closure then ara.compile end
                //   end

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
