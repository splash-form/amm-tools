# Objective

Convert the `.oet` templates of an ADL 1.4 repository into ADL 2 source templates (`.adls`). Each output file holds a template, followed by one `template_overlay` for each included archetype that the template constrains. All OET constraints must become ordinary ADL 2 (AOM 2) constraints, terminology overrides included.

## Decisions (2026-11-30)

- **Test repository:** `~/dev/karolinska/karolinska-test`, which may be written to. Its `.oet` files are under `adl14/local/templates/`.
- **Versions:** an archetype a template references in a version the repository doesn't have is assumed to be an out-of-date version. The newest major version available is used instead, with a warning.
- **Unresolved paths:** a rule whose path doesn't resolve in the archetype used is dropped, with a warning. Most of these are prohibitions of nodes that no longer exist.
- **Broken and skipped templates:**
  - A template some of whose archetypes aren't found in any version is reported as broken, and converted without them. A proper validity report comes later.
  - A template whose root archetype can't be found in any version is skipped, and reported.
- **Ids:**
  - The template is `<root RM class id>.t_<template name in snake case>.v1.0.0`.
  - Its overlays are `<RM class id>.t_<template name>-<n>.v1.0.0`.
- **Named paths:** paths with name predicates (`[at0001 and name/value='X']`) are an OET workaround for the lack of specialised codes. The clone or rename creating the node named X gets a specialised code, and the paths refer to that code.
- **Defaults** (`default`): SPLASH ADL 2 doesn't support them yet. They are dropped, with a warning.
- **Display hints** (`hide_on_form`): these become `rm_overlay` / `rm_visibility` entries, `visibility = <"hide">`, with paths from the template root. Renames could later give an `alias`.
- **Non-binding constraints:** `limitToList="false"` text lists (all 22 are plain text) become `value matches {preferred "a", "b"}`. This uses the constraint strength (`preferred`, `example`, `extensible`) at the start of an attribute's constraint block, added to `Cadl2Parser`/`Cadl2Lexer` (bmm-tools elParser) by the user.

## The OET constructs and their ADL 2 forms

The schema is `~/openEHR/specifications/specifications-ITS-XML/components/OET/latest/CompositionTemplate.xsd`.

**The template:**

| OET | ADL 2 |
|---|---|
| `template` (`id`, `name`, `description`) | `template` specialising the `definition` archetype, with the description converted |
| `integrity_checks` | dropped |

**Structure:**

| OET | ADL 2 |
|---|---|
| `Items`, `Item`, `Content`, `activityDescription` | `use_archetype X[<specialisation of the slot id>, <archetype or overlay id>]` in the slot's attribute. If the inclusion has rules, the id is that of a new overlay. `max`/`min` give the occurrences. |
| `Context` | rules on the composition's `context` |

**Node rules:**

| OET | ADL 2 |
|---|---|
| `Rule max`/`min` | occurrences; `max="0"` is a prohibition `{0}` |
| `Rule name` | the node gets a specialised code, with the name as term text |
| `Rule clone="true" name` | a sibling with a specialised code and a term |

**Value constraints:**

| OET | ADL 2 |
|---|---|
| `textConstraint includedValues`, plain text | `DV_TEXT` value strings |
| `textConstraint includedValues`, `T::code::rubric` | `DV_CODED_TEXT`, with new value codes bound to the codes |
| `textConstraint excludedValues`, `local::atN` | the value set redefined as a subset, with a specialised ac-code |
| `textConstraint termQueryId` | a value set code bound to the query |
| `multipleConstraint includedTypes` | only the data value types listed |
| `quantityConstraint` | `unitMagnitude` gives `[units, magnitude]` tuples; `includedUnits`/`excludedUnits` restrict the units |
| `countConstraint`, `durationConstraint` | intervals, and duration patterns |
| `eventConstraint allowedType` | the event types allowed |
| `nameConstraint` | a constraint on `name` |

**Other:**

| OET | ADL 2 |
|---|---|
| `hide_on_form` | `rm_overlay` / `rm_visibility` |
| `annotations`, `annotation` | `annotations` |

