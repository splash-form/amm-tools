# Objective

Convert the Archetype Designer (AD) templates (`.t.json`) of an ADL 1.4 repository into ADL 2 source templates (`.adls`), as Task17 does for the `.oet` templates: a template, followed by its overlays, in legacy ADL 2 (ADL 2 syntax, ADL 1.4 at-coding, converted by the shredder). The new class is `AdJsonTemplateConverter`.

## Plan (2026-12-02)

1. **Default values first**, in the ADL grammar and the tools (see the section below). The user updates the cADL 2 grammar (`Cadl2Parser`/`Cadl2Lexer`, bmm-tools `elParser`) first.
2. Then the `.t.json` converter, as analysed below, with the decisions at the end taken.

## Prerequisite: default values

AOM 2 has a default value on an object constraint (`C_OBJECT.default_value`, in ADL 2 an `_default` item, e.g. `DV_TEXT[id5] matches { _default = (DV_TEXT) <value = <"Snus">> }`). SPLASH ADL 2 has no support for it yet: the OET converter (Task17) drops OET `default`s with a warning, and the `.t.json` templates have 76 `defaultValue`s.

**The `.t.json` defaults** (for the cases to support):
- `DV_TEXT` with a `value`, most of them, e.g. `"Ingen känd överkänsligheter"`, `"3 månad före graviditet"`;
- `DV_CODED_TEXT` with a `defining_code`: a local code (`at0054`, `at0.36`), or an external one (`http://snomed.info/sct/45991000052106::143591000052106`, with a `value` text);
- `DV_QUANTITY` (`magnitude`, `units`), and `DV_DURATION` (`value`, e.g. `P14D`);
- empty `DV_IDENTIFIER`s (`{"@type": "DV_IDENTIFIER"}`): no value to give, so to be dropped.

**The work in the tools, once the grammar has it:**
- **AOM:** a default value on `CObject` (an RM object instance; its form is to be decided with the grammar, e.g. ODIN text typed by its RM type, or an object model of data values).
- **Builder** (`Cadl2BuilderVisitor`): read it, and check it against the RM type and the constraint of the object (e.g. a code in its value set).
- **Serialiser and DTOs:** write it in ADL and in the JSON/YAML DTOs.
- **Shredder and materialiser:** keep it in `definition.cdl`; the ADL 1.4 codes of a coded default converted and restored like the others.
- **Flattener and comparator:** a child's default overrides its parent's; the comparator removes a default the same as the parent's.
- **OPT builder:** kept in OPTs.
- **Validation:** a default must conform to the object's constraint (a new rule, e.g. VCODV).
- **Converters:** the OET `default`s (Task17) and the `.t.json` `defaultValue`s converted instead of dropped.
- **AWB:** shown in the definition tree.

### Grammar (2026-12-02)

In `Cadl2Parser`/`Cadl2Lexer` (bmm-tools `elParser`):
- `cComplexObjectBlock`: `cAttributes defaultValueBlock*`, or `defaultValueBlock+` (an object may only set a default). It is used by `cComplexObject` and by `cArchetypeRootFilled`.
- `defaultValueBlock`: `( adlPath '/' )? _default = (json) jsonObject`. The path pins the default at that place in the RM hierarchy below the object; in a flat form or an OPT, the default block is in the intended place.
- The JSON sub-grammar:
  - objects, with an optional `"_type"` marker first (`JSON_TYPE_KEY`), for dynamic typing; an empty object with a `"_type"` forces an instance of that type;
  - arrays, strings, numbers (`-` included), `true`/`false` (the cADL `SYM_TRUE`/`SYM_FALSE`), and `null` (`SYM_NULL`).
- Not supported: `1e5` (an `SCI_INTEGER`).

### Progress (2026-12-02)

**AOM:** `CDefaultValue` holds the format, the path (empty for the object itself) and the value (a kotlinx `JsonObject`). `CDefinedObject.defaultValues` keeps them by path, with `defaultValue` the one at the empty path; they are copied by `deepCopy`.

