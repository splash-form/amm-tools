package org.splashform.aom2.persistence

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Data transfer objects (DTOs) for the generic serialisation of compiled archetypes (see
 * [ArchetypeDtoSerialiser] and [ArchetypeDtoMaterialiser]). Each DTO holds only the primary state
 * of its AOM2 counterpart; everything derived (paths, indexes, parent links, caches) is rebuilt on
 * materialisation by the normal model construction API (see [DtoToAom]). Processing state of
 * constraint nodes (specialisation statuses, path compressibility) is not included either, since
 * it is derived after instantiation (by flattening, roll-up and comparison).
 *
 * Schema conventions:
 *  - polymorphic objects carry their type name in a `_type` attribute (the class discriminator
 *    set in [AomFormat]), in SPLASH BMM `Snake_case` style, set by `@SerialName` on each class;
 *  - attribute names are the snake_case AOM2 attribute names, set by `@SerialName` on each
 *    property, so that they are the same in every format;
 *  - optional and default-valued attributes are omitted when not set (`encodeDefaults = false`
 *    and `explicitNulls = false`), so that the output is compact.
 */

// ---------------- Envelope ----------------

/** Form of the archetype held in an [AomArchiveDto]. */
@Serializable
enum class AomForm {
    /** Source (differential) form. */
    @SerialName("src")
    SRC,

    /** Flat form. */
    @SerialName("flat")
    FLAT,

    /** Operational template. */
    @SerialName("opt")
    OPT;

    /** File name suffix for this form, before the format extension: `.diff`, `.flat` or `.opt`. */
    val fileSuffix: String
        get() = when (this) {
            SRC -> ".diff"
            FLAT -> ".flat"
            OPT -> ".opt"
        }
}

/** Identification of the source an archetype was compiled from. */
@Serializable
data class SourceInfoDto(
    @SerialName("build_uid") val buildUid: String? = null,
    /** Hash of the source, e.g. SHA-256, for checking cache currency. */
    val hash: String? = null
)

/**
 * The whole content of a serialised archetype file: an envelope of information about the
 * serialisation, plus the archetype, and for a template in source or flat form, its overlays.
 */
@Serializable
data class AomArchiveDto(
    val format: String,
    @SerialName("format_version") val formatVersion: String,
    val form: AomForm,
    @SerialName("compiler_version") val compilerVersion: String? = null,
    val created: String? = null,
    val source: SourceInfoDto? = null,
    /** Id of the BMM schema of the reference model of the archetype. */
    @SerialName("rm_id") val rmId: String? = null,
    /** True if RM multiplicities are included (OPT form only). */
    @SerialName("rm_included") val rmIncluded: Boolean = false,
    val archetype: ArchetypeDto,
    val overlays: List<ArchetypeDto> = emptyList()
)

// ---------------- Archetypes ----------------

/** An archetype of any kind. */
@Serializable
sealed class ArchetypeDto {
    abstract val archetypeId: String
    abstract val parentArchetypeId: String?
    abstract val isGenerated: Boolean
    abstract val definition: CComplexObjectDto
    abstract val rules: List<AssertionDto>?
    abstract val rmOverlay: RmOverlayDto?
    abstract val terminology: TerminologyDto
}

/** The authoring parts of an authored archetype. */
sealed interface AuthoredArchetypeParts {
    val adlVersion: String
    val rmRelease: String
    val uid: String?
    val buildUid: String?
    val isControlled: Boolean
    val otherMetadata: Map<String, String>
    val description: ResourceDescriptionDto
    val translations: Map<String, TranslationDetailsDto>
    val annotations: Map<String, Map<String, Map<String, String>>>?
}

@Serializable
@SerialName("Authored_archetype")
data class AuthoredArchetypeDto(
    @SerialName("archetype_id") override val archetypeId: String,
    @SerialName("parent_archetype_id") override val parentArchetypeId: String? = null,
    @SerialName("is_generated") override val isGenerated: Boolean = false,
    @SerialName("adl_version") override val adlVersion: String,
    @SerialName("rm_release") override val rmRelease: String,
    override val uid: String? = null,
    @SerialName("build_uid") override val buildUid: String? = null,
    @SerialName("is_controlled") override val isControlled: Boolean = false,
    @SerialName("other_metadata") override val otherMetadata: Map<String, String> = emptyMap(),
    override val description: ResourceDescriptionDto,
    override val translations: Map<String, TranslationDetailsDto> = emptyMap(),
    override val definition: CComplexObjectDto,
    override val rules: List<AssertionDto>? = null,
    @SerialName("rm_overlay") override val rmOverlay: RmOverlayDto? = null,
    override val terminology: TerminologyDto,
    override val annotations: Map<String, Map<String, Map<String, String>>>? = null
) : ArchetypeDto(), AuthoredArchetypeParts

