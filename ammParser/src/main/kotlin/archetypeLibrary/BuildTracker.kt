package org.splashform.archetypeLibrary

import org.splashform.grammarUtils.compilerUtils.BuildManager

/**
 * Follows a build over the archetypes of a library (e.g. an export, or its reports; see
 * [ArchetypeLibraryInterface.export]): [onStart] is called with the number of archetypes to
 * process, and [onProgress], from time to time, with the number processed so far (0 once the
 * build is complete). The build stops (is interrupted) once [isCancelled], which is checked at
 * each progress; the build then leaves what it had done so far.
 */
class BuildTracker(
    onStart: (Int) -> Unit = { _ -> },
    onProgress: (Int) -> Unit = { _ -> },
    isCancelled: () -> Boolean = { false }
) {

    val onStart: (Int) -> Unit = onStart

    val onProgress: (Int) -> Unit = onProgress

    val isCancelled: () -> Boolean = isCancelled

    /** Follow the builds of [manager]. */
    fun <T> follow(manager: BuildManager<T>) {
        manager.setProgressAgents(onStart) { done ->
            onProgress(done)
            if (isCancelled() && manager.isBuilding)
                manager.interruptBuild()
        }
    }
}