**Builder** (`Cadl2BuilderVisitor.buildDefaultValue`):
- `CadlJsonBuilder` builds the JSON, reporting the JSON errors the grammar lets through: a key repeated (VDFJK); booleans not in lower case, numbers not in JSON form, non-JSON escapes and control characters (VDFJL).
- An unknown format is VDFJF, and two defaults at the same path VDFDU.
- `DefaultValueValidator` checks the value against the RM:
  - the path (VDFPA);
  - `_type` known (VDFTU) and conforming (VDFTC); an abstract type without `_type` (VDFAB);
  - unknown properties (VDFAN);
  - the kinds of the values (VDFVT): arrays for containers, primitives by type, ISO 8601 forms (including the `value` of classes inheriting an ISO 8601 type, e.g. `DV_DURATION`), enumeration values;
  - `null` for a mandatory property (VDFNU);
  - missing mandatory properties (VDFMA), except in an empty object with a `_type`.
  - Generic parameters are substituted (e.g. `DV_INTERVAL<DV_DURATION>.lower`).
- Test: `DefaultValueTest`.

**Through the tools (step 4):**
- **ADL serialiser** (`Cadl2SyntaxSerialiser`): defaults are written after an object's attributes and tuples, as `[path/]_default = (json) {...}`, one JSON member per line (`CDefaultValue.jsonText`). An object with only defaults gets a `matches {...}` block.
- **DTOs:** `default_values` (path, format, value) on `C_complex_object` and `C_archetype_root`.
- **Shredder and materialiser:** `definition.cdl` keeps the defaults as written.
- **ADL 1.4 codes:** the code of a coded term in a default (`"code_string": "at0054"`) is converted (to `at54`) by `Adl14CodeConverter`, and counted as a value code; `Adl14CodeRestorer` restores it in ADL text and in the DTO JSON. Paths with codes in the path form are converted as other paths.
- **Flattener:** a child's defaults replace the parent's at the same paths, and the others are added (`CDefinedObject.overlayDefaultValues`). A pinned default stays on the object where it is written.
- **Comparator:** the defaults the same as the parent's are removed; an object with defaults left is a redefinition, and kept.
- **OPT builder:** the defaults of an included archetype's root are added to its `use_archetype` node, unless that node has its own at the same paths.
- **AWB:** each default is a node of the definition tree, after the attributes, named `[path/]_default (type)`, with its JSON in the constraint column.
- **Tests:**
  - `DefaultValueTemplateTest`: the new test artefacts of `archetypes-reference`, `adl2/archetypes/features/default_values/openEHR-EHR-OBSERVATION.default_values.v1.0.0.adls` and `adl2/templates/openEHR-EHR-OBSERVATION.t_default_values_test.v1.0.0.adls`, through differential, flat and OPT forms, ADL and DTO round trips;
  - `Adl14CodeConverterTest.convertsAndRestoresTheCodesOfDefaultValues`.

**Pinned paths (2026-12-02):** a default pinned at a path must be for something the archetype constrains, in its flat form: a default can't be defined for an unconstrained object.
- The builder only builds the JSON of a pinned default. Its path and type are checked once flat, since its type may be narrowed by the archetype: e.g. `EVENT.data` is an `ITEM_STRUCTURE` in the RM, but an `ITEM_TREE` in the archetype.
- `DefaultValuePlacer`, run on every flat form: a default pinned at the path of a complex object, or of an attribute with one object, is put on that object (replacing any there), keeping the path it was written at (`CDefaultValue.sourcePath`). In a flat form or OPT, the default is thus in its intended place.
- Phase 3 validation (`AmmPhase3Validator.validateDefaultValues`), for the defaults written pinned:
  - one placed on an object is checked against the RM type of that object;
  - one at an attribute with several objects is checked against the RM type of the attribute, and its type must be that of one of the objects (VDFTO);
  - any other, at a path that leads to nothing the archetype constrains, is an error (VDFPA).
- Tests:
  - the test template pins the default of the weight at `/data[id2]/events[id3]/data[id4]/items[id9]/value` from its root; in the flat form and OPT, it is on `DV_QUANTITY[id10]`;
  - a new template `openEHR-EHR-OBSERVATION.t_default_values_bad_path.v1.0.0` (regression FAIL) pins a default at `/null_flavour` of an element, which the archetype doesn't constrain: VDFPA.
  - VDFTO is not tested yet.

