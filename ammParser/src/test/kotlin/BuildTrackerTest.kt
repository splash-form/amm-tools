import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.splashform.archetypeLibrary.BuildTracker
import org.splashform.grammarUtils.compilerUtils.BuildManager

class BuildTrackerTest {

    /** A build of [count] artefacts, recording those built. */
    private class CountingBuild(count: Int) : BuildManager<Int>() {

        val count: Int = count

        val built: MutableList<Int> = mutableListOf()

        override fun buildArtefact(artefact: Int) {
            built.add(artefact)
        }

        override fun doSetupBuild(args: Any) {
            artefactCount = count
        }

        override fun doBuildAll() {
            (1..count).forEach { it ->
                if (!isInterrupted) {
                    buildArtefact(it)
                    updateProgress()
                }
            }
        }

        override fun consoleStartProgressMessage(): String = ""

        override fun consoleFinishProgressMessage(): String = ""

        override fun consoleInterruptedMessage(): String = ""
    }

    @Test
    fun aTrackerFollowsABuild() {
        var total = 0
        val progress = mutableListOf<Int>()
        val build = CountingBuild(100).also { it -> it.setupBuild(Unit) }
        BuildTracker(onStart = { it -> total = it }, onProgress = { it -> progress.add(it) }).follow(build)
        build.buildAll()
        assertEquals(100, total)
        assertEquals(100, build.built.size)
        assertTrue(progress.dropLast(1).zipWithNext().all { (a, b) -> a < b }, "$progress")
        // 0 once complete
        assertEquals(0, progress.last())
    }

    @Test
    fun aTrackerCanStopABuild() {
        val build = CountingBuild(100).also { it -> it.setupBuild(Unit) }
        BuildTracker(isCancelled = { true }).follow(build)
        build.buildAll()
        assertTrue(build.isInterrupted)
        assertTrue(build.built.size < 100, "${build.built.size}")
    }
}
