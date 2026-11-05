# Objective

Generic single-file serialisation of a whole compiled archetype or template (source, flat or
OPT form) to JSON, and later other formats (YAML, binary), such that it can be saved out once
validated, and fast-materialised at any time into a full in-memory AOM2 structure, with no
parsing beyond generic decoding of the format: no ANTLR, no shredding, no validation, no
flattening.

The purpose of the representation is:

* faithful round-tripping of compiled archetypes;
* efficient machine materialisation in runtime situations.

RM multiplicities:

* source and flat forms: never included; RM overlaying (`RmFlattener`) is done after
  materialisation if needed.
* OPT form: optionally included (`includeRm`, as for the ADL2 OPT export). An OPT is an output
  artefact, sent to external users, so it must be possible to serialise it with the RM
  multiplicities applied; otherwise there would be no way to transmit them. An OPT materialised
  from such a file already has the RM applied (recorded in the envelope), and must not be
  RM-overlaid again.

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

The DTO layer makes the representation controllable (exactly what is stored is explicit) and
testable independently of the model.

kotlinx.serialization is already applied to all modules by `BuildConvention`, so no new
dependency is needed for JSON. Json configuration: `classDiscriminator = "_type"`, snake_case
attribute naming, `encodeDefaults = false`, `explicitNulls = false` (compact output, e.g. no null
occurrences).

### Schema

* Type marking: a `_type` attribute on every polymorphic object.
* Type names: SPLASH BMM style `Snake_case` (e.g. `Authored_archetype`, `C_complex_object`,
  `Template_overlay`), set on each DTO by `@SerialName`.
* Attribute names: snake_case AOM2 attribute names.

The schema is our own, i.e. not constrained to the openEHR / Archie AOM2 JSON. Current model gaps
are stored as the model represents them, and will evolve with the model (hence the format version
in the envelope):

* date / time / duration constraints are held as pattern text;
* `Assertion` is source text only (slot includes / excludes, rules);
* `ArchetypeTerm` has only `text` and `description`;
* rules are not converted (store as assertion source text for now);
* `rm_overlay` is not in the model.

### File content

One artefact per file. File names, from the archetype id (`ArchetypeHrid.asFilename()`):

* source (differential) form: `<archetype_id>.src.json`
* flat form: `<archetype_id>.flat.json`
* operational template: `<archetype_id>.opt.json`

```
{
  "format": "splash-aom2",
  "format_version": "1.0",
  "form": "src" | "flat" | "opt",
  "compiler_version": "...",
  "created": "...",
  "source": { "build_uid": "...", "hash": "<sha256 of source>" },
  "rm_schema": "<BMM schema id of the reference model>",
  "rm_included": true | false,                              // opt form only; absent = false
  "archetype": { "_type": "Authored_archetype" | "Template" | "Operational_template", ... },
  "overlays": [ { "_type": "Template_overlay", ... } ]     // templates only, src and flat forms
}
```

* Stored: header / meta-data, description, language & translations, definition tree,
  terminology, annotations, OPT `component_terminologies`, template overlays, rules (as text).
* Template overlays are part of the template artefact (as in the ADL2 source and flat forms -
  see Task07 and the flat template export), so they are in the template's file, not in files of
  their own. In the flat form, they are the flat forms of the overlays.
* Not stored: caches, indexes, parent links, `isDirty`, anything path-derived.
* Primitives: intervals as `{lower, upper, lower_included, upper_included}`; string and
  terminology-code values as lists; assumed values directly.
* Attribute tuples: check whether tuple member attributes also appear in the owning object's
  `attributes`; if so, store a tuple as member attribute names + rows of primitive objects, to
  avoid duplication.

### Validity on materialisation

An archetype is only materialised if the BMM schema of its reference model is available (as
for `ArchetypeEnv.hasModelForArchetypeId`); otherwise nothing is materialised, and an error is
reported. Since `ammModel` has no access to `ArchetypeEnv`, the check is passed in by the caller
(e.g. as a function of the archetype id). A materialised archetype is marked valid.

