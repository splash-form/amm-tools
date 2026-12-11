package org.splashform.aom2.persistence

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.archetype.OperationalTemplate
import org.splashform.aom2.model.archetype.Template
import org.splashform.grammarUtils.Logger
import java.time.Instant

/**
 * Formats in which compiled archetypes can be serialised by [ArchetypeDtoSerialiser]. Since the
 * DTO layer ([AomDtos]) is format-independent, each format is just an encoder / decoder of
 * [AomArchiveDto]; others (e.g. YAML via `kaml`, CBOR, ProtoBuf) can be added in the same way.
 */
enum class AomFormat(
    /** Extension of files in this format, e.g. `.json`. */
    val fileExtension: String
) {
    JSON(".json") {
        override fun encode(archive: AomArchiveDto): ByteArray = AOM_JSON.encodeToString(AomArchiveDto.serializer(), archive).toByteArray(Charsets.UTF_8)

        override fun decode(content: ByteArray): AomArchiveDto = AOM_JSON.decodeFromString(AomArchiveDto.serializer(), content.toString(Charsets.UTF_8))
    };

    abstract fun encode(archive: AomArchiveDto): ByteArray

    abstract fun decode(content: ByteArray): AomArchiveDto
}

/** The JSON configuration: `_type` type marking, compact (no defaults or nulls), pretty-printed. */
@OptIn(ExperimentalSerializationApi::class)
private val AOM_JSON: Json = Json {
    classDiscriminator = "_type"
    encodeDefaults = false
    explicitNulls = false
    prettyPrint = true
}

/**
 * Serialiser of a compiled archetype (in source, flat or OPT form) to a single file in an
 * [AomFormat], as an [AomArchiveDto]: an envelope plus the archetype and, for a template in
 * source or flat form, its overlays. The result can be materialised by
 * [ArchetypeDtoMaterialiser] without any parsing beyond the generic decoding of the format.
 */
object ArchetypeDtoSerialiser {

    /** Name of the format of the content, in the envelope. */
    const val FORMAT_NAME: String = "splash-aom2"

    /** Version of the format; the major version changes on incompatible changes. */
    const val FORMAT_VERSION: String = "1.0"

    /** File name of the serialised form [form] of the archetype [archetypeId] in [format], e.g. `<archetype_id>.flat.json`. */
    fun fileName(archetypeId: ArchetypeHrid, form: AomForm, format: AomFormat): String =
        archetypeId.asFilename() + form.fileSuffix + format.fileExtension

    /**
     * The archive DTO of [archetyped] in [form], with [overlays] for a template in source or flat
     * form. [rmIncluded] records that [archetyped] (an OPT) has the RM multiplicities applied;
     * the RM overlaying itself is done by the caller.
     */
    fun archive(
        archetyped: Archetyped,
        form: AomForm,
        overlays: List<Archetyped> = emptyList(),
        rmIncluded: Boolean = false,
        rmId: String? = null,
        compilerVersion: String? = null,
        source: SourceInfoDto? = null,
        created: Instant? = Instant.now()
    ): AomArchiveDto {
        require(!rmIncluded || form == AomForm.OPT) { "RM multiplicities can only be included in the OPT form" }
        require((form == AomForm.OPT) == (archetyped is OperationalTemplate)) { "form $form is not valid for ${archetyped::class.simpleName}" }
        require(overlays.isEmpty() || (archetyped is Template && form != AomForm.OPT)) { "overlays only allowed with a template in source or flat form" }
        require(form == AomForm.SRC || archetyped.isFlat) { "archetype ${archetyped.archetypeId.physicalId} is not in flat form" }
        return AomArchiveDto(
            format = FORMAT_NAME,
            formatVersion = FORMAT_VERSION,
            form = form,
            compilerVersion = compilerVersion,
            created = created?.toString(),
            source = source,
            rmId = rmId,
            rmIncluded = rmIncluded,
            archetype = AomToDto.archetype(archetyped),
            overlays = overlays.map { it -> AomToDto.archetype(it) }
        )
    }

    /** [archetyped] etc. (as for [archive]) serialised in [format]. */
    fun serialise(
        archetyped: Archetyped,
        form: AomForm,
        format: AomFormat,
        overlays: List<Archetyped> = emptyList(),
        rmIncluded: Boolean = false,
        rmId: String? = null,
        compilerVersion: String? = null,
        source: SourceInfoDto? = null,
        created: Instant? = Instant.now()
    ): ByteArray = format.encode(archive(archetyped, form, overlays, rmIncluded, rmId, compilerVersion, source, created))
}

/**
 * The result of materialising a serialised archetype: the information from the envelope, plus
 * the archetype and any template overlays, as model objects.
 */
class AomArchive(
    form: AomForm,
    rmIncluded: Boolean,
    rmId: String?,
    compilerVersion: String?,
    created: String?,
    source: SourceInfoDto?,
    archetyped: Archetyped,
    overlays: List<Archetyped>
) {
    val form: AomForm = form

    /** True if RM multiplicities are included in [archetyped] (an OPT), which must then not be RM-overlaid again. */
    val rmIncluded: Boolean = rmIncluded

    val rmId: String? = rmId

    val compilerVersion: String? = compilerVersion

    val created: String? = created

    val source: SourceInfoDto? = source

    val archetyped: Archetyped = archetyped

    val overlays: List<Archetyped> = overlays
}

/**
 * Materialiser of archetypes serialised by [ArchetypeDtoSerialiser]: decodes the content, and
 * converts the DTOs to model objects ([DtoToAom]). No validation is done, apart from checking
 * the format and that the BMM schema of the archetype's reference model is available; the
 * result is marked as valid.
 */
object ArchetypeDtoMaterialiser {

    /**
     * The archive serialised in [content] in [format], or null if it can't be materialised, in
     * which case the reason is passed to [onError]. [rmAvailable] is true if the BMM schema of the
     * reference model of an archetype id is available.
     */
    fun materialise(
        content: ByteArray,
        format: AomFormat,
        rmAvailable: (ArchetypeHrid) -> Boolean,
        onError: (String) -> Unit = { msg -> Logger.error { msg } }
    ): AomArchive? {
        val result = try {
            val dto = format.decode(content)
            val archetypeId = ArchetypeHrid.makeFromString(dto.archetype.archetypeId)
            when {
                dto.format != ArchetypeDtoSerialiser.FORMAT_NAME -> {
                    onError("unknown format '${dto.format}'")
                    null
                }

                majorVersion(dto.formatVersion) != majorVersion(ArchetypeDtoSerialiser.FORMAT_VERSION) -> {
                    onError("unsupported format version ${dto.formatVersion} (current version ${ArchetypeDtoSerialiser.FORMAT_VERSION})")
                    null
                }

                !rmAvailable(archetypeId) -> {
                    onError("no reference model available for ${archetypeId.physicalId}")
                    null
                }

                else -> {
                    val isDifferential = dto.form == AomForm.SRC
                    AomArchive(
                        dto.form, dto.rmIncluded, dto.rmId, dto.compilerVersion, dto.created, dto.source,
                        DtoToAom.archetype(dto.archetype, isDifferential),
                        dto.overlays.map { it -> DtoToAom.archetype(it, isDifferential) }
                    )
                }
            }
        } catch (e: Exception) {
            onError("materialisation failed: ${e::class.simpleName}: ${e.message}")
            null
        }
        return result
    }

    private fun majorVersion(version: String): String = version.substringBefore('.')
}
