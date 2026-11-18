package org.splashform.archetypeIkm

import org.splashform.aom2.model.archetype.InterfaceTags
import org.splashform.bmmOntology.IkmIriScheme
import org.splashform.bmmOntology.RmOntologyIris

/**
 * The IRIs of the IKM ontology of the archetype library [libraryName] based on one BMM model, in
 * [scheme]; readable, and the same on every run:
 *  - an archetype (or other artefact): `…/id/ikmopenehr:archetype/<library>/<physical id>`;
 *  - an element of its definition: `…/id/ikmopenehr:<element class>/<library>/<physical id>/definition/<path tag>`,
 *    e.g. `…:attributeconstraint/ckm-mirror/openEHR-EHR-OBSERVATION.blood_pressure.v2.0.0/definition/data_id2_events`
 *    for the path `/data[id2]/events` (see [pathTag]);
 *  - the ontology: `…/id/ontology/ikm-<safe model id>-<library>` ([ontologyName]).
 *
 * `<library>` is [librarySegment] of the library name.
 */
class ArchetypeIkmIris(libraryName: String, scheme: IkmIriScheme = IkmIriScheme.default) {

    companion object {
        /** Segment of the IRIs of the elements of the definition of an archetype. */
        const val DEFINITION_SEGMENT: String = "definition"

        /** Delimiter of the parts of a path tag. */
        const val PATH_TAG_DELIMITER: String = "_"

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

    /** IRI of the artefact with [physicalId], of the catalogue class [className] (e.g. `archetype`). */
    fun artefactIri(className: String, physicalId: String): String = scheme.individual(className, library, physicalId)

    /**
     * IRI of the element of [kind] at [path] in the definition of the artefact with [physicalId],
     * by its [pathTag]; the [index]th of the elements with the same tag (from 1) has `_<index>`
     * appended, for more than one (e.g. unnamed alternatives, or paths giving the same tag).
     */
    fun elementIri(kind: IkmElementKind, physicalId: String, path: String, index: Int = 1): String {
        val tag = pathTag(path)
        return scheme.individual(kind.className, library, physicalId, DEFINITION_SEGMENT, if (index > 1) "$tag$PATH_TAG_DELIMITER$index" else tag)
    }
}
