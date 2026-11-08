# Objective

Perform ADL1.4 legacy code conversion while shredding.

## Detailed Requirement

### ADL2 archetypes with ADL1.4. legacy coding

Some archetypes in use in openEHR are expressed in ADL2 syntax, except they retain the codes in use in ADL1.4 archetypes. Examples of such archtypes are in /home/thomas/openEHR/CKM-adl2/adl2.

The amm-tools do not natively use such coding as it is inconsistent and badly designed. We need to convert it while shredding, so that shredded archetypes have proper ADL2 codes.

### Conversion rules

An 'id code' as an identified in ADL is one in the 'definition' part of the archetype used with a Typename, for example CLUSTER[at0001] and similar. In specialised archetypes, we might see CLUSTER[at0001.0.1] and similar. 

Rules:

1. id codes starting with 'at' and with 0-packing at the start have to have the first part (i.e. prior to any specialisation 'dot' sections) relaced with 'id' + the number, non-zero-filled, incremented by one. The remaining specialisation code parts, where they exist, don't change. For example:

* at0000 -> id1
* at0000.1 -> id1.1
* at0000.0.4 -> id1.0.4
* at0039 -> id40
* etc

2. id codes starting with 'at' but non-zero-packed: just replace 'at' with 'id'. E.g.

* at9000 -> id9000
* at5043 -> id5043

'Value' codes are 'at' codes used in terminology constraints, i.e. not as node identifiers. If they have zero-packing, they are converted just by removing the ero packing. If not, they are not changed. Examples:

* at0004 -> at4
* at0034 -> at34
* at0034.4 -> at34.4
* at0005.0.2 -> at5.0.2
* at103 -> at103

'Value set' codes are 'ac' codes. If they have zero-packing, the zero packing is removed. If not, no change. Examples:

* ac0004 -> ac4
* ac9002 -> ac9002
* ac9002.4 -> ac9002.4
* ac0005.0.2 -> ac5.0.2
* ac103 -> ac103

### Lexical matching

Codes appear in the following lexical structures:

* in the definition section: 
  * [code], i.e. within brackets, as node identification in the definition part
  * [code] in paths (e.g. '/items[at0004]/items/...'), sometimes used for differential attributes, and also for cComplexObjectproxy constraints

* within terminology section:
  * ["code"], in the term_definitions part
  * "code", for at-codes appearing in value sets and bindings

* rules section: this has paths like '/items[at0004]/items/...' as well; same conversion here.

* annotations section: there could be paths here as well.

Codes will always be in [] in paths, so are easy to match.

## Conversion approach

The first thing to do is determine if an archetype is ADL1.4-coded or not. The most reliable way is to check if the root node of the definition section has an id-code ('id1', 'id1.1' etc) or an at-code ('at0000', 'at0000.2'). If it is already id-coded, no more conversion checking or processing is needed. Only proceed with archetypes that have an at-code as the root identifier code.

Conversion of a code has to be done globally in an archetype. Most ADL1.4 id-codes (such as "at0000") are defined in the terminology, and may also appear on the LHS of term bindings, so all such occurrences have to be converted. Similarly, at value codes and ac value set codes have to be globally replaced in the archetype. Note that all matching can be done on a 'whole word', i.e. if fomr some reason the string "ac24" appears somewhere in descriptive text, it can be ignored. See 'Lexical matching' above.

I have added the functions isAdl14IdCode() and adl14IdCodeToAdl2IdCode() to Adl2TermCodeTools, in :ammModel, which should perform the detection and conversion of Id codes. I have not tested or optimised these functions.

## Plan

* Propose an architecural approach.
* come back with questions and issues
* when we have refined the proposal, proceed.

## Testing

The repository in ~/openEHR/CKM-adl2 contains archetypes that need to be converted when shredding. Archetypes in the other two repositories in use do not need any conversion, and nothing should change in terms of test results.

For the CKM-adl2 repository, if most archetypes pass compilation, the conversion is most likely successful. It may be worth serialising a couple of archetypes to the shredded differential form (ADL2), and checking that the only diffs are the codes that were converted.



