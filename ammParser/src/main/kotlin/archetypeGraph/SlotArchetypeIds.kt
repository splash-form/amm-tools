package org.splashform.archetypeGraph

import org.splashform.aom2.model.constraint.ArchetypeSlot

/**
 * The major version ids of the archetypes named in the include constraints of an archetype slot
 * (`allow_archetype`), worked out from the regexes themselves, independently of any library: e.g.
 * `openEHR-EHR-CLUSTER\.anatomical_location(-[a-zA-Z0-9_]+)*\.v1|openEHR-EHR-CLUSTER\.device(-[a-zA-Z0-9_]+)*\.v1`
 * names `openEHR-EHR-CLUSTER.anatomical_location.v1` and `openEHR-EHR-CLUSTER.device.v1`.
 *
 * Each regex is reduced to the ids it names:
 *  - specialisation-suffix patterns (a character class repeated, optionally in a group, e.g.
 *    `(-[a-zA-Z0-9_]+)*`, `[a-zA-Z0-9_-]*`) are removed;
 *  - alternations, at the top level or in groups (e.g. `\.(person_name|organisation_name)\.`),
 *    are expanded;
 *  - escapes are removed, e.g. `\.` becomes `.`.
 *
 * Results that are not then a major version id, optionally followed by more version parts
 * (e.g. `.*`, `openEHR-EHR-CLUSTER.exam-finger*`), are [unresolved]. Of the major versions named
 * of an archetype, only the most recent is kept (see [latestVersions]), e.g. of
 * `openEHR-EHR-CLUSTER\.device\.v1|openEHR-EHR-CLUSTER\.device\.v2`, only
 * `openEHR-EHR-CLUSTER.device.v2`.
 */
class SlotArchetypeIds(slot: ArchetypeSlot) {

    companion object {
        /** A specialisation-suffix pattern: a repeated character class, optionally in a repeated group. */
        private val SUFFIX_PATTERN_REGEX: Regex = Regex("""\(-?\[[^\]]*][*+]?\)[*+]|\[[^\]]*][*+]""")

        private val ESCAPE_REGEX: Regex = Regex("""\\(.)""")

        /** Maximum number of alternatives a regex is expanded into. */
        private const val MAX_ALTERNATIVES: Int = 1000

        private const val GROUP_START: Char = '('
        private const val GROUP_END: Char = ')'
        private const val ALTERNATION: Char = '|'
        private const val ESCAPE: Char = '\\'
        private const val QUANTIFIERS: String = "?*+{"

        /** Separator of the major version part of a major version id, e.g. `.v2`. */
        private const val VERSION_SEPARATOR: String = ".v"

        /**
         * The most recent of the major version ids [ids] of each archetype, in the order of
         * [ids], e.g. `openEHR-EHR-CLUSTER.device.v2` of `openEHR-EHR-CLUSTER.device.v1` and
         * `openEHR-EHR-CLUSTER.device.v2`.
         */
        fun latestVersions(ids: Collection<String>): Set<String> {
            val latest = linkedMapOf<String, String>()
            ids.forEach { it ->
                val base = it.substringBeforeLast(VERSION_SEPARATOR)
                val current = latest[base]
                if (current == null || majorVersion(it) > majorVersion(current))
                    latest[base] = it
            }
            return latest.values.toCollection(linkedSetOf())
        }

        private fun majorVersion(id: String): Int = id.substringAfterLast(VERSION_SEPARATOR).toIntOrNull() ?: 0

        /** The ids named by [regex], and its alternatives that name none. */
        fun resolve(regex: String): Pair<Set<String>, List<String>> {
            val ids = linkedSetOf<String>()
            val unresolved = mutableListOf<String>()
            val reduced = regex.removePrefix("^").removeSuffix("$").replace(SUFFIX_PATTERN_REGEX, "")
            val alternatives = expand(reduced)
            if (alternatives == null)
                unresolved.add(regex)
            else
                alternatives.forEach { it ->
                    val candidate = it.replace(ESCAPE_REGEX, "$1")
                    when (val id = KgLibraryView.majorVersionId(candidate)) {
                        null -> unresolved.add(candidate)
                        else -> ids.add(id)
                    }
                }
            return latestVersions(ids) to unresolved
        }

        /** The strings [pattern] stands for, with alternations expanded; null if there are too many, or a group is quantified. */
        private fun expand(pattern: String): List<String>? {
            val alternatives = splitAlternatives(pattern)
            val result = mutableListOf<String>()
            alternatives.forEach { it ->
                val expanded = expandSequence(it) ?: return null
                result.addAll(expanded)
                if (result.size > MAX_ALTERNATIVES) return null
            }
            return result
        }

        /** [sequence] (with no top-level alternation) expanded: the product of its groups' alternatives. */
        private fun expandSequence(sequence: String): List<String>? {
            var result = listOf("")
            var i = 0
            while (i < sequence.length) {
                val c = sequence[i]
                val parts: List<String> = when (c) {
                    ESCAPE -> listOf(sequence.substring(i, minOf(i + 2, sequence.length))).also { i += 2 }
                    GROUP_START -> {
                        val end = matchingGroupEnd(sequence, i) ?: return null
                        if (end + 1 < sequence.length && sequence[end + 1] in QUANTIFIERS) return null
                        expand(sequence.substring(i + 1, end)).also { i = end + 1 } ?: return null
                    }
                    else -> listOf(c.toString()).also { i++ }
                }
                result = result.flatMap { prefix -> parts.map { part -> prefix + part } }
                if (result.size > MAX_ALTERNATIVES) return null
            }
            return result
        }

        /** [pattern] split at its top-level alternations. */
        private fun splitAlternatives(pattern: String): List<String> {
            val result = mutableListOf<String>()
            var depth = 0
            var start = 0
            var i = 0
            while (i < pattern.length) {
                when (pattern[i]) {
                    ESCAPE -> i++
                    GROUP_START -> depth++
                    GROUP_END -> depth--
                    ALTERNATION -> if (depth == 0) {
                        result.add(pattern.substring(start, i))
                        start = i + 1
                    }
                }
                i++
            }
            result.add(pattern.substring(start))
            return result
        }

        /** Index of the end of the group starting at [start] in [pattern], or null if it is not closed. */
        private fun matchingGroupEnd(pattern: String, start: Int): Int? {
            var depth = 0
            var i = start
            while (i < pattern.length) {
                when (pattern[i]) {
                    ESCAPE -> i++
                    GROUP_START -> depth++
                    GROUP_END -> if (--depth == 0) return i
                }
                i++
            }
            return null
        }
    }

    /** Major version ids named by the includes of the slot, the most recent of each archetype. */
    val ids: Set<String>

    /** Alternatives of the include regexes that name no archetype, e.g. `.*`. */
    val unresolved: List<String>

    init {
        val resolvedIds = linkedSetOf<String>()
        val unresolvedAlternatives = mutableListOf<String>()
        slot.includes.mapNotNull { it -> it.regexConstraint }.forEach { it ->
            val (regexIds, regexUnresolved) = resolve(it)
            resolvedIds.addAll(regexIds)
            unresolvedAlternatives.addAll(regexUnresolved)
        }
        ids = latestVersions(resolvedIds)
        unresolved = unresolvedAlternatives
    }
}