@Serializable
@SerialName("Template")
data class TemplateDto(
    @SerialName("archetype_id") override val archetypeId: String,
    @SerialName("parent_archetype_id") override val parentArchetypeId: String? = null,
    @SerialName("is_generated") override val isGenerated: Boolean = false,
    @SerialName("adl_version") override val adlVersion: String,
    @SerialName("rm_release") override val rmRelease: String,
    override val uid: String? = null,
    @SerialName("build_uid") override val buildUid: String? = null,
    @SerialName("is_controlled") override val isControlled: Boolean = false,
    @SerialName("other_metadata") override val otherMetadata: Map<String, String> = emptyMap(),
    override val description: ResourceDescriptionDto,
    override val translations: Map<String, TranslationDetailsDto> = emptyMap(),
    override val definition: CComplexObjectDto,
    override val rules: List<AssertionDto>? = null,
    @SerialName("rm_overlay") override val rmOverlay: RmOverlayDto? = null,
    override val terminology: TerminologyDto,
    override val annotations: Map<String, Map<String, Map<String, String>>>? = null,
    /** Ids of the template's overlays. */
    @SerialName("overlay_ids") val overlayIds: List<String> = emptyList()
) : ArchetypeDto(), AuthoredArchetypeParts

@Serializable
@SerialName("Template_overlay")
data class TemplateOverlayDto(
    @SerialName("archetype_id") override val archetypeId: String,
    @SerialName("parent_archetype_id") override val parentArchetypeId: String? = null,
    @SerialName("is_generated") override val isGenerated: Boolean = false,
    override val definition: CComplexObjectDto,
    override val rules: List<AssertionDto>? = null,
    @SerialName("rm_overlay") override val rmOverlay: RmOverlayDto? = null,
    override val terminology: TerminologyDto
) : ArchetypeDto()

@Serializable
@SerialName("Operational_template")
data class OperationalTemplateDto(
    @SerialName("archetype_id") override val archetypeId: String,
    @SerialName("parent_archetype_id") override val parentArchetypeId: String? = null,
    @SerialName("is_generated") override val isGenerated: Boolean = false,
    @SerialName("adl_version") override val adlVersion: String,
    @SerialName("rm_release") override val rmRelease: String,
    override val uid: String? = null,
    @SerialName("build_uid") override val buildUid: String? = null,
    @SerialName("is_controlled") override val isControlled: Boolean = false,
    @SerialName("other_metadata") override val otherMetadata: Map<String, String> = emptyMap(),
    override val description: ResourceDescriptionDto,
    override val translations: Map<String, TranslationDetailsDto> = emptyMap(),
    override val definition: CComplexObjectDto,
    override val rules: List<AssertionDto>? = null,
    @SerialName("rm_overlay") override val rmOverlay: RmOverlayDto? = null,
    override val terminology: TerminologyDto,
    override val annotations: Map<String, Map<String, Map<String, String>>>? = null,
    @SerialName("component_terminologies") val componentTerminologies: Map<String, TerminologyDto> = emptyMap()
) : ArchetypeDto(), AuthoredArchetypeParts

/** An assertion, held as source text (as in the model). */
/** The `rm_overlay` section: the visibility settings, by path. */
@Serializable
data class RmOverlayDto(
    @SerialName("rm_visibility") val rmVisibility: Map<String, RmVisibilityDto> = emptyMap()
)

/** A visibility setting: `hide` or `show`, and an alias (a term code `terminology::code`). */
@Serializable
data class RmVisibilityDto(
    val visibility: String? = null,
    val alias: String? = null
)

@Serializable
data class AssertionDto(
    @SerialName("source_text") val sourceText: String,
    val tag: String? = null
)

// ---------------- Resource ----------------

@Serializable
data class ResourceDescriptionDto(
    @SerialName("original_language") val originalLanguage: String,
    @SerialName("lifecycle_state") val lifecycleState: String,
    @SerialName("original_author") val originalAuthor: Map<String, String> = emptyMap(),
    @SerialName("original_namespace") val originalNamespace: String? = null,
    @SerialName("original_publisher") val originalPublisher: String? = null,
    @SerialName("other_contributors") val otherContributors: List<String> = emptyList(),
    @SerialName("custodian_namespace") val custodianNamespace: String? = null,
    @SerialName("custodian_organisation") val custodianOrganisation: String? = null,
    val copyright: String? = null,
    val licence: String? = null,
    @SerialName("ip_acknowledgements") val ipAcknowledgements: Map<String, String> = emptyMap(),
    val references: Map<String, String> = emptyMap(),
    @SerialName("resource_package_uri") val resourcePackageUri: String? = null,
    @SerialName("conversion_details") val conversionDetails: Map<String, String> = emptyMap(),
    @SerialName("other_details") val otherDetails: Map<String, String> = emptyMap(),
    val details: Map<String, ResourceDescriptionItemDto> = emptyMap()
)

