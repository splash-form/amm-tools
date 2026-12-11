import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.splashform.archetypeLibrary.ArchetypeLibraryInterface
import org.splashform.adl2Common.ArchetypeEnv
import org.splashform.amm2Comparator.ArchetypeComparator
import org.splashform.amm2Comparator.NodeIdLcs
import org.splashform.amm2Validator.ArchetypePathAnalyser
import org.splashform.amm2Flattener.ArchetypeFlattener
import org.splashform.amm2Flattener.RmFlattener
import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CComplexObjectProxy
import org.splashform.aom2.model.constraint.CIterator
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.serialiser.ArchetypeAdl2Serialiser
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.ArchetypeLibraryCompiler
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.archetypeLibrary.ArchLibArchetype
import java.io.File
import org.splashform.grammarUtils.logger.CompileStatusReporter
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [ArchetypeComparator]: the differential form it makes of each specialised archetype that
 * validates, in the CKM and SPLASH reference libraries, flattened again onto the flat parent,
 * must give the flat form of the archetype ([roundTrip]); and, written in ADL in place of
 * their sources in a copy of the library, compile to the same flat forms ([recompiled]). The
 * differentials are also written to [OUTPUT_DIR], to look at.
 *
 * In ADL 1.4 mode ([adl14Mode]), the flat forms compared are made as the ADL 1.4 saved forms
 * would be: by flattening the sources without expanding use_node references; the comparison
 * fails just for those archetypes whose sources remove something of the parent, or add a
 * language, and the differentials of the others flatten again to their saved forms.
 */
class ArchetypeComparatorTest {

    // ---- Longest common subsequence ----

    @Test
    fun nodeIdLcs() {
        // id4.1 stands for id4 (not in the child), id0.1 is added, id3 is moved
        val lcs = NodeIdLcs(listOf("id2", "id3", "id4", "id5"), listOf("id2", "id0.1", "id4.1", "id5", "id3"), 1)
        assertEquals(listOf("id2", "id4", "id5"), lcs.sequence)
        assertTrue(lcs.contains("id4.1") && !lcs.contains("id3") && !lcs.contains("id0.1"))
    }

    // ---- Round trip ----

    @Test
    fun roundTripCkm() {
        roundTrip(TestRepositories.ckmRepoPath, TestRepositories::registerCkm)
    }

    @Test
    fun roundTripReference() {
        roundTrip(TestRepositories.referenceRepoPath, TestRepositories::registerReference)
    }

    // ---- ADL 1.4 mode ----

    @Test
    fun adl14ModeCkm() {
        adl14Mode(TestRepositories.ckmRepoPath, TestRepositories::registerCkm)
    }

    @Test
    fun adl14ModeReference() {
        adl14Mode(TestRepositories.referenceRepoPath, TestRepositories::registerReference)
    }

    /** An object of the parent removed from a saved form, or a language added to it, fails the comparison. */
    @Test
    fun adl14ModeErrors() {
        if (!TestRepositories.ckmRepoPath.isDirectory)
            return
        TestRepositories.registerCkm()
        val library = TestRepositories.useLibrary(TestRepositories.ckmRepoPath, false)
        ArchetypeLibraryCompiler().also { it -> it.setupBuild(ArchetypeCompilerBuildArgs(library, fromScratch = true)) }.buildAll()
        val savedForms = mutableMapOf<String, AuthoredArchetype>()

        // an object of the parent, at the parent's depth, removed from the child
        val removal = validatedSpecialised().firstNotNullOf { ara ->
            val parent = savedForm(requireNotNull(ara.specialisationParent), savedForms)
            val child = savedForm(ara, savedForms).deepCopy()
            var removed: CObject? = null
            CIterator(child.definition).doAllOnEntry { node, _ ->
                if (removed == null && node is CComplexObject && !node.isRoot && parent.hasObjectPath(node.path) && parent.objectAtPath(node.path).nodeId == node.nodeId)
                    removed = node
            }
            removed?.let { it -> Triple(parent, child, it) }
        }
        val (parent, child, removed) = removal
        val path = removed.path
        requireNotNull(removed.parent).removeChild(removed)
        child.rebuild()
        val reporter = CompileStatusReporter(child.archetypeId.physicalId)
        assertNull(ArchetypeComparator.differential(parent, child, library.archetypeWithId(child.archetypeId.physicalId).refModel, true, reporter))
        assertTrue(messages(reporter).any { it -> it.contains("[compare_e1]") && it.contains(path) },
            "removal of $path not reported: ${messages(reporter)}")
        // the same in the default mode: a prohibition
        assertNotNull(ArchetypeComparator.differential(parent, child, library.archetypeWithId(child.archetypeId.physicalId).refModel))

        // a language of the child removed from the parent
        val translated = validatedSpecialised().first { it -> savedForm(requireNotNull(it.specialisationParent), savedForms).terminology.termDefinitions.size > 1 }
        val translatedParent = savedForm(requireNotNull(translated.specialisationParent), savedForms).deepCopy()
        val language = translatedParent.terminology.termDefinitions.keys.first { it -> it != translatedParent.originalLanguage }
        translatedParent.terminology.termDefinitions.remove(language)
        translatedParent.translations.remove(language)
        val languageReporter = CompileStatusReporter(translated.id.physicalId)
        assertNull(ArchetypeComparator.differential(translatedParent, savedForm(translated, savedForms), translated.refModel, true, languageReporter))
        assertTrue(messages(languageReporter).any { it -> it.contains("[compare_e3]") && it.contains(language) }, "language $language not reported: ${messages(languageReporter)}")
    }

