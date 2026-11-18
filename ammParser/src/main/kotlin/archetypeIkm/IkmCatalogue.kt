package org.splashform.archetypeIkm

import org.splashform.bmmOntology.IkmIriScheme
import org.splashform.bmmOntology.RmOntologyIris
import java.io.File

/**
 * The OASIS XML catalogue (`catalog-v001.xml`, as Protégé reads it) of the IKM ontologies of a
 * library, mapping the IRIs of the ontologies they import, directly or not, to their files, all
 * assumed to be in the directory of the catalogue: the ontologies of the archetypes, the
 * ontologies of their RMs (`ikm-<safe model id>.owl`, published by the BMM tools), and the
 * ontologies those import, `ikmopenehr.owl`, `tirs.owl` and `ikm.owl` (as in the catalogue of the
 * IKM openEHR package). It is so meant for the directory the ontologies are put in together with
 * those (e.g. that of the IKM openEHR package), whose own catalogue it can replace.
 */
class IkmCatalogue(scheme: IkmIriScheme = IkmIriScheme.default) {

    companion object {
        /** Name of the catalogue file. */
        const val FILE_NAME: String = "catalog-v001.xml"

        /** File names of the ontologies imported by those of the RMs. */
        const val CATALOGUE_FILE: String = "ikmopenehr.owl"
        const val TIRS_FILE: String = "tirs.owl"
        const val IKM_FILE: String = "ikm.owl"

        /** IRI of the TIRS ontology (imported by the catalogue ontology). */
        const val TIRS_ONTOLOGY: String = "http://bki.skane.se/tirs/ont/"
    }

    val scheme: IkmIriScheme = scheme

    /** The entries: the IRI of an ontology (or ontology version), and its file name. */
    val entries: MutableMap<String, String> = linkedMapOf()

    /** Add the ontology with [ontologyIri] in the file [fileName], and that of its RM, with [rmIris]. */
    fun addOntology(ontologyIri: String, fileName: String, rmIris: RmOntologyIris) {
        entries[ontologyIri] = fileName
        val rmFile = rmIris.ontologyName + IkmLibraryExporter.FILE_EXTENSION
        entries[rmIris.ontologyIri] = rmFile
        entries[rmIris.ontologyVersionIri] = rmFile
    }

    /** The catalogue, with the entries of the ontologies imported by those of the RMs. */
    fun text(): String {
        val version = IkmIriScheme.CATALOGUE_VERSION
        val all = linkedMapOf<String, String>()
        all.putAll(entries)
        all[scheme.ikmNamespace] = IKM_FILE
        all["${scheme.uriRoot}/${IkmIriScheme.HISTORY_SEGMENT}/$version"] = IKM_FILE
        all[TIRS_ONTOLOGY] = TIRS_FILE
        all["$TIRS_ONTOLOGY${IkmIriScheme.HISTORY_SEGMENT}/$version"] = TIRS_FILE
        all[scheme.ontology(IkmIriScheme.CATALOGUE_NAME)] = CATALOGUE_FILE
        all[scheme.catalogueOntologyVersion] = CATALOGUE_FILE
        return buildString {
            appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
            appendLine("""<catalog xmlns="urn:oasis:names:tc:entity:xmlns:xml:catalog" prefer="public">""")
            all.forEach { (iri, file) -> appendLine("""  <uri name="${xml(iri)}" uri="${xml(file)}"/>""") }
            appendLine("</catalog>")
        }
    }

    /** Write the catalogue in [dir]. */
    fun write(dir: File): File = File(dir, FILE_NAME).also { it -> it.writeText(text()) }

    private fun xml(text: String): String = text.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;")
}
