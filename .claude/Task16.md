# Objective

Re-engineer the Archie ADL1.4 import converter in amm-tools.

## Detailed Requirement

Create a new Kotlin module that contains an ADL1.4 converter that can convert a whole repository of ADL1.4 archetypes to ADL2.

### Repository Structure

We assume a repository structure as follows:

<repo>
    +--- adl14
    |       +--- ADL1.4 archetypes here, e.g. from CKM or similar
    |
    +--- adl2
    |       +--- 'legacy' ADL2 single file archetypes, from conversion
    |
    +--- adl2-shredded
    |       +--- shredded, computable form of repo
    |
    +--- gen
    |
    +--- etc

## Design Approach

The idea is to re-use the conversion code from Archie, but to connect it to the AOM and BMM libraries already used in amm-tools. The ADL1.4 grammars can likely be improved by borrowing from the amm-tools ADL2 grammars. Also, the Archie feature of recording converted codes in a conversion log will be replaced by writing the ADL1.4 codes into the terminology term_definitions of the ADL2 codes, using the 'adl14_idcode' tag. That is, we will see the following in an ADL2 file converted from ADL1.4:

				["id7"] = <
					text = <"Country">
					description = <"The name of the country containing the address.">
					adl14_idcode = <"at0006">
				>

The converter should write something into the conversion_details part of the ResourceDescription part of the archetype, to indicate date of conversion and tool used.

## Resources

Latest Archie is in /home/thomas/openEHR/tools/archie

## Testing

Use the repository in /home/thomas/dev/karolinska/karolinska-test for testing. This can be freely written to, it is a copy of other artefacts.


## Decisions (2026-11-30)

### Pipeline

1. Parse each `adl14/` file and build AOM2 in memory, parents first, each marked as a flat (saved) form.
2. Output is **'legacy' ADL 2**: ADL 2 syntax that keeps the ADL 1.4 at-coding (root `[at0000]`), as in `~/openEHR/CKM-adl2/adl2`. The library's `_repo.json` has `"id_coding": "adl14"`.
   - New codes are added as Archie does: `at9000`+ for nodes without codes and for external codes (with a term binding), and `ac9000`+ for value sets from local code lists.
   - The existing adl2 → adl2-shredded step (`Adl14CodeConverter`) rewrites the codes:
     - node ids become id-codes;
     - other at-codes, and ac-codes, keep their numbers and only lose their leading zeros (`at0004` → `at4`).
3. Specialised children are differentiated against the converted saved form of their parent, by `ArchetypeComparator.differential(..., adl14Mode = true)`.
   - Codes the converter creates must be created the same way in each child as in its parent (same path and same constraint → same code), or the comparator sees spurious redefinitions.
   - A child that fails in ADL 1.4 mode (`compare_e1..3`) is reported and not written. There is no fallback.
   - A child whose parent is missing is reported and not written.
4. Write `adl2/`, then shred and compile once.

### Terminology

- Term text for codes made from `openehr::` codes comes from `TerminologyAccess.rubric`, and binding URIs come from `codeUri`.
- Terminology ids are mapped to `<issuer>.<code_namespace>`. If the issuer has one product of the same name, the id is just the issuer: `SNOMED-CT` → `snomed`, `LOINC` → `loinc`, `openehr` → `openehr`, never `snomed.snomed`. This is an explicit exception in the mapping. Further rules come after this task.
- The tag on terms is **`adl14_code`**, not `adl14_idcode`, for every kind of code. The shredder writes it into the shredded terminology. It needs `ArchetypeTerm.otherItems`.
- "@ internal @" terms are dropped.

### Languages

- If a child lacks a language its parent has, its new codes get that language's text from the original language, marked as untranslated (option b).

### Out of scope for now

- `.oet` templates come after this task.
- The terminology-id validity rules come after this task.

## Progress (2026-11-30)

### Design as built