    /**
     * For each specialised archetype of the reference library with two inherited objects of the
     * same RM type, A and B (neither under the other), and that removes nothing of the parent:
     * with B a use_node of A in the parent, and a copy of A in the child (the use_node expanded);
     * and with B a use_node of A in the child only: the differential, in ADL 1.4 mode, flattens
     * again to the child.
     */
    @Test
    fun adl14ModeProxies() {
        if (!TestRepositories.referenceRepoPath.isDirectory)
            return
        TestRepositories.registerReference()
        TestRepositories.useLibrary(TestRepositories.referenceRepoPath, false).also { it ->
            ArchetypeLibraryCompiler().also { c -> c.setupBuild(ArchetypeCompilerBuildArgs(it, fromScratch = true)) }.buildAll()
        }
        val savedForms = mutableMapOf<String, AuthoredArchetype>()
        var cases = 0
        val problems = mutableListOf<String>()
        validatedSpecialised().forEach { ara ->
            val parent = try { savedForm(requireNotNull(ara.specialisationParent), savedForms) } catch (e: Exception) { return@forEach }
            val saved = try { savedForm(ara, savedForms) } catch (e: Exception) { return@forEach }
            if (removesOrAdds(ara, parent))
                return@forEach
            val (pathA, pathB) = sameTypeObjects(parent, saved) ?: return@forEach
            cases++

            // B a use_node of A in the parent, expanded in the child
            val proxyParent = parent.deepCopy()
            replaceByProxy(proxyParent, pathB, pathA)
            // (B in the clones of objects above it too)
            val expandedChild = saved.deepCopy()
            val objectsB = mutableListOf<CObject>()
            CIterator(expandedChild.definition).doAllOnEntry { node, _ ->
                val apa = (node as? CComplexObject)?.takeIf { it -> !it.isRoot }?.let { it -> ArchetypePathAnalyser.make(it.ogPath) }
                if (apa != null && !apa.isPhantomPathAtLevel(parent.specialisationDepth) && apa.pathAtLevel(parent.specialisationDepth) == pathB)
                    objectsB.add(node as CObject)
            }
            objectsB.forEach { objB ->
                val copyA = parent.objectAtPath(pathA).deepCopy().also { it -> it.setRootNodeId(objB.nodeId) }
                objB.occurrences?.let { it -> copyA.setOccurrences(it.deepCopy()) }
                requireNotNull(objB.parent).replaceChildById(copyA, objB.nodeId)
            }
            expandedChild.rebuild()
            checkAdl14(proxyParent, expandedChild, ara)?.let { it -> problems.add("${ara.id.physicalId} $pathB expanded in the child: $it") }

            // B a use_node of A in the child only
            val proxyChild = saved.deepCopy()
            replaceByProxy(proxyChild, pathB, pathA)
            checkAdl14(parent, proxyChild, ara)?.let { it -> problems.add("${ara.id.physicalId} $pathB a use_node in the child: $it") }
        }
        println("==== use_nodes: $cases archetypes, ${problems.size} problems")
        problems.forEach { it -> println(it) }
        assertTrue(cases > 0, "no cases")
        assertTrue(problems.isEmpty(), "${problems.size} problems:\n" + problems.take(10).joinToString("\n"))
    }

