package org.splashform.adl14Coding

import org.splashform.aom2.model.archetype.ArchetypeHrid
import java.io.File
import java.nio.file.Files

/**
 * Finds the ADL 1.4 node id codes used in the specialisation lineage of an archetype, from the
 * ADL 2 source files of a repository, for [adl14Coding.Adl14CodeConverter] (Task10): a code in a specialised
 * archetype's terminology may only be used as a node id in a parent.
 *
 * [sourceFiles] are the source files, keyed by [lineageKey] of the archetype id, i.e. the newest
 * version of each major version. Each parent is read from its source file with a simple text
 * scan for its `specialise` reference and `definition` section; the results are cached.
 */
class Adl14LineageResolver(sourceFiles: Map<String, File>) {

    companion object {
        /** Key of an archetype in the source file map, e.g. `openEHR-EHR-CLUSTER.exam.v1`. */
        fun lineageKey(id: ArchetypeHrid): String = "${id.hridRoot}.v${id.majorVersion}"

        /** Key of the archetype referred to by [ref], e.g. `openEHR-EHR-CLUSTER.exam.v1` or `....v1.0.10`. */
        fun lineageKey(ref: String): String? =
            ARCHETYPE_REF_REGEX.matchEntire(ref.trim())?.let { it -> "${it.groupValues[1]}.v${it.groupValues[2]}" }

        private val ARCHETYPE_REF_REGEX: Regex = Regex("""^(.+)\.v([0-9]+)(\.[0-9].*)?$""")
        private val SPECIALISE_REGEX: Regex = Regex("""^speciali[sz]e\s*\n\s*(\S+)""", RegexOption.MULTILINE)
        private val DEFINITION_HEADER_REGEX: Regex = Regex("""^definition\s*$""", RegexOption.MULTILINE)
        private val NEXT_SECTION_HEADER_REGEX: Regex =
            Regex("""^(rules|rm_overlay|terminology|annotations|component_terminologies)\s*$""", RegexOption.MULTILINE)
    }

    // ---------------- Access ----------------

    val sourceFiles: Map<String, File> = sourceFiles

    /**
     * The ADL 1.4 node id codes of the archetype referred to by [parentRef] and its own parents, or
     * none if it can't be found or isn't ADL 1.4-coded.
     */
    fun lineageIdCodes(parentRef: String): Set<String> =
        lineageKey(parentRef)?.let { it -> lineageIdCodesForKey(it, mutableSetOf()) } ?: emptySet()

    // ---------------- Implementation ----------------

    private val cache: MutableMap<String, Set<String>> = mutableMapOf()

    private fun lineageIdCodesForKey(key: String, visited: MutableSet<String>): Set<String> {
        cache[key]?.let { it -> return it }
        if (!visited.add(key))
            return emptySet()
        val file = sourceFiles[key] ?: return emptySet()

        val text = String(Files.readAllBytes(file.toPath()), Charsets.UTF_8)
        val definition = definitionText(text)
        val result = if (definition != null && Adl14CodeConverter.isAdl14Coded(definition)) {
            val parentCodes = SPECIALISE_REGEX.find(text)?.groupValues?.get(1)
                ?.let { it -> lineageKey(it) }?.let { it -> lineageIdCodesForKey(it, visited) } ?: emptySet()
            Adl14CodeConverter.nodeIdCodes(definition) + parentCodes
        } else
            emptySet()

        cache[key] = result
        return result
    }

    /** The text of the `definition` section of the ADL source [text], if found. */
    private fun definitionText(text: String): String? {
        val header = DEFINITION_HEADER_REGEX.find(text) ?: return null
        val start = header.range.last + 1
        val end = NEXT_SECTION_HEADER_REGEX.find(text, start)?.range?.first ?: text.length
        return text.substring(start, end)
    }
}