@Serializable
data class ResourceDescriptionItemDto(
    val language: String,
    val purpose: String,
    val use: String? = null,
    val misuse: String? = null,
    val keywords: List<String> = emptyList(),
    @SerialName("original_resource_uri") val originalResourceUri: Map<String, String> = emptyMap(),
    @SerialName("other_details") val otherDetails: Map<String, String> = emptyMap()
)

@Serializable
data class TranslationDetailsDto(
    val language: String,
    val author: Map<String, String> = emptyMap(),
    val accreditation: String? = null,
    @SerialName("other_details") val otherDetails: Map<String, String> = emptyMap()
)

// ---------------- Terminology ----------------

@Serializable
data class TerminologyDto(
    @SerialName("original_language") val originalLanguage: String,
    @SerialName("concept_code") val conceptCode: String,
    /** Keyed by language, then by code. */
    @SerialName("term_definitions") val termDefinitions: Map<String, Map<String, ArchetypeTermDto>> = emptyMap(),
    /** Keyed by terminology id, then by code or path. */
    @SerialName("term_bindings") val termBindings: Map<String, Map<String, String>> = emptyMap(),
    /** Keyed by value set (ac-) code. */
    @SerialName("value_sets") val valueSets: Map<String, ValueSetDto> = emptyMap(),
    /** Code-generation state: the last code created, and the highest codes at the terminology's level. */
    @SerialName("last_new_definition_code") val lastNewDefinitionCode: String? = null,
    @SerialName("highest_id_code") val highestIdCode: Int = 0,
    @SerialName("highest_value_code") val highestValueCode: Int = 0,
    @SerialName("highest_value_set_code") val highestValueSetCode: Int = 0,
    /** Highest child code index, keyed by parent code, for specialised codes at the terminology's level. */
    @SerialName("highest_redefined_code_index") val highestRedefinedCodeIndex: Map<String, Int> = emptyMap()
)

@Serializable
data class ArchetypeTermDto(
    val text: String,
    val description: String,
    /** The other items of the term, e.g. `comment` (see [org.splashform.aom2.model.terminology.ArchetypeTerm.otherItems]). */
    @SerialName("other_items") val otherItems: Map<String, String> = emptyMap()
)

@Serializable
data class ValueSetDto(
    val id: String,
    val members: List<String> = emptyList()
)

// ---------------- Constraint model ----------------

/** A multiplicity interval; [upper] is absent if the interval is upper-unbounded. */
@Serializable
data class MultiplicityDto(
    val lower: Int,
    val upper: Int? = null
)

@Serializable
data class CardinalityDto(
    val interval: MultiplicityDto,
    @SerialName("is_ordered") val isOrdered: Boolean = true,
    @SerialName("is_unique") val isUnique: Boolean = false
)

@Serializable
data class SiblingOrderDto(
    @SerialName("sibling_node_id") val siblingNodeId: String,
    @SerialName("is_before") val isBefore: Boolean = true
)

@Serializable
data class CAttributeDto(
    @SerialName("rm_attribute_name") val rmAttributeName: String,
    @SerialName("is_multiple") val isMultiple: Boolean = false,
    val existence: MultiplicityDto? = null,
    val cardinality: CardinalityDto? = null,
    @SerialName("differential_path") val differentialPath: String? = null,
    /** The constraint strength (`extensible`, `preferred`, `example`), if non-binding. */
    @SerialName("constraint_status") val constraintStatus: String? = null,
    val children: List<CObjectDto> = emptyList()
)

/**
 * Any object constraint node. [nodeId] is absent for a primitive object node with the default
 * (unidentified) node id.
 */
@Serializable
sealed class CObjectDto {
    abstract val rmTypeName: String?
    abstract val nodeId: String?
    abstract val occurrences: MultiplicityDto?
    abstract val siblingOrder: SiblingOrderDto?
    abstract val isDeprecated: Boolean
}

/**
 * A complex object node. Each attribute tuple is held as the names of its attributes; its rows
 * are the children of those attributes, as in the model.
 */