    /**
     * The paths of two complex objects of [child] of the same RM type, neither under the other,
     * with the same ids in [parent], the second not redefined in [child] (the last such, and an
     * earlier one); null if none.
     */
    private fun sameTypeObjects(parent: AuthoredArchetype, child: AuthoredArchetype): Pair<String, String>? {
        val objects = mutableListOf<CComplexObject>()
        CIterator(child.definition).doAllOnEntry { node, _ ->
            if (node::class == CComplexObject::class && !(node as CComplexObject).isRoot && parent.hasObjectPath(node.path) &&
                parent.objectAtPath(node.path).let { it -> it.nodeId == node.nodeId && it::class == CComplexObject::class })
                objects.add(node)
        }
        return objects.asReversed().filter { b -> requireNotNull(b.parent).children.none { it -> it.nodeId.startsWith(b.nodeId + ".") } }.firstNotNullOfOrNull { b ->
            objects.firstOrNull { a -> a !== b && a.rmTypeName == b.rmTypeName && !b.path.startsWith(a.path + "/") && !a.path.startsWith(b.path + "/") }
                ?.let { a -> a.path to b.path }
        }
    }

    /** Replace the object at [path] in [archetype] by a use_node of the object at [targetPath]. */
    private fun replaceByProxy(archetype: AuthoredArchetype, path: String, targetPath: String) {
        val obj = archetype.objectAtPath(path)
        val proxy = CComplexObjectProxy(obj.rmTypeName, obj.nodeId, targetPath)
        obj.occurrences?.let { it -> proxy.setOccurrences(it.deepCopy()) }
        requireNotNull(obj.parent).replaceChildById(proxy, obj.nodeId)
        archetype.rebuild()
    }

    /** The problem, if any, of the differential of [child] in ADL 1.4 mode: failed, or not flattening again to [child]. */
    private fun checkAdl14(parent: AuthoredArchetype, child: AuthoredArchetype, ara: ArchLibArchetype): String? =
        try {
            val reporter = CompileStatusReporter(ara.id.physicalId)
            val diff = ArchetypeComparator.differential(parent, child, ara.refModel, true, reporter)
            if (diff == null)
                "comparison failed: ${messages(reporter)}"
            else {
                diff.isValid = true
                val expected = fingerprint(child, ara)
                val actual = fingerprint(ArchetypeFlattener.flatten(parent, diff, ara.refModel), ara)
                if (expected == actual) null else "\n" + difference(expected, actual)
            }
        } catch (e: Exception) {
            "${e::class.simpleName}: ${e.message}"
        }

    // ---- Recompiled ----

    @Test
    fun recompiledCkm(@TempDir copyDir: File) {
        recompiled(TestRepositories.ckmRepoPath, TestRepositories::registerCkm, copyDir)
    }

    @Test
    fun recompiledReference(@TempDir copyDir: File) {
        recompiled(TestRepositories.referenceRepoPath, TestRepositories::registerReference, copyDir)
    }

    // ---- Implementation ----

