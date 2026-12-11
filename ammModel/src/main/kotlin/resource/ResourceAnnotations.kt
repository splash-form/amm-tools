package org.splashform.resource

/**
 * Annotations on a resource, structured as follows:
 *
 *     documentation
 *         lang1
 *             path1
 *                 key: value
 *                 ...
 *             path2
 *                 ...
 *         lang2
 *             ...
 *
 * The population of languages can be sparse, i.e. it does not have the same requirement as other
 * parts of an archetype (a translation need not have annotations). Paths are either archetype
 * paths (containing at least one node id) or pure reference model paths.
 *
 * Conversion of the Eiffel `RESOURCE_ANNOTATIONS`, with `RESOURCE_ANNOTATION_PATH_TABLE` (a thin
 * wrapper around one language's path table) folded in. All tables keep insertion order, so that
 * annotations are written back in the order authored.
 *
 * Not converted: `matching_language_tag`/`has_matching_language_tag` (partial-tag matching, as for
 * [LinguisticResource]); `update_annotation_path`, only used by the ADL 1.5 converter.
 */
class ResourceAnnotations {

    // ---------------- Access ----------------

    /**
     * Documentary annotations, keyed by language, then by path, then by annotation key.
     * Annotations may be present for only one or some languages; if they are present for more
     * than one, the structures must match.
     */
    val documentation: MutableMap<String, MutableMap<String, MutableMap<String, String>>> = linkedMapOf()

    /** Annotations for [lang] at [path], or null if there are none. */
    fun annotationsAtPathInLang(lang: String, path: String): Map<String, String>? = documentation[lang]?.get(path)

    /** Annotations for [lang], keyed by path, or null if there are none. */
    fun pathTableForLanguage(lang: String): Map<String, Map<String, String>>? = documentation[lang]

    /** All annotation paths, in any language. */
    val paths: Set<String>
        get() = documentation.values.flatMapTo(linkedSetOf()) { it -> it.keys }

    // ---------------- Status Report ----------------

    fun hasLanguage(lang: String): Boolean = documentation.containsKey(lang)

    /** True if [path] is found in [documentation] for [lang]. */
    fun hasAnnotationAtPath(lang: String, path: String): Boolean = documentation[lang]?.containsKey(path) == true

    /** True if [path] is found in [documentation] for any language. */
    fun hasAnyAnnotationAtPath(path: String): Boolean = documentation.values.any { it -> it.containsKey(path) }

    fun isEmpty(): Boolean = documentation.isEmpty()

    // ---------------- Modification ----------------

    /** Add [pathTable] (annotations keyed by path) as the annotations for [lang]. */
    fun addAnnotationTable(pathTable: Map<String, Map<String, String>>, lang: String) {
        require(!hasLanguage(lang)) { "Language_not_present: $lang" }
        documentation[lang] = pathTable.mapValuesTo(linkedMapOf()) { (_, values) -> LinkedHashMap(values) }
    }

    /**
     * Merge [values] into the annotations for [lang] at [path]: each value replaces any existing
     * one with the same key; others are added.
     */
    fun mergeAnnotationItems(lang: String, path: String, values: Map<String, String>) {
        documentation.getOrPut(lang) { linkedMapOf() }.getOrPut(path) { linkedMapOf() }.putAll(values)
    }

    /** Add the single annotation [key]/[value] for [lang] at [path], replacing any existing one with the same key. */
    fun addValueAtPath(lang: String, path: String, key: String, value: String) {
        mergeAnnotationItems(lang, path, mapOf(key to value))
    }

    /** Merge the annotations of [other] into these. */
    fun merge(other: ResourceAnnotations) {
        other.documentation.forEach { (lang, pathTable) ->
            pathTable.forEach { (path, values) -> mergeAnnotationItems(lang, path, values) }
        }
    }

    fun removeLanguage(lang: String) {
        require(hasLanguage(lang)) { "Has_language: $lang" }
        documentation.remove(lang)
    }

    /**
     * Replace the languages of [documentation] by those of [sources], each made from the
     * languages it lists that have annotations, in order: each value replaces that of the same
     * path and key of the ones before (a regional variant over its language). Languages made
     * from none with annotations are left out.
     */
    fun composeLanguages(sources: Map<String, List<String>>) {
        val composed = ResourceAnnotations()
        sources.forEach { (lang, languages) ->
            languages.forEach { it -> documentation[it]?.forEach { (path, values) -> composed.mergeAnnotationItems(lang, path, values) } }
        }
        documentation.clear()
        documentation.putAll(composed.documentation)
    }

    // ---------------- Duplication ----------------

    fun deepCopy(): ResourceAnnotations = ResourceAnnotations().also { copy -> copy.merge(this) }
}