@Serializable
@SerialName("C_complex_object")
data class CComplexObjectDto(
    @SerialName("rm_type_name") override val rmTypeName: String,
    @SerialName("node_id") override val nodeId: String,
    override val occurrences: MultiplicityDto? = null,
    @SerialName("sibling_order") override val siblingOrder: SiblingOrderDto? = null,
    @SerialName("is_deprecated") override val isDeprecated: Boolean = false,
    val attributes: List<CAttributeDto> = emptyList(),
    @SerialName("attribute_tuples") val attributeTuples: List<List<String>> = emptyList(),
    /** The default value of the object (`.default matches {...}`): an object of single-valued attributes. */
    @SerialName("default_object") val defaultObject: CComplexObjectDto? = null
) : CObjectDto()

@Serializable
@SerialName("C_archetype_root")
data class CArchetypeRootDto(
    @SerialName("rm_type_name") override val rmTypeName: String,
    @SerialName("node_id") override val nodeId: String,
    override val occurrences: MultiplicityDto? = null,
    @SerialName("sibling_order") override val siblingOrder: SiblingOrderDto? = null,
    @SerialName("is_deprecated") override val isDeprecated: Boolean = false,
    val attributes: List<CAttributeDto> = emptyList(),
    @SerialName("attribute_tuples") val attributeTuples: List<List<String>> = emptyList(),
    @SerialName("archetype_ref") val archetypeRef: String,
    @SerialName("default_object") val defaultObject: CComplexObjectDto? = null
) : CObjectDto()

@Serializable
@SerialName("C_complex_object_proxy")
data class CComplexObjectProxyDto(
    @SerialName("rm_type_name") override val rmTypeName: String,
    @SerialName("node_id") override val nodeId: String,
    override val occurrences: MultiplicityDto? = null,
    @SerialName("sibling_order") override val siblingOrder: SiblingOrderDto? = null,
    @SerialName("is_deprecated") override val isDeprecated: Boolean = false,
    @SerialName("target_path") val targetPath: String
) : CObjectDto()

@Serializable
@SerialName("Archetype_slot")
data class ArchetypeSlotDto(
    @SerialName("rm_type_name") override val rmTypeName: String,
    @SerialName("node_id") override val nodeId: String,
    override val occurrences: MultiplicityDto? = null,
    @SerialName("sibling_order") override val siblingOrder: SiblingOrderDto? = null,
    @SerialName("is_deprecated") override val isDeprecated: Boolean = false,
    val includes: List<AssertionDto> = emptyList(),
    val excludes: List<AssertionDto> = emptyList(),
    @SerialName("is_closed") val isClosed: Boolean = false
) : CObjectDto()

@Serializable
data class ExternalReferenceDto(
    val value: String,
    val syntax: String
)

@Serializable
@SerialName("Constraint_ref")
data class ConstraintRefDto(
    @SerialName("rm_type_name") override val rmTypeName: String? = null,
    @SerialName("node_id") override val nodeId: String? = null,
    override val occurrences: MultiplicityDto? = null,
    @SerialName("sibling_order") override val siblingOrder: SiblingOrderDto? = null,
    @SerialName("is_deprecated") override val isDeprecated: Boolean = false,
    val target: String,
    @SerialName("external_reference") val externalReference: ExternalReferenceDto? = null
) : CObjectDto()

// ---------------- Primitive constraints ----------------

/**
 * A primitive constraint node. Its RM type name is implied by its type, and its node id is
 * generated on materialisation, so neither is stored ([rmTypeName] and [nodeId] are always null).
 */
@Serializable
sealed class CPrimitiveObjectDto : CObjectDto() {
    override val rmTypeName: String?
        get() = null

    override val nodeId: String?
        get() = null
}

/** A value interval; an absent bound means unbounded. */
@Serializable
data class IntervalDto<T>(
    val lower: T? = null,
    val upper: T? = null,
    @SerialName("lower_included") val lowerIncluded: Boolean = true,
    @SerialName("upper_included") val upperIncluded: Boolean = true
)

@Serializable
@SerialName("C_boolean")
data class CBooleanDto(
    override val occurrences: MultiplicityDto? = null,
    @SerialName("sibling_order") override val siblingOrder: SiblingOrderDto? = null,
    @SerialName("is_deprecated") override val isDeprecated: Boolean = false,
    val constraint: List<Boolean> = emptyList(),
    @SerialName("assumed_value") val assumedValue: Boolean? = null,
    @SerialName("default_value") val defaultValue: Boolean? = null
) : CPrimitiveObjectDto()