## Decisions

Recorded after analysis of the CKM-adl2 archetypes (1684 files, all ADL 1.4-coded archetypes, 199
specialised; no templates, `rules` or `annotations` sections).

### Classification of codes

- **Node id codes** are the `at` codes in brackets after a class name in the definition, e.g.
  `CLUSTER[at0001]`, `DV_INTERVAL<DV_QUANTITY>[at9003]`, `allow_archetype CLUSTER[at0004]`. Codes in
  paths, in any section (definition, rules, term binding keys, annotations), are always node ids,
  of the archetype or of a parent; value codes never appear in paths. The `after [at0003]` and
  `before [at0003]` sibling order markers refer to node ids too.
- **Value codes and value set codes** are all other `at` codes, and all `ac` codes: in terminology
  constraints (`{[at0010]}`, `{[ac9001; at8]}`) and value set members.
- **Terminology keys** (term definitions and term bindings) are classified by use: a node id code
  if used as one in the archetype or its specialisation parents (directly, or via the code it
  specialises, e.g. `at0004.1` in a child whose parent has the node `CLUSTER[at0004]`); a value code
  otherwise, including unused codes. A code used as both, e.g. in ACTIONs `ISM_TRANSITION[at0010]`
  with `careflow_step matches {[at0010]}`, gets both an id code and a value code entry.

### Conversion rules

- **Node id codes:** if the top-level part (before any specialisation `.` parts) is zero-padded
  (4 digits, the first a `0`), it becomes `id` + the number + 1; otherwise only the leader changes.
  The specialisation parts are unchanged. E.g. `at0000` -> `id1`, `at0039.1` -> `id40.1`,
  `at9000` -> `id9000` (the 9000 range doesn't clash, so isn't incremented), `at0.1` -> `id0.1`.
- **Value and value set codes:** zero-padding is removed from the top-level part; otherwise no
  change. E.g. `at0004` -> `at4`, `at0005.0.2` -> `at5.0.2`, `ac0004` -> `ac4`, `at103`, `ac9002`
  unchanged.
- A conversion that maps two codes to the same new code is an error, and the archetype isn't
  shredded. This isn't expected to happen.

### Approach

- Conversion happens in the shredder (`Adl14CodeConverter`, in `adl2Shredder`), when the root node
  of the definition has an `at` code; archetypes with an `id` code root are untouched.
- The definition and rules texts are converted before their syntax is checked; the terminology and
  annotations are converted in their JSON form. Comments and strings are not converted.
- The node ids of the specialisation parents are found from their source files, via the index of
  source files built by `ArchetypeRepositoryInterface.shred` (`Adl14LineageResolver`). If a parent
  can't be found, only the archetype's own definition is used.
- `Adl2TermCodeTools.isAdl14IdCode`, `adl14IdCodeToAdl2IdCode` and `adl14ValueCodeToAdl2ValueCode`
  implement the code rules.

### Testing