    /**
     * The differentials of the specialised archetypes of the library at [repoPath], written in
     * ADL in place of their sources in a copy of the library in [copyDir], compile to the same
     * flat forms.
     */
    private fun recompiled(repoPath: File, register: () -> Unit, copyDir: File) {
        if (!repoPath.isDirectory)
            return
        register()
        val original = TestRepositories.useLibrary(repoPath, false)
        ArchetypeLibraryCompiler().also { it -> it.setupBuild(ArchetypeCompilerBuildArgs(original, fromScratch = true)) }.buildAll()
        val specialised = validatedSpecialised().filter { it -> !redefinesByUseNode(it) }

        // the copy, with the generated differentials as sources
        File(repoPath, ArchetypeLibraryInterface.DEFINITION_FILE_NAME).copyTo(File(copyDir, ArchetypeLibraryInterface.DEFINITION_FILE_NAME))
        File(repoPath, SOURCE_DIR).copyRecursively(File(copyDir, SOURCE_DIR))
        // by the archetype id in the file (after `archetype` or `template` and the ADL version)
        val sources = File(copyDir, SOURCE_DIR).walk().filter { it -> it.isFile && it.extension == "adls" }
            .mapNotNull { file -> ARCHETYPE_ID_REGEX.find(file.readText())?.let { it -> it.groupValues[1] to file } }.toMap()
        val expected = specialised.associate { ara ->
            val flatParent = requireNotNull(ara.specialisationParent).safeFlatArchetype
            val diff = requireNotNull(ArchetypeComparator.differential(flatParent, ara.safeFlatArchetype, ara.refModel))
            val source = requireNotNull(sources[ara.id.physicalId]) { "no source of ${ara.id.physicalId}" }
            source.writeText(ArchetypeAdl2Serialiser().serialise(diff))
            ara.id.physicalId to fingerprint(ara.safeFlatArchetype, ara)
        }

        val copy = ArchetypeLibraryInterface(copyDir.path).also { it -> it.shred() }.library
        ArchetypeLibraryCompiler().also { it -> it.setupBuild(ArchetypeCompilerBuildArgs(copy, fromScratch = true)) }.buildAll()
        val problems = expected.mapNotNull { (id, fingerprint) ->
            val ara = if (copy.hasArchetypeWithId(id)) copy.archetypeWithId(id) else return@mapNotNull "$id: not read"
            when {
                ara.compilationState != CompilationState.VALIDATED -> "$id: ${ara.compilationState}: ${ara.errors.statuses}"
                fingerprint(ara.safeFlatArchetype, ara) != fingerprint -> "$id:\n" + difference(fingerprint, fingerprint(ara.safeFlatArchetype, ara))
                else -> null
            }
        }
        problems.forEach { it -> println(it) }
        assertTrue(problems.isEmpty(), "${problems.size} of ${expected.size} not recompiled to the same flat forms:\n" + problems.take(10).joinToString("\n"))
    }

    /**
     * The differentials of the specialised archetypes of the library at [repoPath], in ADL 1.4
     * mode, against their saved forms ([savedForm]): those of archetypes whose sources neither
     * prohibit anything nor add a language flatten again to the saved forms; the others fail.
     */
    private fun adl14Mode(repoPath: File, register: () -> Unit) {
        if (!repoPath.isDirectory)
            return
        register()
        val library = TestRepositories.useLibrary(repoPath, false)
        ArchetypeLibraryCompiler().also { it -> it.setupBuild(ArchetypeCompilerBuildArgs(library, fromScratch = true)) }.buildAll()
        val specialised = validatedSpecialised()
        val savedForms = mutableMapOf<String, AuthoredArchetype>()

        var failed = 0
        var proxies = 0
        val problems = specialised.mapNotNull { ara ->
            val id = ara.id.physicalId
            try {
                val parent = savedForm(requireNotNull(ara.specialisationParent), savedForms)
                val child = savedForm(ara, savedForms)
                val reporter = CompileStatusReporter(id)
                val diff = ArchetypeComparator.differential(parent, child, ara.refModel, true, reporter)
                if (child.useNodeIndex.isNotEmpty())
                    proxies++
                when {
                    diff == null -> {
                        failed++
                        if (addsLanguages(ara, parent)) null else "$id: comparison failed: ${messages(reporter)}"
                    }
                    addsLanguages(ara, parent) -> "$id: comparison not failed"
                    else -> {
                        diff.isValid = true
                        val reflat = ArchetypeFlattener.flatten(parent, diff, ara.refModel)
                        val expected = fingerprint(child, ara)
                        val actual = fingerprint(reflat, ara)
                        if (expected == actual) null else "$id:\n" + difference(expected, actual)
                    }
                }
            } catch (e: Exception) {
                "$id: ${e::class.simpleName}: ${e.message}"
            }
        }
        println("==== ${repoPath.name}, ADL 1.4 mode: ${specialised.size} specialised archetypes ($proxies with use_nodes), " +
            "$failed failed as expected, ${problems.size} problems")
        problems.forEach { it -> println(it) }
        assertTrue(problems.isEmpty(), "${problems.size} of ${specialised.size} problems:\n" + problems.take(10).joinToString("\n"))
    }

