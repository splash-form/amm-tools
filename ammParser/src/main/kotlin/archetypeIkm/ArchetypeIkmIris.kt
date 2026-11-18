package org.splashform.archetypeIkm

import org.splashform.aom2.model.archetype.InterfaceTags
import org.splashform.bmmOntology.IkmIriScheme
import org.splashform.bmmOntology.RmOntologyIris

/**
 * The IRIs of the IKM ontology of the archetype library [libraryName] based on one BMM model, in
 * [scheme]; readable, and the same on every run:
 *  - an archetype (or other artefact, see [IkmArtefactKind]): `…/id/ikmopenehr:archetype/<library>/<physical id>`;
 *  - an element of its definition: `…/id/ikmopenehr:<element class>/<library>/<physical id>/definition/<path tag>`,
 *    e.g. `…:attributeconstraint/ckm-mirror/openEHR-EHR-OBSERVATION.blood_pressure.v2.0.0/definition/data_id2_events`
 *    for the path `/data[id2]/events` (see [pathTag]); for an OPT, `…/<physical id>/opt/<path tag>`;
 *  - the ontology: `…/id/ontology/ikm-<safe model id>-<library>` ([ontologyName]).
 *
 * `<library>` is [librarySegment] of the library name.
 */
class ArchetypeIkmIris(libraryName: String, scheme: IkmIriScheme = IkmIriScheme.default) {

    companion object {
        /** Segment of the IRIs of the elements of the definition of an archetype. */
        const val DEFINITION_SEGMENT: String = "definition"

        /** Segment of the IRIs of the descriptions of an artefact, followed by the language. */
        const val DESCRIPTION_SEGMENT: String = "description"

        /** Segments of the IRIs of the terminology of an artefact (`terminology/main`, as in the IKM example), and of its parts. */
        const val TERMINOLOGY_SEGMENT: String = "terminology"
        const val MAIN_TERMINOLOGY_SEGMENT: String = "main"

        /**
         * Segment of the IRIs of the elements of the definition of an OPT (whose physical id is
         * that of its template, so its elements are told apart by this segment).
         */
        const val OPT_SEGMENT: String = "opt"

        /** Delimiter of the parts of a path tag. */
        const val PATH_TAG_DELIMITER: String = "_"

        /** Path of the root of a definition. */
        const val ROOT_PATH: String = "/"

        /** Path tag of the root of a definition (whose path, `/`, gives no tag). */
        const val ROOT_PATH_TAG: String = "root"

        /**
         * [path], a path in an archetype, as an IRI segment, as interface tags are made (see
         * [InterfaceTags.fromDescription]): `/`, `[`, `]`, `.` and other delimiters as `_` (one
         * for a run of them, none at the start or end), other characters transliterated to ASCII
         * letters and digits or removed, e.g. `/data[id2]/items[id3.1]/value` →
         * `data_id2_items_id3_1_value`; the root `/` → [ROOT_PATH_TAG].
         */
        fun pathTag(path: String): String = InterfaceTags.fromDescription(path, PATH_TAG_DELIMITER).ifEmpty { ROOT_PATH_TAG }

        /**
         * The library name [name] as a segment of IRIs and file names: in lower case, each run of
         * characters other than letters, digits, `.` and `_` as `-`, e.g. `CKM ADL2 mirror` →
         * `ckm-adl2-mirror`.
         */
        fun librarySegment(name: String): String =
            name.lowercase().replace(Regex("[^a-z0-9._]+"), "-").trim('-')
    }

    val scheme: IkmIriScheme = scheme

    /** The library name as a segment, see [librarySegment]. */
    val library: String = librarySegment(libraryName)

    init {
        require(library.isNotEmpty()) { "library name '$libraryName' gives no IRI segment" }
    }

    /** Name of the ontology of the archetypes of the library based on the model with [rmIris], e.g. `ikm-org.openehr_healthcare-ckm-mirror`. */
    fun ontologyName(rmIris: RmOntologyIris): String = "${rmIris.ontologyName}-$library"

    /** IRI of the ontology of the archetypes of the library based on the model with [rmIris]. */
    fun ontologyIri(rmIris: RmOntologyIris): String = scheme.ontology(ontologyName(rmIris))

    /** IRI of the artefact of [kind] with [physicalId]. */
    fun artefactIri(kind: IkmArtefactKind, physicalId: String): String = scheme.individual(kind.className, library, physicalId)

    /** Segment of the IRIs of the elements of the definition of an artefact of [kind]. */
    fun definitionSegment(kind: IkmArtefactKind): String =
        when (kind) {
            IkmArtefactKind.OPT -> OPT_SEGMENT
            else -> DEFINITION_SEGMENT
        }

    /**
     * IRI of the element of [kind] at [path] in the definition of the artefact with [physicalId],
     * by its [pathTag]; the [index]th of the elements with the same tag (from 1) has `_<index>`
     * appended, for more than one (e.g. unnamed alternatives, or paths giving the same tag).
     */
    fun elementIri(kind: IkmElementKind, physicalId: String, path: String, index: Int = 1, artefactKind: IkmArtefactKind = IkmArtefactKind.ARCHETYPE): String {
        val tag = pathTag(path)
        return scheme.individual(kind.className, library, physicalId, definitionSegment(artefactKind), if (index > 1) "$tag$PATH_TAG_DELIMITER$index" else tag)
    }

    /** IRI of the description in [language] of the artefact with [physicalId]: `…:modeldescription/<library>/<physical id>/description/<language>`. */
    fun descriptionIri(physicalId: String, language: String): String =
        scheme.individual(IkmElementKind.DESCRIPTION.className, library, physicalId, DESCRIPTION_SEGMENT, language)

    /**
     * IRI of the element of [kind] of the terminology of the artefact with [physicalId], identified
     * by [segments] after `terminology/main`: none for the terminology itself, the language and
     * code for a term, the key (a code, or the tag of a path) and terminology id for a binding,
     * the code for a value set.
     */
    fun terminologyIri(kind: IkmElementKind, physicalId: String, vararg segments: String): String =
        scheme.individual(kind.className, library, physicalId, TERMINOLOGY_SEGMENT, MAIN_TERMINOLOGY_SEGMENT, *segments)

    /** IRI of the root element of the definition of the artefact of [artefactKind] with [physicalId]. */
    fun rootIri(physicalId: String, artefactKind: IkmArtefactKind = IkmArtefactKind.ARCHETYPE): String =
        elementIri(IkmElementKind.OBJECT, physicalId, ROOT_PATH, artefactKind = artefactKind)
}
