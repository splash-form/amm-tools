# Objective

Generic single-file serialisation of a whole compiled archetype or template (differential, flat
or OPT) to JSON (later possibly YAML or a binary format), such that it can be saved out once
validated, and fast-materialised at any time into a full in-memory AOM2 structure, with no
parsing beyond generic JSON decoding: no ANTLR, no shredding, no validation, no flattening.

## Detailed Requirement

### Approach: DTO layer, not annotation of the model

The model classes can't be decoded into directly: their constructors and `putAttribute` /
`putChild` also build the internal path graph (`OgObjectNode` / `OgAttributeNode`), some state is
private (e.g. `objectId`), and many properties are derived (`pathMap`, indexes, `path`, `parent`).

The design therefore has three parts:

* `AomDto` - a sealed `@Serializable` hierarchy mirroring AOM2, holding only primary state:
  `ArchetypeDto`, `CComplexObjectDto`, `CAttributeDto`, `ArchetypeSlotDto`, `CArchetypeRootDto`,
  `CComplexObjectProxyDto`, one DTO per primitive type, `CAttributeTupleDto`, `TerminologyDto`,
  description / language DTOs (reuse or extend those in `SectionDtos` where sensible).
* `AomToDto` - model -> DTO, a plain recursive walk.
* `DtoToAom` - DTO -> model, using only the normal construction API (constructors,
  `putAttribute`, `putChild`, `putAttributeTuple`), so that all derived structures are rebuilt in
  the normal way and the result is identical to that produced by the compiler.

kotlinx.serialization is already applied to all modules by `BuildConvention`, so no new
dependency is needed. Json configuration: `classDiscriminator = "_type"`, snake_case naming,
`encodeDefaults = false`, `explicitNulls = false` (compact output, e.g. no null occurrences).

### Schema

Follow the openEHR AOM2 JSON conventions (as used by Archie / ITS-JSON): `_type` discriminator
with AOM2 class names, snake_case AOM2 attribute names, so that output is close to readable by
other tools. Current model gaps mean exact conformance isn't possible yet; these are stored as the
model currently represents them, and will evolve with the model (hence the format version in the
envelope):

* date / time / duration constraints are held as pattern text;
* `Assertion` is source text only (slot includes / excludes, rules);
* `ArchetypeTerm` has only `text` and `description`;
* rules are not converted (store as assertion source text for now);
* `rm_overlay` is not in the model.

### File content

```
{
  "format": "splash-aom2", "format_version": "1.0",
  "form": "differential" | "flat" | "opt",
  "include_rm": false,
  "compiler_version": "...", "created": "...",
  "source": { "build_uid": "...", "hash": "<sha256 of source>" },
  "validated": true,
  "archetype": { "_type": "AUTHORED_ARCHETYPE" | "TEMPLATE" | "OPERATIONAL_TEMPLATE", ... },
  "overlays": [ { "_type": "TEMPLATE_OVERLAY", ... } ]     // differential template only
}
```

* Stored: header / meta-data, description, language & translations, definition tree,
  terminology, annotations, OPT `component_terminologies`, template overlays, rules (as text).
* Not stored: caches, indexes, parent links, `isDirty`, anything path-derived.
* Primitives: intervals as `{lower, upper, lower_included, upper_included}`; string and
  terminology-code values as lists; assumed values directly.
* Attribute tuples: check whether tuple member attributes also appear in the owning object's
  `attributes`; if so, store a tuple as member attribute names + rows of primitive objects, to
  avoid duplication.

### Classes and entry points

Location (see decision 4): `ammModel`, package `org.splashform.aom2.persistence`, so that
consumers needing only materialisation don't depend on the parser.

* `ArchetypeJsonSerialiser.serialise(archetype, form, overlays?): String`
* `ArchetypeJsonMaterialiser.materialise(text): AomArchive` - `AomArchive` holds the envelope
  info, the archetype and any overlays.

In `ammParser`:

* `ArchLibArchetype.saveJson(form, includeRm)` - based on the same `flatArchetypeProcessed` /
  `opt` / `optWithRm` selection as the Task07 ADL2 serialisers.
* Optional: a compiled-archetype cache for the archetype library - when a cached JSON file's
  `source.hash` matches the current source, the library loads it and marks the archetype as
  compiled, skipping the compile pipeline. This is likely the main practical benefit.

### Other formats

The DTO layer is format-independent: YAML via `kaml` (kotlinx.serialization-compatible), and CBOR
or ProtoBuf via kotlinx formats if load speed matters more than readability. JSON first; others
later as a format option.

## Testing

* Oracle: using the Task07 ADL2 serialiser, check that
  ADL2(model) == ADL2(materialise(serialise(model))); also compare `allPaths`, `termCodes` and
  the main indexes.
* Test artefacts: the Task07 ones (CKM `openEHR-EHR-EVALUATION.problem_diagnosis`,
  `openEHR-EHR-CLUSTER.exam-inspection-cervix.v0.0.1-alpha`, template
  `openEHR-EHR-COMPOSITION.t_clinical_info_ds_sf.v1.0.0`), in differential, flat and OPT forms,
  with and without RM multiplicities.
* Bulk round trip over all archetypes that pass the SPLASH regression.
* Simple timing comparison: materialisation from JSON vs full compile.

## Questions / Decisions

1. Schema: align as closely as the model allows with the openEHR / Archie AOM2 JSON conventions
   (recommended), or define our own schema?
2. One form per file, or allow differential + flat together in one file?
3. Validity on load: trust the envelope's `validated` flag and mark the archetype valid, or run a
   cheap check (e.g. RM release / BMM schema availability) first?
4. Location: `ammModel` (recommended) or `ammParser`?
