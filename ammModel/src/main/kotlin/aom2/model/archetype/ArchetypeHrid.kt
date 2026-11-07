package org.splashform.aom2.model.archetype

/**
 * Multi-axial human-readable archetype identifier of the form:
 * `[namespace::]qualified_rm_class.domain_concept.version`, where:
 *  - `qualified_rm_class` = `rm_publisher-rm_package-rm_class`
 *  - `domain_concept` = concept name, including specialised parts separated by '-'s
 *  - `version` = `vN.M.P[-rc.B|-alpha.B]` (or just `vN` for ADL 1.4 ids)
 *
 * Merges the Eiffel `ARCHETYPE_HRID` and its hand-built `ARCHETYPE_HRID_PARSER` into one class,
 * the same way `OgPath` merges `OG_PATH` and its parser in `ammUtils` — the parser is a small
 * internal implementation detail, not independently useful.
 */
class ArchetypeHrid private constructor(
    rmPublisher: String,
    rmPackage: String,
    rmClass: String,
    conceptId: String,
    releaseVersion: String,
    versionStatus: String,
    buildCount: String,
    namespace: String?,
    isAdl14Id: Boolean
) {
    init {
        require(rmPublisher.isNotEmpty()) { "Rm_publisher_validity" }
        require(rmPackage.isNotEmpty()) { "Rm_closure_validity" }
        require(rmClass.isNotEmpty()) { "Rm_class" }
        require(conceptId.isNotEmpty()) { "Concept_id_validity" }
        require(releaseVersion.isNotEmpty()) { "Release_version_validity" }
    }

    companion object {
        const val AXIS_SEPARATOR: Char = '.'
        const val SECTION_SEPARATOR: Char = '-'
        const val VERSION_STATUS_SEPARATOR: Char = '-'
        const val NAMESPACE_SEPARATOR: String = "::"
        const val VERSION_DELIMITER: String = "v"
        private const val VS_RELEASED: String = ""
        private const val VS_BUILD: String = "+"

        private val NAMESPACE_REGEX = """[a-zA-Z][a-zA-Z0-9_]+(\.[a-zA-Z][a-zA-Z0-9_]+)*"""
        private val QUALIFIED_RM_CLASS_REGEX = """[a-zA-Z][a-zA-Z0-9_]+(-[a-zA-Z][a-zA-Z0-9_]+){2}"""
        private val CONCEPT_ID_REGEX = """[a-zA-Z0-9][a-zA-Z0-9_]+(-[a-zA-Z0-9_]+)*"""
        private val MAJOR_VERSION_REGEX = """v[0-9]+"""
        private val VERSION_REGEX = """v[0-9]+(\.[0-9]+){2}((-rc|-alpha)(\.[0-9]+)?)?"""
        private val VERSION_REFERENCE_REGEX = """v[0-9]+(\.[0-9]+){0,2}"""
        private val ROOT_REGEX = "($NAMESPACE_REGEX$NAMESPACE_SEPARATOR)?$QUALIFIED_RM_CLASS_REGEX\\.$CONCEPT_ID_REGEX"

        private val ADL14_ID_MATCHER = Regex("^$QUALIFIED_RM_CLASS_REGEX\\.$CONCEPT_ID_REGEX\\.$MAJOR_VERSION_REGEX$")
        private val ADL2_ID_MATCHER = Regex("^$ROOT_REGEX\\.$VERSION_REGEX$")
        private val ADL2_REF_MATCHER = Regex("^$ROOT_REGEX\\.$VERSION_REFERENCE_REGEX$")
        private val ADL2_OPEN_REF_MATCHER = Regex("^$ROOT_REGEX(\\.$VERSION_REFERENCE_REGEX)?$")

        /** Default version status symbol texts, matching the Eiffel `VERSION_STATUSES`. */
        private val VERSION_STATUS_SYMBOL_TEXTS: Map<String, String> = mapOf(
            "alpha" to "$VERSION_STATUS_SEPARATOR" + "alpha.",
            "beta" to "$VERSION_STATUS_SEPARATOR" + "beta.",
            "rc" to "$VERSION_STATUS_SEPARATOR" + "rc.",
            VS_RELEASED to "",
            VS_BUILD to VS_BUILD
        )

        /** Version statuses in order of maturity, for [compareVersionTo]. */
        private val VERSION_STATUS_ORDER: List<String> = listOf("alpha", "beta", "rc", VS_RELEASED, VS_BUILD)

        fun make(
            rmPublisher: String,
            rmPackage: String,
            rmClass: String,
            conceptId: String,
            releaseVersion: String,
            versionStatus: String = VS_RELEASED,
            buildCount: String = "0"
        ): ArchetypeHrid {
            require(isValidIdSegment(rmPublisher)) { "Valid_rm_publisher" }
            require(isValidIdSegment(rmPackage)) { "Valid_rm_publisher" }
            require(isValidIdSegment(rmClass)) { "Valid_rm_publisher" }
            require(isValidConceptId(conceptId)) { "Valid_concept_id" }
            require(buildCount.toIntOrNull()?.let { it >= 0 } == true) { "Valid_commit_number" }
            return ArchetypeHrid(rmPublisher, rmPackage, rmClass, conceptId, releaseVersion, versionStatus, buildCount, null, false)
        }

        fun makeAdl14(rmPublisher: String, rmPackage: String, rmClass: String, conceptId: String, version: String): ArchetypeHrid {
            require(version.toIntOrNull() != null) { "Valid_version" }
            return make(rmPublisher, rmPackage, rmClass, conceptId, "$version.0.0", VS_RELEASED, "0")
                .also { it.isAdl14Id = true }
        }

        fun makeNamespaced(
            namespace: String,
            rmPublisher: String,
            rmPackage: String,
            rmClass: String,
            conceptId: String,
            releaseVersion: String,
            versionStatus: String,
            buildCount: String
        ): ArchetypeHrid {
            require(isValidNamespace(namespace)) { "Valid_namespace" }
            return make(rmPublisher, rmPackage, rmClass, conceptId, releaseVersion, versionStatus, buildCount)
                .also { it.namespace = namespace }
        }

        /** Create a new id for a given RM publisher/package/class, e.g. "openEHR-EHR-ENTRY". */
        fun makeNew(qualifiedRmClass: String): ArchetypeHrid {
            require(QUALIFIED_RM_CLASS_REGEX.toRegex().matches(qualifiedRmClass)) { "valid_qualified_rm_class" }
            val parts = qualifiedRmClass.split(SECTION_SEPARATOR)
            return ArchetypeHrid("openEHR", "EHR", "ENTRY", "any", "0.0.1", VS_RELEASED, "0", null, false).also {
                it.rmPublisher = parts[0]
                it.rmPackage = parts[1]
                it.rmClass = parts[2]
            }
        }

        /** Make from a string recognised by either the ADL 1.4 or ADL 2 id matcher. */
        fun makeFromString(id: String): ArchetypeHrid {
            require(isValidAdl2Id(id) || isValidAdl14Id(id)) { "Valid_id" }
            return parse(id)
        }

        /** Make from an ADL 2 reference string (full, partial, or major-version-only). */
        fun makeRefFromString(ref: String): ArchetypeHrid {
            require(isValidOpenRef(ref)) { "Valid_id" }
            return parse(ref)
        }

        /** A default id: openEHR-EHR-ENTRY.any.v0.0.1. */
        fun makeDefault(): ArchetypeHrid = make("openEHR", "EHR", "ENTRY", "any", "0.0.1")

        fun isValidAdl2Id(id: String): Boolean = ADL2_ID_MATCHER.matches(id)
        fun isValidAdl14Id(id: String): Boolean = ADL14_ID_MATCHER.matches(id)
        fun isValidRef(ref: String): Boolean = ADL2_REF_MATCHER.matches(ref)
        fun isValidOpenRef(ref: String): Boolean = ADL2_OPEN_REF_MATCHER.matches(ref)
        fun isValidId(id: String): Boolean = isValidAdl2Id(id) || isValidAdl14Id(id)

        fun isValidIdSegment(segment: String): Boolean = Regex("""^[a-zA-Z][a-zA-Z0-9_]+$""").matches(segment)
        fun isValidConceptId(conceptId: String): Boolean = Regex("^$CONCEPT_ID_REGEX$").matches(conceptId)
        fun isValidNamespace(namespace: String): Boolean = Regex("^$NAMESPACE_REGEX$").matches(namespace)

        fun makeQualifiedRmClassName(anRmPublisherShortId: String, anRmPackage: String, anRmClass: String): String =
            "${makeQualifiedRmClassName(anRmPublisherShortId, anRmPackage)}$SECTION_SEPARATOR$anRmClass"

        fun makeQualifiedRmClassName(anRmPublisherShortId: String, anRmPackage: String): String =
            "$anRmPublisherShortId$SECTION_SEPARATOR$anRmPackage"

        private fun parse(id: String): ArchetypeHrid {
            var namespace: String? = null
            var rest = id
            val nsIdx = id.indexOf(NAMESPACE_SEPARATOR)

            if (isValidAdl2Id(id) || (isValidOpenRef(id) && nsIdx >= 0)) {
                if (nsIdx >= 0) {
                    namespace = id.substring(0, nsIdx)
                    rest = id.substring(nsIdx + NAMESPACE_SEPARATOR.length)
                }
                val parts = rest.split(AXIS_SEPARATOR)
                val qualClassParts = parts[0].split(SECTION_SEPARATOR)
                val rmPublisher = qualClassParts[0]
                val rmPackage = qualClassParts[1]
                val rmClass = qualClassParts[2]
                val conceptId = parts.getOrElse(1) { "" }

                if (parts.size < 3) {
                    // Open reference with no version section at all.
                    return make(rmPublisher, rmPackage, rmClass, conceptId, "0.0.0").also { it.namespace = namespace }
                }

                val majorPart = parts[2].substring(VERSION_DELIMITER.length)
                val releaseVersionBuilder = StringBuilder(majorPart)
                var versionStatus = VS_RELEASED
                var buildCount = "0"

                if (parts.size > 3) {
                    releaseVersionBuilder.append(AXIS_SEPARATOR).append(parts[3])
                }
                if (parts.size > 4) {
                    val last = parts[4]
                    val symPos = last.indexOf(VERSION_STATUS_SEPARATOR)
                    if (symPos >= 0) {
                        releaseVersionBuilder.append(AXIS_SEPARATOR).append(last.substring(0, symPos))
                        versionStatus = last.substring(symPos + 1)
                        if (parts.size > 5) buildCount = parts[5]
                    } else {
                        val plusPos = last.indexOf(VS_BUILD)
                        if (plusPos >= 0) {
                            releaseVersionBuilder.append(AXIS_SEPARATOR).append(last.substring(0, plusPos))
                            versionStatus = VS_BUILD
                            buildCount = last.substring(plusPos + 1)
                        } else {
                            releaseVersionBuilder.append(AXIS_SEPARATOR).append(last)
                        }
                    }
                }

                val result = make(rmPublisher, rmPackage, rmClass, conceptId, releaseVersionBuilder.toString(), versionStatus, buildCount)
                result.namespace = namespace
                return result
            } else {
                // ADL 1.4 id: qualified_rm_class.concept_id.vN
                val parts = id.split(AXIS_SEPARATOR)
                val qualClassParts = parts[0].split(SECTION_SEPARATOR)
                val releaseVersion = parts[2].substring(VERSION_DELIMITER.length) + ".0.0"
                return makeAdl14(qualClassParts[0], qualClassParts[1], qualClassParts[2], parts[1], parts[2].substring(VERSION_DELIMITER.length))
                    .also { it.releaseVersion = releaseVersion }
            }
        }
    }

    /** Reverse-domain-name namespace identifier. */
    var namespace: String? = namespace
        private set

    val namespaceString: String
        get() = namespace ?: ""

    var rmPublisher: String = rmPublisher
        private set

    /** Name of the package in whose closure [rmClass] is found. */
    var rmPackage: String = rmPackage
        private set

    /** Name of the root class of this archetype. */
    var rmClass: String = rmClass
        private set

    /** e.g. "openEHR-EHR-OBSERVATION". */
    val qualifiedRmClass: String
        get() = makeQualifiedRmClassName(rmPublisher, rmPackage, rmClass)

    /** The interface form of the id, i.e. down to the major version. */
    val semanticId: String
        get() = "$hridRoot$AXIS_SEPARATOR$VERSION_DELIMITER$majorVersion"

    /** The short concept name of the archetype, as used in the multi-axial id. */
    var conceptId: String = conceptId
        private set

    /** Short concept part of id + version, e.g. "blood_pressure.v2". */
    val conceptIdVersion: String
        get() = "$conceptId$AXIS_SEPARATOR$VERSION_DELIMITER$versionId"

    /** The root part of the id, excluding any version information. */
    val hridRoot: String
        get() = buildString {
            namespace?.let { append(it).append(NAMESPACE_SEPARATOR) }
            append(qualifiedRmClass).append(AXIS_SEPARATOR).append(conceptId)
        }

    /** The full numeric version, consisting of 3 parts, e.g. "1.8.2". */
    var releaseVersion: String = releaseVersion

    val majorVersion: String
        get() = releaseVersion.substring(0, releaseVersion.indexOf(AXIS_SEPARATOR))

    val minorVersion: String
        get() {
            val p = releaseVersion.indexOf(AXIS_SEPARATOR) + 1
            return releaseVersion.substring(p, releaseVersion.indexOf(AXIS_SEPARATOR, p))
        }

    val patchVersion: String
        get() {
            val p = releaseVersion.indexOf(AXIS_SEPARATOR) + 1
            return releaseVersion.substring(releaseVersion.indexOf(AXIS_SEPARATOR, p) + 1)
        }

    /** Status of version: release candidate, released, build, alpha, beta. */
    var versionStatus: String = versionStatus

    /** Build/commit number of this archetype. */
    val buildCount: String = buildCount

    /** The 'physical' form of the id, i.e. with complete version information. */
    val physicalId: String
        get() = "$hridRoot$AXIS_SEPARATOR$VERSION_DELIMITER$versionId"

    /** Full version identifier, based on [releaseVersion] and lifecycle, e.g. "1.8.2-rc.4". */
    val versionId: String
        get() = buildString {
            append(releaseVersion)
            if (versionStatus != VS_RELEASED) {
                append(VERSION_STATUS_SYMBOL_TEXTS[versionStatus] ?: "")
                val count = buildCount.toIntOrNull() ?: 0
                if (count > 0) {
                    append(buildCount)
                } else if (isNotEmpty()) {
                    deleteCharAt(length - 1)
                }
            }
        }

    var isAdl14Id: Boolean = isAdl14Id
        private set

    fun asString(): String = physicalId

    /** Form of [asString] legal on most file systems. */
    fun asFilename(): String = physicalId.replace(NAMESPACE_SEPARATOR, "__")

    /**
     * Compare the version of this id with that of [other]: negative, zero or positive as this
     * version is older than, the same as, or newer than [other]'s. Release versions are compared
     * numerically, then by version status (alpha < beta < rc < released < build), then by build
     * count, e.g. 1.0.3 < 1.0.4-alpha < 1.0.4-rc.2 < 1.0.4.
     */
    fun compareVersionTo(other: ArchetypeHrid): Int =
        compareValuesBy(this, other,
            { it -> it.majorVersion.toIntOrNull() ?: 0 },
            { it -> it.minorVersion.toIntOrNull() ?: 0 },
            { it -> it.patchVersion.toIntOrNull() ?: 0 },
            { it -> VERSION_STATUS_ORDER.indexOf(it.versionStatus) },
            { it -> it.buildCount.toIntOrNull() ?: 0 }
        )

    fun setConceptId(conceptId: String) {
        require(isValidConceptId(conceptId)) { "valid_concept_id" }
        this.conceptId = conceptId
    }

    override fun equals(other: Any?): Boolean = other is ArchetypeHrid && physicalId == other.physicalId

    override fun hashCode(): Int = physicalId.hashCode()

    override fun toString(): String = asString()
}