    /**
     * True if the source of [ara] prohibits an object (one of [parent] it doesn't redefine), or
     * has a language [parent] doesn't.
     */
    /**
     * True if the source of [ara] has a language [parent] doesn't. (A prohibition doesn't make the
     * comparison fail: the flat form keeps the node prohibited, with occurrences {0}.)
     */
    private fun addsLanguages(ara: ArchLibArchetype, parent: AuthoredArchetype): Boolean {
        val diff = ara.safeDifferentialArchetyped as AuthoredArchetype
        val parentLanguages = parent.terminology.termDefinitions.keys + parent.translations.keys
        return !parentLanguages.containsAll(diff.terminology.termDefinitions.keys + diff.translations.keys)
    }

    private fun removesOrAdds(ara: ArchLibArchetype, parent: AuthoredArchetype): Boolean {
        val diff = ara.safeDifferentialArchetyped as AuthoredArchetype
        var prohibits = false
        CIterator(diff.definition).doAllOnEntry { node, _ ->
            if (node is CObject && node.isProhibited && node.parent?.children?.none { it -> it !== node && it.nodeId.startsWith(node.nodeId + ".") } != false)
                prohibits = true
        }
        val parentLanguages = parent.terminology.termDefinitions.keys + parent.translations.keys
        return prohibits || !parentLanguages.containsAll(diff.terminology.termDefinitions.keys + diff.translations.keys)
    }

    /**
     * The flat form of [ara] as an ADL 1.4 tool would save it (converted to ADL 2): the source
     * flattened onto that of its parent, without the use_node references expanded; in [cache].
     */
    private fun savedForm(ara: ArchLibArchetype, cache: MutableMap<String, AuthoredArchetype>): AuthoredArchetype =
        cache.getOrPut(ara.id.physicalId) {
            val diff = ara.safeDifferentialArchetyped as AuthoredArchetype
            val parent = ara.specialisationParent
            if (parent != null)
                ArchetypeFlattener.flatten(savedForm(parent, cache), diff, ara.refModel)
            else
                diff.deepCopy().also { it ->
                    it.setGeneratedFlat()
                    it.isValid = true
                }
        }

    private fun messages(reporter: CompileStatusReporter): List<String> = reporter.statuses.values.flatten().map { it -> it.message }

    /**
     * True if the source of [ara] redefines an object of its parent by a use_node: the flat form,
     * in which use_nodes are expanded, may then have objects (e.g. with occurrences the use_node
     * overrides) that only a use_node can express, which the comparator doesn't restore.
     */
    private fun redefinesByUseNode(ara: ArchLibArchetype): Boolean {
        val parentDepth = ara.safeDifferentialArchetyped.specialisationDepth - 1
        var result = false
        CIterator(ara.safeDifferentialArchetyped.definition).doAllOnEntry { node, _ ->
            if (node is CComplexObjectProxy && Adl2TermCodeTools.isValidCode(node.nodeId) && Adl2TermCodeTools.codeExistsAtLevel(node.nodeId, parentDepth))
                result = true
        }
        return result
    }

    /** The specialised archetypes of the current library that validated, with flat parents. */
    private fun validatedSpecialised(): List<ArchLibArchetype> {
        val result = mutableListOf<ArchLibArchetype>()
        ArchetypeEnv.libraries.currentLibrary.doAllArchetypes { ara ->
            if (ara.isSpecialised && ara.compilationState == CompilationState.VALIDATED && ara.flatArchetype != null &&
                ara.specialisationParent?.flatArchetype != null)
                result.add(ara)
        }
        return result
    }