**Still to do:**
- phase 2 validation of defaults against the object's own constraint (e.g. a code in its value set);
- the converters: OET `default`s and `.t.json` `defaultValue`s converted instead of dropped;
- the Karolinska defaults as test cases.

## Initial analysis (2026-12-01)

The examples are in `~/dev/karolinska/CKM-mirror-via-modellbibliotek`:
- 26 `.t.json` files: 23 at the root, and 3 in `local/pdl/` (`Care unit v1`, `Care unit v2`).
- Three of them are also in `karolinska-test/adl14/local/`: `Unstructured Alert Information`, and the two `Care unit` files.
- The repository has 714 ADL 1.4 archetypes; 695 of them are those of `karolinska-test`, and 19 are only here (mostly local CLUSTERs at the root).
- Every parent archetype of the templates and overlays (225) is in the repository, in its major version.

### The format

A `.t.json` file is a JSON serialisation of an AOM 2 template, close to Archie's, but not quite AOM 2:
- the classes are given by `@type` (AOM names in upper case, e.g. `C_COMPLEX_OBJECT`), and the attributes are in camelCase;
- the file is a `TEMPLATE`, with its `TEMPLATE_OVERLAY`s inline in `templateOverlays` (202 overlays in the 23 root files);
- the codes are ADL 1.4 at-codes, but specialised in the ADL 2 way:
  - node ids `at0034.1` and `at0001.1.1`;
  - new codes `at0.36`;
  - value sets `ac0.1`, `ac0.1.1`.

**Contents (the 23 root files):**

| Class | Count | Notes |
|---|---|---|
| `C_COMPLEX_OBJECT` | 2,607 | 839 have no `nodeId`, mostly data value types under `ELEMENT.value` (type restrictions) |
| `C_ATTRIBUTE` | 1,767 | `existence` as a string (`"0..1"`), `cardinality` as a `CARDINALITY` object |
| `C_ARCHETYPE_ROOT` | 223 | `referenceType` is `archetypeOverlay` (202) or `templateId` (21) |
| `C_TERMINOLOGY_CODE` | 315 | AD extensions: `selectedTerminologies`, `includedExternalTerminologyCodes` |
| `C_STRING`, `C_REAL`, `C_INTEGER`, `C_BOOLEAN`, `C_DURATION`, `C_DATE_TIME` | 786 | Intervals as Archie objects (`lower`, `upperUnbounded` and so on); `patternedConstraint` for patterns |
| `C_ATTRIBUTE_TUPLE` / `C_PRIMITIVE_TUPLE` | 76 / 246 | Quantity tuples (`units`, `magnitude`, `precision`) |
| `defaultValue` | 76 | Mostly `DV_TEXT`; also `DV_CODED_TEXT`, `DV_QUANTITY`, `DV_DURATION`, and empty `DV_IDENTIFIER`s |
| `targetPath` | 12 | On a `C_COMPLEX_OBJECT`: an internal reference (`use_node`) |
| `attributeCustomizations` | 2 | Aliases of RM attributes, by language, e.g. `{"protocol": {"aliases": {"sv": "protocol"}}}` |
| `RESOURCE_ANNOTATIONS` | 2 | In overlays |

**The definitions:**
- They are differential, but nested from the root: every object down to the one constrained is there. There is no `differentialPath`.
- Objects that are only on the path down are inherited ones, with their parent's codes and nothing else.

### Gaps: what is not ADL 2 / AOM 2

**Identification:**

