import org.antlr.v4.kotlinruntime.CharStreams
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.amm2Materializer.Adl2Cadl2Listener
import org.splashform.amm2Materializer.Cadl2BuilderVisitor
import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.primitive.CInteger
import org.splashform.aom2.model.primitive.CReal
import org.splashform.aom2.model.primitive.CString
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.model.terminology.ArchetypeTerm
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.aom2.serialiser.Cadl2SyntaxSerialiser
import org.splashform.aom2.visitor.CObjectVisitorIterator
import org.splashform.elParser.cadlReader.Cadl2Reader
import org.splashform.grammarUtils.LogLevel
import org.splashform.grammarUtils.logger.CompileStatusReporter
import java.math.BigDecimal
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Default values of constraints, in ADL 2 syntax: of primitive objects (`; = value`), and of
 * complex objects (`.default matches {...}`), as built by the cADL builder, and serialised again.
 */
class DefaultValueTest {

    @BeforeEach
    fun loadReferenceModel() {
        TestReferenceModels.load()
    }

    @Test
    fun primitiveDefaults() {
        val (root, errors) = build("""
            DV_QUANTITY[id9] matches {
                magnitude matches {|0.0..<1000.0|; = 50.0}
                units matches {"mm[Hg]", "kPa"; = "mm[Hg]"}
                precision matches {0; = 0}
            }
        """, "DV_QUANTITY")
        assertEquals(emptyList(), errors)
        assertEquals(BigDecimal("50.0"), assertIs<CReal>(child(root, "magnitude")).defaultValue)
        assertEquals("mm[Hg]", assertIs<CString>(child(root, "units")).defaultValue)
        assertEquals(0, assertIs<CInteger>(child(root, "precision")).defaultValue)
        assertEquals("|0.0..<1000.0|; = 50.0", assertIs<CReal>(child(root, "magnitude")).asString())
    }

    @Test
    fun terminologyDefaults() {
        val (root, errors) = build("""
            CLUSTER[id2] matches {
                items matches {
                    ELEMENT[id3] matches { value matches { DV_CODED_TEXT[id4] matches { defining_code matches {[ac1; = at6]} } } }
                    ELEMENT[id5] matches { value matches { DV_CODED_TEXT[id6] matches { defining_code matches {[ac2; at5; = at6]} } } }
                }
            }
        """, "CLUSTER")
        assertEquals(emptyList(), errors)
        val first = terminologyCode(root, "id4")
        assertEquals("at6", first.defaultValue)
        assertNull(first.assumedValue)
        val second = terminologyCode(root, "id6")
        assertEquals("at5", second.assumedValue)
        assertEquals("at6", second.defaultValue)
        assertEquals("[ac2; at5; = at6]", second.asString())
    }

    @Test
    fun defaultOfAComplexObject() {
        val (root, errors) = build("""
            DV_ORDINAL[id9000] matches {
                [value, symbol] matches {
                    [{1}, {[at5]}],
                    [{2}, {[at6]}]
                }
            }.default matches {
                value matches {2}
                symbol matches {[at6]}
            }
        """, "DV_ORDINAL")
        assertEquals(emptyList(), errors)
        val default = assertNotNull(root.defaultObject)
        assertEquals(2, assertIs<CInteger>(child(default, "value")).singleValue)
        assertEquals("at6", assertIs<CTerminologyCode>(child(default, "symbol")).constraint)
    }

    @Test
    fun nestedObjectsAndObjectsWithOnlyADefault() {
        val (root, errors) = build("""
            CLUSTER[id2] matches {
                items matches {
                    ELEMENT[id3] matches {
                        value matches {
                            DV_CODED_TEXT[id4] matches {}.default matches {
                                value matches {"vårdenhet"}
                                defining_code matches {
                                    CODE_PHRASE matches {
                                        terminology_id matches {
                                            TERMINOLOGY_ID matches {
                                                value matches {"SNOMED-CT"}
                                            }
                                        }
                                        code_string matches {"43741000"}
                                    }
                                }
                            }
                        }
                    }
                    ELEMENT[id5] matches {
                        value matches {
                            DV_QUANTITY[id6] matches {}.default matches {
                                magnitude matches {0}
                                units matches {"kg"}
                            }
                        }
                    }
                }
            }
        """, "CLUSTER")
        assertEquals(emptyList(), errors)
        val coded = assertIs<CComplexObject>(objectWithId(root, "id4"))
        assertTrue(coded.attributes.isEmpty())
        val codePhrase = assertIs<CComplexObject>(child(assertNotNull(coded.defaultObject), "defining_code"))
        assertEquals("CODE_PHRASE", codePhrase.rmTypeName)
        assertEquals("43741000", assertIs<CString>(child(codePhrase, "code_string")).singleValue)
        // an integer given for a real property is a real
        assertIs<CReal>(child(assertNotNull(assertIs<CComplexObject>(objectWithId(root, "id6")).defaultObject), "magnitude"))
    }

