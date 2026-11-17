import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.splashform.awbGui.LibraryToolState

class ToolOutputDirTest {

    private fun problem(name: String): String? = LibraryToolState.outputDirProblem(name)

    @Test
    fun anExportCanGoToADirectoryUnderTheLibraryRoot() {
        assertNull(problem("gen/json"))
        assertNull(problem("exports/flat"))
        assertNull(problem("./my-export"))
    }

    @Test
    fun anExportCannotReplaceTheRootOrSourcesOfTheLibrary() {
        assertNotNull(problem(""))
        assertNotNull(problem("."))
        assertNotNull(problem("adl2"))
        assertNotNull(problem("adl2-shredded/openEHR"))
        assertNotNull(problem(".git"))
    }

    @Test
    fun anExportCannotGoOutsideTheLibraryRoot() {
        assertNotNull(problem("/tmp/export"))
        assertNotNull(problem("../export"))
        assertNotNull(problem("exports/../../x"))
    }
}