- The existing `adl2-shredded/` of CKM-adl2 came from `bin/prune_archetypes.py --rewrite-codes`
  (which increments the 9000-range codes, and can't classify codes using parents); everything
  generated in that repository is deleted, and regenerated from `adl2/`.
- Unit tests for the code rules and the converter; CKM-adl2 is added to the test repositories,
  with a test that it shreds and compiles with at least 1559 valid archetypes (the number with
  the script's conversion); a round-trip check that differential ADL2 output differs from the
  source only in the converted codes; CKM and SPLASH results unchanged.

## Implementation notes

- **Results on CKM-adl2:** 1637 of 1684 source files shredded; 1559 of 1630 archetypes in the
  library valid, the same number as with the script's conversion. Of the 1559 differential ADL 2
  exports, all have the codes of their source definition, converted, and the same terminology codes.
- **Files not shredded (47):** syntax errors in the sources, not related to codes, e.g.
  `DV_DATE_TIME[at9000] matches { value }` (an attribute with no constraint) in
  `ELEMENT.last_normal_menstrual_period`.
- **Internal compile exceptions (3):** `OBSERVATION.heartbeat-pulse`,
  `pathology_test-blood_glucose` and `pathology_test-lipids` redefine nodes at differential paths
  not in their parents (e.g. `ELEMENT[at1005]` is nested deeper in `heartbeat`), and the compiler
  fails a `require(hasObjectPath(path))` instead of reporting a validation error. Not a conversion
  problem, but the compiler should report it.
- **Lineage:** 42 codes of specialised archetypes are converted as node ids only because of their
  parents, e.g. `at0004.1` -> `id5.1` in `CLUSTER.exam-ears` (the script made it `at4.1`).
- **Templates:** each artefact of a template (the template and its overlays) is converted
  separately, by its own root code; there are no ADL 1.4-coded templates in CKM-adl2 to test this on.
- **Stale shredded forms:** `shred()` only re-shreds a source newer than its shredded form, so
  existing shredded forms of ADL 1.4-coded sources made before this conversion existed must be
  deleted to be regenerated (as the test repositories are, before each test run).

## Extension: ADL 1.4 codes in generated outputs

For an ADL 1.4-coded repository, the generated outputs (differential, flat and OPT, in ADL and
JSON) have the ADL 1.4 codes restored by default; ADL 2 coding can be requested instead.

### Decisions

- `_repo_lib.json` has an `idCoding` field (`adl2`, the default, or `adl14`):
  `ArchetypeLibraryDefinition.idCoding` (`IdCoding`).
- **Shredding:** archetypes are converted only in a library whose `idCoding` is `adl14` (the
  library definition file in a source file's directory or the nearest one above it). An
  archetype with an `at`-coded root in any other library is an error, and isn't shredded.
- **Recording the codes:** the ADL 1.4 codes can't be computed from the ADL 2 ones (155 CKM-adl2
  sources already have unpadded codes such as `ac2` and `at17`, so both `ac0002` and `ac2` become
  `ac2`; and `id1000` could come from `at0999` or `at1000`). So the converter records every
  conversion (`Adl14CodeConverter.codeMap`), which the shredder writes to
  `model/adl14_codes.json`, from ADL 2 code to ADL 1.4 code, e.g.
  `{"id11": "at0010", "at10": "at0010", "ac2": "ac2"}`. Two codes converting to the same new code
  is an error.
- **Restoring:** `Adl14CodeRestorer` (package `adl14Coding`) works on the serialised output, since
  the archetype model only allows ADL 2 codes (`Object_id_valid`, `specialisationDepthFromCode`,
  etc.). The exporter applies it to the ADL 2 text, section by section, and to the JSON tree. It
  uses the archetype's own code map, then its parents' code maps (for flat forms), and in an
  OPT, the code map of each included archetype below its root and in its component terminology.
  An id code and a value code that restore to the same ADL 1.4 code become one terminology entry.
  Codes with no ADL 1.4 code are left as they are, and reported (`unrestoredCodes`, and a warning).
- **Switch:** `ArchetypeRepositoryInterface.export(..., idCoding)`: `null` uses each library's
  `idCoding`, and a value overrides it. In awb, `-a`/`--adl2-coding` or `"export": {"adl2_coding": true}`
  in `awb.cfg.json` forces ADL 2 coding. `json-gen-diff` (the tool cache) is always ADL 2-coded.

### Implementation notes

- **Results on CKM-adl2:** the 1559 differential ADL 2 exports have exactly the codes of their
  source definitions; the flat JSON forms have only ADL 1.4 node ids (primitive objects' node ids,
  `id9999` etc., are generated on materialisation and never serialised); no codes are unrestored. With ADL 2 coding forced, the outputs are as before.
- **Templates:** CKM-adl2 has no templates, so OPT restoration is tested with a hand-written OPT
  (ADL and JSON) including a CKM-adl2 archetype.
- **Case-insensitive archetype ids:** CKM-adl2 has `OBSERVATION.Ferriman_Gallwey_score` and
  `OBSERVATION.ferriman_gallwey_score` (same version). The library index ignores case, so one
  shadows the other in lookups. The restorer resolves the archetype being exported, and a
  template's overlays, from the exporter; only parents and included archetypes go through the index.