    @Test
    fun errors() {
        val errors = build("""
            CLUSTER[id2] matches {
                items matches {
                    ELEMENT[id3] matches {
                        value matches {
                            DV_ORDINAL[id4] matches {
                                [value, symbol] matches {
                                    [{1; = 1}, {[at5]}]
                                }
                            }
                        }
                    }
                    ELEMENT[id5] matches {
                        value matches {
                            DV_TEXT[id6] matches {}.default matches {
                                value matches {"x"}
                                value matches {"y"}
                                mappings matches {"z"}
                            }
                        }
                    }
                }
            }
        """, "CLUSTER").second
        assertContains(errors, "no default value allowed in a tuple (1; = 1)", "duplicate attribute 'value'", "attribute 'mappings' is a container")
    }

    @Test
    fun serialisedAgainAsWritten() {
        val text = """
            DV_ORDINAL[id1] matches {
                [value, symbol] matches {
                    [{1}, {[at5]}],
                    [{2}, {[at6]}]
                }
            }.default matches {
                value matches {2}
                symbol matches {[at6]}
            }
        """
        val (root, _) = build(text, "DV_ORDINAL")
        val serialised = serialise(root)
        assertTrue("}.default matches {" in serialised, serialised)
        assertTrue("value matches {2}" in serialised, serialised)
        assertTrue("symbol matches {[at6]}" in serialised, serialised)
        val (again, errors) = build(serialised, "DV_ORDINAL")
        assertEquals(emptyList(), errors)
        assertEquals(serialised, serialise(again))

        val onlyDefault = serialise(build("""ELEMENT[id1] matches { value matches { DV_TEXT[id2] matches {}.default matches { value matches {"Snus"} } } }""", "ELEMENT").first)
        assertTrue("DV_TEXT[id2] matches {}.default matches {" in onlyDefault, onlyDefault)
        assertEquals(onlyDefault, serialise(build(onlyDefault, "ELEMENT").first))
    }

    // ---- Implementation ----

    private fun assertContains(errors: List<String>, vararg expected: String) {
        expected.forEach { it -> assertTrue(errors.any { error -> it in error }, "no error with \"$it\" in:\n${errors.joinToString("\n")}") }
    }

    private fun child(obj: CComplexObject, attrName: String) = obj.attributeWithName(attrName).children.single()

    private fun objectWithId(root: CComplexObject, nodeId: String): Any? {
        if (root.nodeId == nodeId) return root
        root.attributes.forEach { attr ->
            attr.children.forEach { it ->
                if (it.nodeId == nodeId) return it
                if (it is CComplexObject) objectWithId(it, nodeId)?.let { found -> return found }
            }
        }
        return null
    }

    private fun terminologyCode(root: CComplexObject, nodeId: String): CTerminologyCode =
        assertIs<CTerminologyCode>(child(assertIs<CComplexObject>(objectWithId(root, nodeId)), "defining_code"))

    /** [root] serialised in cADL. */
    private fun serialise(root: CComplexObject): String {
        val archetyped = Archetyped.make(ArchetypeHrid.makeFromString("openEHR-EHR-${root.rmTypeName}.test.v1.0.0"), root,
            ArchetypeTerminology.makeDifferential("en", root.nodeId).also { it ->
                it.putDefinitionAndTranslations(mapOf("en" to ArchetypeTerm.makeAll(root.nodeId, "Test", "Test.")), root.nodeId)
            })
        val serialiser = Cadl2SyntaxSerialiser(archetyped, "en")
        CObjectVisitorIterator(root, serialiser).doAll()
        return serialiser.result.toString()
    }

    /** The object built from [cadl] (with an RM type of the model of [rmClass]), and the errors reported. */
    private fun build(cadl: String, rmClass: String): Pair<CComplexObject, List<String>> {
        val bmmModel = ArchetypeEnv.modelForArchetypeId(ArchetypeHrid.makeFromString("openEHR-EHR-$rmClass.test.v1.0.0"))
        val reader = Cadl2Reader(logging = false, keepAntlrErrors = false)
        val listener = Adl2Cadl2Listener()
        reader.read(CharStreams.fromString(cadl.trimIndent(), "test.cdl"), "definition", 0, listener)
        assertTrue(!reader.errors.hasErrors(), "syntax errors: ${reader.errors.errors().map { it -> it.qualifiedMessage() }}")
        val statusReporter = CompileStatusReporter("test")
        val visitor = Cadl2BuilderVisitor(statusReporter, "archetype", "definition.cdl", bmmModel)
        visitor.visitCRootObject(assertNotNull(listener.result))
        val errors = statusReporter.statuses.values.flatten().filter { it -> it.level == LogLevel.ERROR }.map { it -> it.message }
        return visitor.result to errors
    }
}