| AD `.t.json` | ADL 2 | Conversion |
|---|---|---|
| `archetypeId` `openEHR-EHR-COMPOSITION.t_encounter.v1`, used by 4 templates | Unique ids, with 3-part versions | The id from the `templateId` (the name), as for OET: `<RM class>.t_<name in snake case>.v<sem_ver>`. The version is the `sem_ver` of `otherDetails` (e.g. `1.0.0-alpha.37`), or `1.0.0` without it |
| Ids that are not valid: `…conditionsand_treatments_medicinska_tillstånd_och_behandlingar_123`, `nonstandard_(care)_procedures` | `[a-zA-Z0-9_]` concepts | Made from the name instead (non-ASCII letters transliterated, other characters dropped) |
| Overlay ids `openEHR-EHR-EVALUATION.ovl-precaution-002.v1`, the same in different templates (e.g. `Conditions and Treatments` and `Contagion`) | Unique ids | Renamed per template, as for OET: `<RM class>.t_<template name>-<n>.v1.0.0`, with the references to them changed too |
| `C_ARCHETYPE_ROOT` `archetypeRef` with `referenceType: templateId`, e.g. `"Care unit v2"` | `use_archetype` of an archetype or template id | Resolved by name to the id the converted template gets |
| Two references to templates that are not there: `Previous pregancies…` (a typo for `Previous pregnancies…`) and `Unstructured Alert Information` (only in `karolinska-test`) | | Reported as broken, as for OET |

**Codes:**

| AD `.t.json` | ADL 2 | Conversion |
|---|---|---|
| At-codes for nodes (`at0034.1`) and values (`at0054`), and `ac0.1` | Legacy ADL 2 keeps the at-codes; the shredder converts them | The same codes in the legacy output, through the code maps of the parents' conversions (`Adl14Conversion`), as for OET |
| `conceptCode` `at0000`, not the root's `at0000.1` | The concept code is the root's code | The root's code |
| 839 objects without node ids (e.g. the `DV_TEXT` and `DV_INTERVAL<DV_DURATION>` of an `ELEMENT.value`) | Every object has a node id | The code of the parent's object it matches by RM type (or a specialisation of it); else a new code. This is what `Adl14ChildReconciler` does for specialised archetypes |
| `termBindings` with ADL 1.4 term URIs, e.g. `term:SNOMED-CT(2003)::364090009` | URIs, e.g. `http://snomed.info/id/364090009` | The binding conversion of the ADL 1.4 converter (`Adl14TermConstraintConverter`) |

**Terminology constraints (`C_TERMINOLOGY_CODE`):**
- `local` with `[ac0.1]` (166), or `[atN]` (38): ADL 2 as it is, given its value sets (`VALUE_SET` `id`/`members`, 633 of them).
- `openehr` with numeric codes (67): `[openehr::433]`-style constraints. These become value sets with bindings to the openEHR terminology, as for ADL 1.4 archetypes.
- AD's local code lists (`local_terms`, `local_terms_2`… 34 of them, plus 4 named `Obstetrix …`): `includedExternalTerminologyCodes` gives codes with texts (`{"code": "0", "value": "Warning"}`) and nothing else. There are two ways to convert them:
  - as terminology extracts (`terminology_extracts[local_terms][0]`, with a value set of those codes);
  - as new local at-codes, with their texts as term definitions, and a value set. **(decision)**
- SNOMED refsets given in the terminology id (8): `"http://snomed.info/id/, 59821000052101 |urval medicinska tillstånd…|"`. These become an ac-code bound to the refset, e.g. `http://snomed.info/id/59821000052101`, as for the OET `termQueryId`.
- `assumedValue` (3): ADL 2 has it, so it's kept.

**Primitive constraints:**
- `rmTypeName` values such as `STRING`, `REAL`, `Real`, `TERMINOLOGY_CODE` and `CODE_PHRASE` are normalised.
- Intervals become AOM 2 intervals.
- `patternedConstraint` becomes a pattern constraint (`yyyy-mm-ddThh:mm:ss`, or a duration pattern).

**Other constructs:**

| AD `.t.json` | ADL 2 | Conversion |
|---|---|---|
| `defaultValue` (76) | `C_OBJECT.default_value` (`_default`), once supported (see the prerequisite above) | Converted; an empty `DV_IDENTIFIER` dropped |
| `targetPath` on a `C_COMPLEX_OBJECT` (12) | `use_node` (`C_COMPLEX_OBJECT_PROXY`) | A proxy to the path, with its codes converted |
| `attributeCustomizations.aliases` (2) | `rm_overlay` `rm_visibility` `alias`, a term code | A new local code, its text the alias in each language, and an `rm_visibility` entry |
| `RESOURCE_ANNOTATIONS` | `annotations` | Kept |

