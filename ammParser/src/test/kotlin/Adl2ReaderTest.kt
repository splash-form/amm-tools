package org.splashform.commonReader

import org.splashform.adl2Parser.Adl2Definitions
import org.splashform.adl2Parser.Adl2ReaderListener
import org.junit.jupiter.api.Test
import org.splashform.antlr4.ReaderTestUtil
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.splashform.adl2Parser.Adl2Reader
import java.io.IOException
import kotlin.jvm.java

class Adl2ReaderTest {
    /**
     * Test ADL2 grammar
     * @throws IOException
     */
    @Test
    @Throws(IOException::class)
    fun testAllAdl2() {
        val testRunner = ReaderTestUtil()
        testRunner.runTest(
            Adl2Definitions.ADL2_FILE_EXTENSION,
            Adl2Definitions.ADL2_ARTEFACT_TYPE,
            Adl2Reader(false, false),
            Adl2ReaderListener(false, false, 0),
            this::class.java
        )
    }

    companion object {
        private val log: Logger = LoggerFactory.getLogger(Adl2ReaderTest::class.java)
    }
}