@Serializable
@SerialName("C_integer")
data class CIntegerDto(
    override val occurrences: MultiplicityDto? = null,
    @SerialName("sibling_order") override val siblingOrder: SiblingOrderDto? = null,
    @SerialName("is_deprecated") override val isDeprecated: Boolean = false,
    val constraint: List<IntervalDto<Int>> = emptyList(),
    @SerialName("assumed_value") val assumedValue: Int? = null,
    @SerialName("default_value") val defaultValue: Int? = null
) : CPrimitiveObjectDto()

/** Real values are held as strings, to preserve their exact decimal form. */
@Serializable
@SerialName("C_real")
data class CRealDto(
    override val occurrences: MultiplicityDto? = null,
    @SerialName("sibling_order") override val siblingOrder: SiblingOrderDto? = null,
    @SerialName("is_deprecated") override val isDeprecated: Boolean = false,
    val constraint: List<IntervalDto<String>> = emptyList(),
    @SerialName("assumed_value") val assumedValue: String? = null,
    @SerialName("default_value") val defaultValue: String? = null
) : CPrimitiveObjectDto()

/** Each constraint value is a literal string or a `/regex/`, as in the model. */
@Serializable
@SerialName("C_string")
data class CStringDto(
    override val occurrences: MultiplicityDto? = null,
    @SerialName("sibling_order") override val siblingOrder: SiblingOrderDto? = null,
    @SerialName("is_deprecated") override val isDeprecated: Boolean = false,
    val constraint: List<String> = emptyList(),
    @SerialName("assumed_value") val assumedValue: String? = null,
    @SerialName("default_value") val defaultValue: String? = null
) : CPrimitiveObjectDto()

/** Date / time / date-time / duration constraint, held as a pattern, as in the model. */
@Serializable
sealed class CTemporalDto : CPrimitiveObjectDto() {
    abstract val pattern: String?
    abstract val assumedValue: String?
    abstract val defaultValue: String?
}

@Serializable
@SerialName("C_date")
data class CDateDto(
    override val occurrences: MultiplicityDto? = null,
    @SerialName("sibling_order") override val siblingOrder: SiblingOrderDto? = null,
    @SerialName("is_deprecated") override val isDeprecated: Boolean = false,
    override val pattern: String? = null,
    @SerialName("assumed_value") override val assumedValue: String? = null,
    @SerialName("default_value") override val defaultValue: String? = null
) : CTemporalDto()

@Serializable
@SerialName("C_time")
data class CTimeDto(
    override val occurrences: MultiplicityDto? = null,
    @SerialName("sibling_order") override val siblingOrder: SiblingOrderDto? = null,
    @SerialName("is_deprecated") override val isDeprecated: Boolean = false,
    override val pattern: String? = null,
    @SerialName("assumed_value") override val assumedValue: String? = null,
    @SerialName("default_value") override val defaultValue: String? = null
) : CTemporalDto()

@Serializable
@SerialName("C_date_time")
data class CDateTimeDto(
    override val occurrences: MultiplicityDto? = null,
    @SerialName("sibling_order") override val siblingOrder: SiblingOrderDto? = null,
    @SerialName("is_deprecated") override val isDeprecated: Boolean = false,
    override val pattern: String? = null,
    @SerialName("assumed_value") override val assumedValue: String? = null,
    @SerialName("default_value") override val defaultValue: String? = null
) : CTemporalDto()

@Serializable
@SerialName("C_duration")
data class CDurationDto(
    override val occurrences: MultiplicityDto? = null,
    @SerialName("sibling_order") override val siblingOrder: SiblingOrderDto? = null,
    @SerialName("is_deprecated") override val isDeprecated: Boolean = false,
    override val pattern: String? = null,
    @SerialName("assumed_value") override val assumedValue: String? = null,
    @SerialName("default_value") override val defaultValue: String? = null
) : CTemporalDto()

/**
 * Terminology code constraint: [constraint] is a single at- or ac-code; [valueSetTerms] is the
 * expansion of an ac-code, if done (flat forms); [constraintStatus] is the model's
 * [org.splashform.aom2.model.primitive.ConstraintStatus] name (lower case).
 */
@Serializable
@SerialName("C_terminology_code")
data class CTerminologyCodeDto(
    override val occurrences: MultiplicityDto? = null,
    @SerialName("sibling_order") override val siblingOrder: SiblingOrderDto? = null,
    @SerialName("is_deprecated") override val isDeprecated: Boolean = false,
    val constraint: String? = null,
    @SerialName("constraint_status") val constraintStatus: String? = null,
    @SerialName("value_set_terms") val valueSetTerms: List<String> = emptyList(),
    @SerialName("assumed_value") val assumedValue: String? = null,
    @SerialName("default_value") val defaultValue: String? = null
) : CPrimitiveObjectDto()
