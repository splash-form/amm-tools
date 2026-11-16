import org.splashform.awbGui.AwbConfig
import org.splashform.awbGui.WindowConfig
import org.splashform.workbenchUi.WindowPlacement
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The config of the archetype workbench, in a file shared with the command-line tool. */
class AwbConfigTest {

    private lateinit var directory: File

    @BeforeTest
    fun createDirectory() {
        directory = Files.createTempDirectory("awb-config").toFile()
    }

    @AfterTest
    fun deleteDirectory() {
        directory.deleteRecursively()
    }

    @Test
    fun theLibrariesAndWindowsAreReadAndSavedKeepingTheRest() {
        val file = File(directory, "awb.cfg.json")
        file.writeText(
            """
            {
              "reference_models": { "openehr": "/rm/openehr" },
              "repository": {
                "locations": { "ref": "/libraries/ref", "ckm": "/libraries/ckm" },
                "current_library_name": "ckm",
                "other": 1
              },
              "namespaces": { "oe": "org.openehr" }
            }
            """.trimIndent()
        )
        val config = AwbConfig(file)
        assertNull(config.loadError)
        assertEquals(mapOf("ref" to "/libraries/ref", "ckm" to "/libraries/ckm"), config.libraries)
        assertEquals("ckm", config.currentLibrary)
        assertEquals("ref", config.nameOf("/libraries/ref/"))

        config.windows = listOf(WindowConfig("ref", WindowPlacement(10, 20, 800, 600)), WindowConfig("ckm", WindowPlacement(null, null, 900, 700)))
        assertNull(config.save())

        val saved = AwbConfig(file)
        assertEquals(config.libraries, saved.libraries)
        assertEquals(config.windows, saved.windows)
        val text = file.readText()
        // the members not known are kept
        assertTrue("reference_models" in text && "namespaces" in text && "\"other\"" in text, text)
    }

    @Test
    fun aFileChangedSinceReadIsNotOverwritten() {
        val file = File(directory, "awb.cfg.json")
        file.writeText("{ \"repository\": { \"locations\": {} } }")
        val config = AwbConfig(file)
        file.writeText("{ \"repository\": { \"locations\": { \"a\": \"/a\" } } }")
        file.setLastModified(file.lastModified() + 2000)
        assertNotNull(config.save())
        assertTrue(config.reloadIfChanged())
        assertEquals(mapOf("a" to "/a"), config.libraries)
    }

    @Test
    fun aFileNotReadIsNotOverwritten() {
        val file = File(directory, "awb.cfg.json")
        file.writeText("{ \"repository\": ")
        val config = AwbConfig(file)
        assertNotNull(config.loadError)
        assertNotNull(config.save())
        assertEquals("{ \"repository\": ", file.readText())
    }
}