## Steps

1. **Constraint strength:**
   - The builder reads `constraintStrength` into `CAttribute.constraintStatus`, and the serialiser writes it.
   - The flattener and the comparator carry it.
   - `CTerminologyCode.effectiveConstraintStatus` uses the strength of its attribute.
2. **`rm_overlay`:**
   - AOM: `RmOverlay`, holding `rm_visibility`, each entry a path with a visibility and an optional alias.
   - The materialiser reads it from `rm_overlay.json`, and the serialiser writes it.
   - The DTOs and the ADL 1.4 code converter and restorer handle its paths.
   - OPTs merge the `rm_overlay`s of the template, its overlays and its archetypes, with the paths re-rooted to the OPT.
3. **OET reader:** XML to an OET model.
4. **Template converter:**
   - It works on top of the repository's archetype conversions (the saved forms, with ADL 2 codes and their code maps).
   - It builds the template and its overlays as AOM 2, then serialises them and restores the ADL 1.4 codes.
   - It writes `adl2/<the path under adl14/>/<template id>.adls`.
5. **Repository conversion and awb:** `.oet` files are converted along with the archetypes, and logged.
6. **Test on Karolinska:** convert and compile the templates, and report the broken and skipped ones.

## Progress (2026-11-30)

### Done

**Constraint strength:**
- `CAttribute.constraintStatus` is read by the builder from `constraintStrength`.
- It is serialised, flattened and differentiated, and goes through the DTOs.
- `CTerminologyCode.effectiveConstraintStatus` falls back to its attribute's strength.

**`rm_overlay`:**
- AOM: `RmOverlay`, `RmVisibility`, `VisibilityType`.
- It is materialised from `rm_overlay.json`, serialised, flattened (the child's settings override the parent's) and differentiated, and goes through the DTOs.
- The ADL 1.4 code converter and restorer handle its path codes and aliases. Path codes the code maps don't have are restored by inverting the shredder's conversion.
- OPTs merge the included archetypes' settings under the paths of their roots.
- Tests: `ArchetypeSerialiserTest.rmOverlayRoundTrips`, `TemplateTest.operationalTemplateHasRmOverlays`.

**Template conversion:**
- `OetReader` reads the OET files.
- `OetTemplateConverter` handles structure and rules; `OetConstraints` handles the value constraints.
- Repository conversion and awb `--convert-adl14` include the templates.

**Fixes in amm-tools along the way:**
- `CArchetypeRoot.validArchetypeRef` accepts full ids. The flat forms of `use_archetype` nodes have them, with pre-release versions such as `v0.0.1-alpha`.
- `ArchetypeTerminology.setConceptCode` added.

### Karolinska results

- **Converted:** 41 of 43 templates.
- **Skipped:** GECCO core and eReferral, whose root archetypes aren't found in any version.
- **Compiled:** 1,021 of 1,054 artefacts (archetypes, templates and overlays) are valid.
- **Templates:** 11 of 41 are valid; 11 OPTs generated, with no failures.
- **Invalid templates:**
  - 29 fail VDTE, because their descriptions have no `use` and version 1.0.0 is not a draft version. The OET sources have no `use`.
  - SARS event notification fails VPOV: the template's texts are not a subset of the archetype's.
- **Losses, reported as warnings:**
  - rules whose paths don't resolve in the versions available;
  - inclusions of archetypes not found in any version (left out);
  - defaults;
  - renames of slots, which keep their ids (VDSSID).

## Default use (2026-11-30)

- A template whose OET description has no `use` gets the use "See purpose" (`OetTemplateConverter.DEFAULT_USE`).
- **Karolinska results now:**
  - 40 of 41 templates are valid;
  - 40 OPTs are generated, 12 of them with an `rm_overlay`, with no failures;
  - 1,050 of 1,054 artefacts are valid.
- **Still invalid:**
  - the SARS event notification template (VPOV);
  - one of its overlays, which fails with it;
  - the two archetypes with errors in their sources (VACMCO, VDTE).
