package obsolete

import org.splashform.aom2.model.archetype.AmmDefinitions
import org.splashform.aom2.model.archetype.ArchetypeHrid

/**
 * A thumbnail version of a legacy (i.e. single file) ADL2 source file, built by [ArchetypeMiniParser]
 * from just its header, sufficient to build the archetype directory.
 *
 * Converted from the Eiffel `ARCHETYPE_THUMBNAIL`.
 *
 * ADL 1.4 support (`is_legacy`, and the Eiffel original's `adl_14_version` fallback when
 * [adlVersion] isn't a recognised standard version) is not converted — this toolchain only
 * handles ADL2 archetypes so far.
 *
 * TODO: Obsolete; delete in future.
 */
class ArchetypeThumbnail(path: String) {

    var parseErrors: String = ""

    fun hasErrors(): Boolean {
        return parseErrors.isNotEmpty()
    }

    val path: String = path
    var adlVersion: String = ""
    var id: String = ""
    var artefactType: String = ""
    var isDifferential: Boolean = false
    var isGenerated: Boolean = false

    val archetypeId: ArchetypeHrid
        get() {
            return if (!hasErrors())
                ArchetypeHrid.Companion.makeFromString(id)
            else
                ArchetypeHrid.Companion.makeDefault()
        }

    /** Id of the specialisation parent of this archetype, if any. */
    var parentArchetypeId: String = ""

    var otherDetails: Map<String, String>? = null

    /** True if [artefactType] is any type other than archetype. */
    val isTemplate: Boolean
        get() = artefactType == AmmDefinitions.ARTEFACT_TYPE_TEMPLATE

    /** True if a 'specialise' statement with a parent archetype id was found. */
    val isSpecialised: Boolean
        get() = !parentArchetypeId.isEmpty()

    /** True if the differential form was generated. */
    val differentialGenerated: Boolean
        get() = isDifferential && isGenerated

    fun addError(err: String) {
        if (!hasErrors())
            parseErrors += "Errors found in mini-parse of archetype $path:\n"
        parseErrors += "    $err\n"
    }
}