### Classes and entry points

Location: `ammModel`, package `org.splashform.aom2.persistence`, so that consumers needing only
materialisation don't depend on the parser.

* `AomFormat` - the serialisation formats: `JSON` first, later e.g. `YAML` (via `kaml`, which is
  kotlinx.serialization-compatible), `CBOR` / `PROTOBUF` (kotlinx formats). Since the DTO layer
  is format-independent, each format is just a kotlinx `StringFormat` / `BinaryFormat` instance.
* `ArchetypeDtoSerialiser.serialise(archetype, form, overlays, format, rmIncluded): String / ByteArray`
  \- `rmIncluded` only records in the envelope that the (OPT) archetype passed in has the RM
  applied; the serialiser itself doesn't do RM overlaying (which needs the BMM model, in
  `ammParser`).
* `ArchetypeDtoMaterialiser.materialise(content, format, rmAvailable): AomArchive?` -
  `AomArchive` holds the envelope info (including `rmIncluded`), the archetype and any overlays.

In `ammParser`:

* `ArchLibArchetype.serialiseDto(form, format, includeRm = false)` - source form from the
  differential archetype (with overlays for a template), flat form from the flat archetype (with
  the flat overlays for a template), OPT from `opt`, or the RM-overlaid OPT if `includeRm`
  (as `serialiseOptAdl2(includeRm)`). `includeRm` is rejected for the source and flat forms.
* Export: add the format(s) to `ExportSyntax`, so that a repository can be exported with
  `ArchetypeRepositories.export` (e.g. to a sibling directory of `adl2-gen`); with `includeRm`,
  the OPTs are written with RM multiplicities, to the `+rm` hierarchy as for ADL2. Since the
  source and flat JSON forms never include the RM, only the OPTs differ between the two
  hierarchies.
* Optional: a compiled-archetype cache for the archetype library - when a cached file's
  `source.hash` matches the current source, the library loads it and marks the archetype as
  compiled, skipping the compile pipeline.

## Testing

* Oracle: using the Task07 ADL2 serialiser, check that
  ADL2(model) == ADL2(materialise(serialise(model))); also compare `allPaths`, `termCodes` and
  the main indexes.
* Test artefacts: the Task07 ones (CKM `openEHR-EHR-EVALUATION.problem_diagnosis`,
  `openEHR-EHR-CLUSTER.exam-inspection-cervix.v0.0.1-alpha`, template
  `openEHR-EHR-COMPOSITION.t_clinical_info_ds_sf.v1.0.0`), in source, flat and OPT forms.
* OPT with RM included: ADL2(RM-overlaid OPT) == ADL2(materialise(serialise(RM-overlaid OPT))),
  and the envelope / `AomArchive` reports `rm_included`.
* Bulk round trip over all archetypes that pass the SPLASH regression.
* Materialisation fails (nothing materialised, error reported) if the RM schema isn't available.
* Each format added later runs the same round-trip tests.
* Simple timing comparison: materialisation vs full compile.

## Questions / Decisions

1. Decided: `_type` type marking; our own schema; type names in SPLASH BMM `Snake_case`
   (`Authored_archetype`). The DTO classes keep Kotlin names (`AuthoredArchetypeDto`), with the
   `Snake_case` name set by `@SerialName`, so decoding resolves `_type` to the DTO class
   directly; `DtoToAom` then builds the model classes. The round-trip tests verify both steps.
2. Decided: one artefact per file, named `<archetype_id>.src.json` / `.flat.json` / `.opt.json`;
   template overlays are in the template's file.
3. Decided: on materialisation, check that the BMM schema is available, otherwise materialise
   nothing; no other validity checks.
4. Decided: location `ammModel`.
5. Decided: no RM multiplicities in the source and flat forms (RM overlaying is done after
   materialisation); optional RM multiplicities (`includeRm`) in the OPT form, since OPTs are
   output artefacts for external users.