- Reading uses ANTLR grammars in the new `adl14Converter` module: `Adl14Lexer`/`Adl14Parser` for the top level, and `Cadl14Lexer`/`Cadl14Parser` for the definition. The ODIN sections are read by the shredder's `OdinReader` into JSON.
- The AOM 2 model is built with ADL 2 codes, since AOM requires them. The converter records an ADL 2 → ADL 1.4 code map as it builds.
- The archetype is serialised by `ArchetypeAdl2Serialiser`, and `Adl14CodeRestorer` then restores the at-codes. The restorer now accepts a code map directly.
- `ArchetypeTerm.otherItems` keeps term items other than text and description (e.g. `comment`) through the serialiser, the materialiser, the DTOs and the comparator.
- A root code that isn't `at0000` (`at0000.1`... when specialised) is a conversion error (e.g. `reference_sequence`, root `at0018`).

### Status

- **Reading:** all 695 Karolinska archetypes are read.
- **Converting:** all 598 non-specialised archetypes are converted to `adl2/`.
- **Compiling:** shredding and compiling the converted library gives 595 of 597 valid. The 2 invalid ones have errors in the source: VACMCO, and VDTE (an empty purpose and use).

### To do

- **Phase 2:** the specialised archetypes, using the comparator in ADL 1.4 mode, with parent-consistent new codes and missing languages filled in.
- The shredder writes `adl14_code` tags.
- Unit checks against the units repository.
- The awb command.
- Find out why the library has 597 archetypes when 598 files were written.

## Progress (2026-11-30, phase 2)

### Specialised archetypes

- Children are converted after their parents. Each child is built in its saved (flat) form, then differentiated by `ArchetypeComparator.differential(..., adl14Mode = true)`.
- **Objects without node ids** match the parent's objects at the same path, as in Archie. An object with the same RM type that is the only such one takes the parent's id. An object redefining into another type, or into several objects, gets a specialisation of the parent's id. Anything else gets a new code at the child's level (`at0.9xxx`).
- **A child object with a new code** (e.g. `ITEM_TREE[at0.40]`) that matches a parent object whose id the conversion created gets a specialisation of that id, with its terms.
- **Value sets:** a new value set that replaces a parent value set gets a specialised ac-code. Parent value sets and bindings with the same content are reused.
- **Slots:** a slot redefining a parent slot keeps the parent's id.
- **`Adl14ChildReconciler`:**
  - a prohibited object takes the parent's id (VSONPI);
  - a parent-level code that the parent doesn't have is dropped if unused, or renamed to a child-level code if used;
  - an inherited node id whose original-language term differs from the parent's is specialised. This never applies to the root or to slots. Other inherited terms are replaced by the parent's.
- **Missing parent languages** (option b): the child's own codes get `*text (en)` terms in those languages, plus the original language's description details and the parent's translation details.
- **Comparator fix:** sibling order markers now refer to the parent's object, not to the child's redefinition of it (`after [at0018]`, not `after [at0018.1]`).

### Status

- **Converting:** 690 of 695 converted, 93 of them specialised. The 5 failures:
  - 3 children whose parents are missing;
  - `reference_sequence`, whose root code is `at0018`;
  - `person_name-individual_provider`, which really diverges from its parent (`compare_e1`/`compare_e2`).
- **Compiling:** 687 of 689 are valid. The 2 invalid ones have errors in their source (VACMCO, VDTE). `openEHR-DEMOGRAPHIC-ITEM_TREE.person_details` isn't in the library, because its id puts `ITEM_TREE` under DEMOGRAPHIC.

## adl14_code tags (2026-11-30)

- **Shredder:** when converting an ADL 1.4-coded archetype, `Adl14CodeConverter` tags each term definition converted from an ADL 1.4 code with that code, e.g. `"id11": {"text": ..., "adl14_code": "at0010"}`. A code used both as a node id and as a value gets the tag on both entries.
- **Model:** the tag is read into `ArchetypeTerm.otherItems`, so outputs with ADL 2 coding carry `adl14_code = <"at0010">`.
- **Restorer:** `Adl14CodeRestorer` drops the tags when it restores the ADL 1.4 codes (ADL text and JSON), since they are redundant there.
- **Code maps:** `model/adl14_codes.json` is still written and used by the restorer.

## awb convert-adl14 (2026-11-30)