    private fun roundTrip(repoPath: File, register: () -> Unit) {
        if (!repoPath.isDirectory)
            return
        register()
        val library = TestRepositories.useLibrary(repoPath, false)
        val compiler = ArchetypeLibraryCompiler()
        compiler.setupBuild(ArchetypeCompilerBuildArgs(library, fromScratch = true))
        compiler.buildAll()

        val (specialised, skipped) = validatedSpecialised().partition { it -> !redefinesByUseNode(it) }

        var sourceNodes = 0
        var generatedNodes = 0
        val problems = specialised.mapNotNull { ara ->
            val id = ara.id.physicalId
            try {
                val flatParent = requireNotNull(ara.specialisationParent).safeFlatArchetype
                val flat = ara.safeFlatArchetype
                val diff = requireNotNull(ArchetypeComparator.differential(flatParent, flat, ara.refModel))
                sourceNodes += nodeCount(ara.safeDifferentialArchetyped)
                generatedNodes += nodeCount(diff)
                File(OUTPUT_DIR, "${repoPath.name}/$id.adls").also { it -> it.parentFile.mkdirs() }
                    .writeText(ArchetypeAdl2Serialiser().serialise(diff))
                diff.isValid = true
                val reflat = ArchetypeFlattener.flatten(flatParent, diff, ara.refModel)
                val expected = fingerprint(flat, ara)
                val actual = fingerprint(reflat, ara)
                if (expected == actual) null else "$id:\n" + difference(expected, actual)
            } catch (e: Exception) {
                "$id: ${e::class.simpleName}: ${e.message}"
            }
        }
        println("==== ${repoPath.name}: ${specialised.size} specialised archetypes (${skipped.size} skipped), ${problems.size} not round-tripped; " +
            "$generatedNodes nodes in the generated differentials, $sourceNodes in the source ones")
        problems.forEach { it -> println(it) }
        assertTrue(problems.isEmpty(), "${problems.size} of ${specialised.size} not round-tripped:\n" + problems.take(10).joinToString("\n"))
    }

    /** The nodes of the definition of [archetyped]. */
    private fun nodeCount(archetyped: Archetyped): Int {
        var result = 0
        CIterator(archetyped.definition).doAllOnEntry { _, _ -> result++ }
        return result
    }

    /**
     * The definition (each node, by path, in order, with its constraints: those of the reference
     * model added, not sibling orders) and terminology of [flat], as lines to compare.
     */
    private fun fingerprint(flat: AuthoredArchetype, ara: ArchLibArchetype): List<String> {
        val archetype = flat.deepCopy()
        RmFlattener.flatten(archetype, ara.refModel)
        val result = mutableListOf<String>()
        CIterator(archetype.definition).doAllOnEntry { node, _ ->
            result.add(node.path + " " + when (node) {
                is CAttribute -> "existence ${node.existence?.asString()} cardinality ${node.cardinality?.asString()} " +
                    node.children.joinToString(",") { it -> it.nodeId }
                is CObject -> "${node::class.simpleName} ${node.rmTypeName}[${node.nodeId}] ${node.occurrences?.asString()} " + when (node) {
                    is CPrimitiveObject -> node.asString()
                    is ArchetypeSlot -> "${node.isClosed} ${node.includes.map { it -> it.asString() }} ${node.excludes.map { it -> it.asString() }}"
                    is CArchetypeRoot -> node.archetypeRef
                    is CComplexObjectProxy -> node.targetPath
                    is CComplexObject -> node.attributeTuples.joinToString { it -> it.signature }
                    else -> ""
                }
                else -> ""
            })
        }
        val terminology = archetype.terminology
        terminology.termDefinitions.toSortedMap().forEach { (language, terms) ->
            terms.toSortedMap().forEach { (code, term) -> result.add("term $language $code ${term.text} | ${term.description}") }
        }
        terminology.termBindings.toSortedMap().forEach { (terminologyId, bindings) ->
            bindings.toSortedMap().forEach { (key, binding) -> result.add("binding $terminologyId $key $binding") }
        }
        terminology.valueSets.toSortedMap().forEach { (code, valueSet) -> result.add("value set $code ${valueSet.members}") }
        archetype.rules?.forEach { it -> result.add("rule ${it.asString()}") }
        return result
    }

    /** The lines only in [expected] or [actual], marked `-` and `+`. */
    private fun difference(expected: List<String>, actual: List<String>): String =
        ((expected - actual.toSet()).map { it -> "  - $it" } + (actual - expected.toSet()).map { it -> "  + $it" }).take(12).joinToString("\n")

    companion object {
        /** The archetype id of an ADL source, after its header. */
        private val ARCHETYPE_ID_REGEX: Regex = Regex("""^\uFEFF?\s*(?:archetype|template|template_overlay|operational_template)\b[^\n]*\n\s*(\S+)""")

        /** The directory of the sources of a library. */
        private const val SOURCE_DIR: String = "adl2"

        /** Where the generated differentials are written, by library. */
        private val OUTPUT_DIR: File = File("build/comparator")
    }
}
