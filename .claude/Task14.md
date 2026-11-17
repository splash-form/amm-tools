# Objective

Build code generator for 'IKM' OWL representation of Archetypes.

## Detailed Requirement

### Output

We want to convert an archetype library (including templates) to the 'IKM' OWL RDF form. The generated OWL would be based on existing and previously generated files:

* IKM: ikm.owl
* BMM and AMM (i.e. things like 'Reference model type', 'Model artefact', 'Constraint node' and so on): ikmopenehr.owl
* openEHR RM: ikm-org.openehr-healthcare.owl

The new output would be a new file named after the RM and Archetype library of form ikm-<rm-model>-<arch lib>.owl, e.g. 

* ikm-org.openehr-healthcare-ckm-mirror.owl

Output files go in the Archetype library repo, under kg/ (kg = knowledge graph).

See below for where to find resources.

## Resources

See:

* design notes in /home/thomas/dev/karolinska/CDR-catalyst-internal-sandbox/03-Knowledge-and-Metadata
* IKM OWL: /home/thomas/dev/karolinska/CDR-catalyst-internal-sandbox/03-Knowledge-and-Metadata/tirs-ikm-owl/ontologies/ikm.owl plus some imports in same location
* BMM and archetype metamodel OWL: /home/thomas/dev/karolinska/CDR-catalyst-internal-sandbox/03-Knowledge-and-Metadata/tirs-ikm-owl/openehr-owl/ikmopenehr.owl - this is the representation of some elements of the BMM and AMM metamodels. (It should not really be called 'ikmopenehr.owl' - we'll rename later)
* the actual openEHR BMM in IKM OWL:  ikm-org.openehr-healthcare.owl, ikm-org.openehr-languages.owl - individuals here are of the BMM meta-elements like RM type, RM attribute, plus some relationships. Other BMMs (e.g. SPLASH) would have similar files
* an example openEHR archetype library (just a few archetypes), asserted as individuals of the archetype level openEHR OWL entities, based on ikmopenehr.owl. Probably hand-written, so may not be completely correct. The generated result will need to refer to or import the RM file, i.e. ikm-org.openehr-healthcare.owl. 

## Goals

The generator should work equally well for any reference model and archetypes. Initially we will only be able to test on openEHR RM and archetypes.

It should be invokable similar to reports in the AWB GUI and also from the CLI (as for other reports, exports etc). 

## Architecture

### Prior work

The ikm-org.openehr-healthcare.owl and related files are generated via the bmm-tools IKM publisher, which uses simple templates containing IKM URI boilerplate. 

### Development approach

This might be useful to re-use, or could potentially be generalised further and then re-used.

There is a new skill called owl-kotlin-abox-generator which should help.

## Testing

I will initially test manually with the Protege tool.




# Development Plan (proposed 2026-11-17)

## Problems in the inputs

1. **The RM file can't be imported or referred to properly.**
   * `ikm-org.openehr-healthcare.owl` (from the bmm-tools IKM publisher) has no `rdf:RDF` wrapper and no `owl:Ontology`, so it isn't a loadable ontology and cannot be `owl:import`ed.
   * Its RM types and attributes have an owner, `…:referencemodel/org.openehr-healthcare/1.1.0`, that is never defined.
   * The version `1.1.0` and the module `openehr-draft-example` are hard-coded.
2. **The names don't agree across the files.** We follow what is actually generated or declared:
   * the example uses the RM id `openEHR-RM/1.1.0`, the generated RM file `org.openehr-healthcare/1.1.0`;
   * the model guide says `archetypeoccurrence`, the ontology and example use `archetypeuse`.
3. **RM attribute IRIs use the class that declares the attribute** (e.g. `translations` is under `AUTHORED_RESOURCE`, not `COMPOSITION`). Each `C_ATTRIBUTE` must be resolved to its declaring class in the BMM.
4. **Archetype identity.** The TIRS importer's keys are library + id + SHA-256 of the content; the example uses synthetic UUIDs. Proposed: readable, deterministic IRIs, the same on every run:
   * archetype: `…/id/ikmopenehr:archetype/<lib>/<physical id>`
   * element: `…/<type>/<lib>/<physical id>/definition/<%-encoded path>`
   * plus `/overlay/<id>/…` and `/terminology/<lang>/<code>` for overlays and terms.
5. **Output size.** The CKM (1559 archetypes) gives several hundred thousand individuals, many more with OPT definitions (each a whole flattened tree). The export must be streamed (one archetype at a time), and OPT definitions optional.
6. **The KG export deletes the whole `kg/` directory**, so the tables and the IKM file would delete each other. It needs per-file-type cleanup, as for `gen/`.

## Mapping, AOM to `ehr:`

| AOM / library | IKM individual | Main properties |
|---|---|---|
| Archetype | `archetype` | identifier, version, adlversion, uid, builduid, referencemodel, lifecyclestate, specializes, definition, descriptions, terminologies, elements, sourcefile |
| Template | `template` | rootarchetype, usesarchetypes, usestemplates, overlays |
| Template overlay | `templateoverlay` | specializes, definition |
| OPT | `operationaltemplate` | generatedfrom, sourcearchetypes, definition (optional) |
| `C_COMPLEX_OBJECT` | `objectconstraint` | rmtype, occurrences, localid, sourcepath, aomtype, parent, children |
| `C_ATTRIBUTE` | `attributeconstraint` | rmattribute (declaring class), existence, cardinality |
| `C_ARCHETYPE_ROOT` | `archetypeuse` | archetype or template, overlay, sourcenodes |
| `ARCHETYPE_SLOT` | `archetypeslot` | includes, excludes, isclosed |
| Primitive constraints | `constraintnode` | aomtype, expression (ADL text) |
| Description (per language) | `modeldescription` | name, purpose, use, misuse, keywords |
| Terminology | `terminology`, `termdefinition`, `terminologybinding`, `valueset` | as in the example |
| Library | `kg__module` (one per library) | the module of every individual |

Every individual gets `rdfs:label`, `ikm:thing.dp.kgdisplay`, `ikm:thing.dp.kguri`, `modelelement.op.owner` and `openehrobject.op.module`. Left out for now: `sourcejson` (size), naming systems (until TIRS needs them).

## Architecture

* **RDF library:** Eclipse RDF4J, writing RDF/XML with Rio (like the existing `.owl` files), with its streaming writer (size, escaping).
* **New package `org.splashform.archetypeIkm` in ammParser:**
  * `IkmVocab`: namespaces, classes and properties, in one place;
  * `IkmIriScheme`: the base URIs, configurable, default `http://bki.skane.se/ikm`;
  * `ArchetypeIkmMapper`: one archetype to its statements, by walking the definition;
  * `IkmLibraryExporter`: the ontology header and the import of the RM ontology, then each archetype; reuses `KgLibraryView` to choose the archetypes (valid, latest version per major version).
* **Shared with bmm-tools:** the RM part of the vocabulary and the RM type/attribute IRIs defined once (a small shared module in bmm-tools, or `IkmBmmModelMetadata` exposed), so the bmm-tools IKM publisher can later move to the same writer.
* **Output:** `kg/ikm-<rm-model>-<library>.owl`, one file per RM model used by the library; the library part is a slug of the library name.

## Phases

1. **Prerequisites (mostly bmm-tools):** the IKM publisher writes a real ontology (header, ontology IRI e.g. `…/id/ontology/ikm-org.openehr-healthcare`, the `referencemodel` individual), with the version from the BMM; shared RM IRI scheme; RDF4J dependency.
2. **Archetypes:** each archetype as a resource, with its definition tree of object and attribute constraints linked to the RM types and attributes; ontology header and imports; streamed RDF/XML writer. Test on the tpl library: each RM IRI written exists in the generated RM ontology; the file parses back.
3. **Templates:** templates, overlays, archetype uses, slots, specialisation, OPTs (OPT definition optional).
4. **Descriptions and terminology:** descriptions, terminology, term bindings, value sets, lifecycle state, the library module individual.
5. **Integration:** awb CLI (a kg option; config for base URIs and OPTs); awbGui reports window, next to the knowledge graph; the `kg/` cleanup change; docs; a run on CKM (size, time); check in Protégé, with a catalogue file next to the output.

## Open decisions

1. Identity: the readable IRIs above, or the importer's content-hash keys?
2. Archetypes from the differential or flat form? OPT definitions included, or only the OPT resource and its links?
3. One RM model per library (one file), or one file per RM model?
4. bmm-tools IKM publisher changed as part of this task (phase 1)?