- `awb -c <cfg dir> --convert-adl14 <repository> [-k all]` runs `Adl14RepositoryConverter` on the repository, after the reference models are loaded and before any compile. It does the following:
  - converts `adl14/**/*.adl` to `adl2/**/<id>.adls`, first removing the `.adls` files already in `adl2/`;
  - adds `"id_coding": "adl14"` to `_repo.json`, if it has no `id_coding`;
  - appends an entry to the log `logs/adl14_conversion.txt`: the time (e.g. `2026-04-01T13:20:01`) and the conversion statistics, then the archetypes not converted and the warnings.
- It prints a summary, with the archetypes not converted and why.
- If the repository is a library of the config, it is shredded again and rebuilt, so that `-k` compiles the new files.
- Tried on Karolinska with `-k all`: 690 converted, then 687 validated and 2 failed validation, and the exports, reports and knowledge graph were written.

## Unit checks (2026-11-30)

- `Adl14DefinitionBuilder.checkUnits` checks each `C_DV_QUANTITY` against the units repository, if there is one, and reports any problem as a warning in the conversion log, with the path. Three things are checked:
  - the property (`[openehr::NNN]`) must be a property of the repository;
  - each unit must be a unit of that property, matched by UCUM code or symbol; the warning names the properties the unit is of, if any;
  - with no property, each unit must be a unit of some property.
- Karolinska gives 206 warnings. Most are gaps in the units repository:
  - frequency and rate units: `1/min`, `1/wk`, `1/d`, `1/mo`, `1/a`, `g/wk`, `cm/wk`;
  - flow rates: `L/min`, `mL/s`;
  - `dB`, `mm[h2O]`, `uV.ms`, `dm3`, and the US cooking measures.
- The repository's `ucum` column also has some lowercase litres (`ml/s`, `ml/h`), which aren't valid UCUM.
- A few are errors in the sources, e.g. `cc3`, and length rates under the property Arbitrary.

## Units repository additions (2026-11-30)

The changes are in `~/Splash/splashlang/units/property_units/units.csv`, which is untracked in its repository and has not been committed.

### UCUM fixes

- Litres take a capital L in UCUM: `l/h`, `l/s`, `ml/h`, `ml/min`, `ml/s` and `g/(100.ml)` are corrected.
- `l/m` (which meant litres per metre) becomes `L/min`, and `[cft_i]/m` becomes `[cft_i]/min`.
- `Ps/s` becomes `Pa/s`.
- `4uV.S` (micro-siemens) becomes `4.uV.s`, the Ashman unit.

### New rows (47)

- **Frequencies:** `/s`, `/h`, `/d`, `/wk`, `/mo`, `/a`; and the Julian year `a_j` under Time.
- **Time fractions:** `h/d`, `h/wk`, `h/mo`, `h/a`, `d/wk`, `d/mo`, `d/a`, `wk/mo`, `wk/a`, `mo/a`.
- **Mass rates:** kg, g, mg, ug and `[oz_av]` per day, week and month.
- **Length rates:** cm and mm per day, week and month.
- **Volumes:** `dm3`, and US and metric cups, tablespoons and teaspoons.
- **Others:** `dB`, `uV.ms`, `mV.ms`, `J/min`.

### Checker

- `1/x` is treated as the same unit as `/x`.
- UCUM annotations (`{SPL}`) are ignored when matching.

### Remaining warnings on Karolinska: 44, all errors in the archetypes

- **Wrong case:** `mm[h2O]` and `mm[h2O]/s` (UCUM is `mm[H2O]`), and `ml/dl`.
- **Not UCUM:** `cc3`, `nanogm/ml`.
- **Wrong property:**
  - `g` under Volume, `[foz_us]` under Mass;
  - the GFR unit `mL/min/{1.73_m2}` under Flow Rate, Volume;
  - rates under the property Arbitrary (`755`).
- **Physically wrong:** `4.uV.ms{Ashman units}` (an Ashman unit is 4 µV·s).
- **Other:** `[openehr::0]` as a property, and a blank unit.

### Doubtful conversion factors, left unchanged

- `l/h` = 0.36; it should be 2.778e-7.
- `g/d` and `g/24h` = 6.672e-6; they should be 1.157e-8.
- `/min` = 1, marked primary; it should be 1.667e-2.
- `mo` = 0.
