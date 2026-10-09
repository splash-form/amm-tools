package org.splashform.ammUtils.objectGraph

/**
 * Hand-written replacement for the original flex/yacc-based OG_PATH parser
 * (`object_graph/path_parser/og_path_scanner.l`, `og_path_validator.y`), which parsed strings
 * such as "/items[at0001]/events[1]", "//data", "items[at0002]" into [OgPath] structures.
 *
 * The grammar is simple enough that a small recursive parser is clearer than porting the
 * lex/yacc machinery to the JVM (the same call was made for `BmmTypeNameParser` in bmm-tools).
 *
 * Grammar (from `og_path_validator.y` / `og_path_scanner.l`):
 * ```
 * path           := movable_path | absolute_path | relative_path
 * movable_path   := "//" relative_path
 * absolute_path  := "/" relative_path?
 * relative_path  := path_segment ("/" path_segment)*
 * path_segment   := attr_id ("[" predicate "]")?
 * attr_id        := [a-z][a-zA-Z0-9_]*
 * predicate      := any run of characters not containing '[', ']' or '\'
 * ```
 */
object OgPathParser {

    private val ATTRIBUTE_IDENTIFIER = Regex("[a-z][a-zA-Z0-9_]*")

    /** Parse [input] into a path, or null if it is not a syntactically valid OG path. */
    fun parse(input: String): OgPath? =
        try {
            parseOrThrow(input)
        } catch (e: IllegalArgumentException) {
            null
        }

    /** True if [input] is a syntactically valid OG path string. */
    fun isValid(input: String): Boolean = parse(input) != null

    private fun parseOrThrow(input: String): OgPath {
        require(input.isNotEmpty()) { "path string must not be empty" }

        var rest = input
        val movable = rest.startsWith(OgDefinitions.MOVABLE_LEADER)
        if (movable) {
            rest = rest.removePrefix(OgDefinitions.MOVABLE_LEADER)
        }
        val separator = OgDefinitions.SEGMENT_SEPARATOR.toString()
        val absolute = !movable && rest.startsWith(separator)
        if (absolute) {
            rest = rest.removePrefix(separator)
        }

        if (rest.isEmpty()) {
            require(absolute && !movable) { "an empty path must be absolute ('/'): $input" }
            return OgPath.makeRoot()
        }

        val segments = parseSegments(rest)
        require(segments.isNotEmpty()) { "path has no segments: $input" }

        val path = OgPath.makeRelative(segments.first())
        for (i in 1 until segments.size) {
            path.appendSegment(segments[i])
        }
        when {
            movable -> path.isMovable = true
            absolute -> path.isAbsolute = true
        }
        return path
    }

    private fun parseSegments(s: String): List<OgPathItem> {
        val segments = mutableListOf<OgPathItem>()
        var i = 0
        while (i < s.length) {
            val slash = s.indexOf(OgDefinitions.SEGMENT_SEPARATOR, i)
            val token = if (slash == -1) s.substring(i) else s.substring(i, slash)
            segments.add(parseSegment(token))
            i = if (slash == -1) s.length else slash + 1
        }
        return segments
    }

    private fun parseSegment(token: String): OgPathItem {
        require(token.isNotEmpty()) { "empty path segment" }
        val bracket = token.indexOf('[')
        if (bracket == -1) {
            require(ATTRIBUTE_IDENTIFIER.matches(token)) { "invalid attribute identifier: $token" }
            return OgPathItem(token)
        }
        require(token.endsWith("]")) { "unterminated predicate in segment: $token" }
        val attrName = token.substring(0, bracket)
        require(ATTRIBUTE_IDENTIFIER.matches(attrName)) { "invalid attribute identifier: $attrName" }
        val objectId = token.substring(bracket + 1, token.length - 1)
        require(objectId.isNotEmpty() && !objectId.contains('[') && !objectId.contains(']')) {
            "invalid predicate in segment: $token"
        }
        return OgPathItem(attrName, objectId)
    }
}