**Description and languages:**

| AD `.t.json` | ADL 2 | Conversion |
|---|---|---|
| `originalLanguage` and the languages of `translations` (a list) as `CODE_PHRASE`s | `[ISO_639-1::en]`; translations keyed by language | Converted |
| `lifecycleState: {codeString}` | A string | Converted |
| `otherDetails` holding `licence`, `custodian_organisation`, `original_namespace`, `original_publisher`, `custodian_namespace` | Description attributes of their own | Moved to their attributes |
| `otherDetails` holding `sem_ver`, `build_uid`, `MD5-CAM-1.0.1`, `PARENT:MD5-CAM-1.0.1` | | `sem_ver` gives the version; `build_uid` goes to the `build_uid` of the template; the MD5s are dropped |
| Details without `purpose` or `use` (`purpose` is in 1,461 of 1,768) | `use` is needed in a released template (VDTE) | The "See purpose" default of Task17 (`OetTemplateConverter.DEFAULT_USE`) |
| Overlays with descriptions and languages of their own | An overlay has neither | Dropped |

### What can be reused

The OET converter (Task17) already does most of what's needed after reading:
- the conversions of the repository's archetypes, with their code maps (`Adl14RepositoryConverter`, `Adl14Conversion`);
- template and overlay ids and file layout, and the rules for archetypes missing or found only in other versions;
- term constraints, value sets and bindings (`Adl14TermConstraintConverter`, `OetConstraints`);
- serialising to legacy ADL 2 and restoring the ADL 1.4 codes (`Adl14CodeRestorer`);
- `rm_overlay` (Task17), and the repository conversion and log.

What is new:
- **The reader:** the `.t.json` JSON, which is camelCase with `@type`, read into a small AD model, or straight into AOM 2 objects.
  - The AOM 2 DTOs of `ammModel` (`AomDtos`) don't fit: they are snake_case, with SPLASH `_type` names.
  - A lenient reader over `JsonElement` is the simplest, since AD adds attributes freely.
- **No rules to apply:** unlike OET, the templates are already differential AOM 2, so most of the work is mapping. Their ids and codes are converted, missing node ids are filled in, and the non-ADL 2 constructs are converted or dropped.

### Proposed design

1. **`AdJsonReader`**: reads `.t.json` into AOM 2 (`Template`, `TemplateOverlay`s, `CComplexObject` trees, terminologies, descriptions), with the AD codes as they are. It reports what isn't AOM 2 and has no conversion.
2. **`AdJsonTemplateConverter`**, on the repository's archetype conversions:
   - ids from the template names, overlays renamed;
   - codes through the parents' code maps; missing node ids from the matching objects of the parents (the saved form, one level deeper, as for OET);
   - term constraints and bindings converted;
   - `use_archetype` references resolved, those to templates by name;
   - defaults converted, `targetPath` as `use_node`, aliases as `rm_overlay`;
   - serialised as one legacy ADL 2 file, the template and then its overlays.
3. **`Adl14RepositoryConverter`**: `adl14/**/*.t.json` converted after the archetypes and the `.oet` templates, with counts in the statistics and log. The AWB tool gets an option for them, as it has for `.oet`.
4. **Test repository**: `karolinska-test`, with the 23 root `.t.json` files and the 19 archetypes only in the mirror added to `adl14/local/`. Alternatively, a new test copy of the mirror laid out with `adl14/`. **(decision)**

### Decisions to take

1. **AD's local code lists** (`local_terms`…): as terminology extracts, or as new local at-codes with term definitions?
2. **Template versions**: from `sem_ver` (e.g. `1.0.0-alpha.37`), or always `1.0.0` as for OET?
3. **Overlay ids**: `t_<template name>-<n>` as for OET, or keep AD's `ovl-<concept>-<nnn>`, made unique?
4. **Templates included in templates** (`referenceType: templateId`, 21 references): as `use_archetype` of the converted template's id? This needs the compiler to accept templates as `use_archetype` targets in templates, which is to be checked.
5. **Test repository**: add the files to `karolinska-test`, or a new copy?
