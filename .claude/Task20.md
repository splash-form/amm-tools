# Objective

Give visual access to the knowledge resources used by the SPLASH tools - the terminology
repository and the units repository - in both workbenches (the BMM workbench, BMMWB, and the
archetype workbench, AWB GUI), the same way in each.

## Detailed Requirement

### Where

* AWB GUI: the left panel gets two more tabs, **Terminology** and **Units**, after the existing
  Archetypes and Templates tabs.
* BMMWB: the model tree goes into a tab **Models** of the left panel, followed by the same two
  tabs, **Terminology** and **Units**.

The repositories are those already used by the tools (`TerminologyEnv`: the `terminology` and
`units` members of `~/.config/splash/bmmwb.cfg.json`, else the default directories), read by the
`terminology` module of bmm-tools (`TerminologyRepository`, `UnitsRepository`).

### Terminology tab

A tree:

* a top-level node per **issuer** (e.g. `iana`, `iso`, `openehr`);
* under each, nodes for its **code sets**, its **terminology** and its **value sets**;
* under those, a reasonable view of the contents of the files of the repository:
  * code sets: `<issuer>/code_sets/<id>/codes.csv` (code, description);
  * terminology: `<issuer>/terminology/descriptions-<language>.csv` (concept id, rubric, per
    language);
  * value sets: `<issuer>/value_sets/<id>/definition.csv` (the concept ids of the terminology
    that are members).

### Units tab

Initially, one top-level node, **Property-units**; selecting it displays, on the right, the
contents of `property_units/properties.csv` and `property_units/units.csv` as a two-level
hierarchy: each property, then its units.

## Design notes

The views are shared by the two workbenches, so they live in bmm-tools (which has the
`terminology` module and the shared UI components, `workbenchUi`), and are used by `bmmWorkbench`
and by amm-tools' `awbGui`.

A new module **terminologyUi** in bmm-tools (it will become more sophisticated over time), on
`workbenchUi` and `terminology`.

## Decisions (2026-12-07)

1. The resources open as **tabs** on the right, among the archetype (AWB) or class (BMMWB) tabs;
   the Terminology tab uses the Terminology icon (the simple `T`), the Units tab a new `U` icon.
2. The registry (`code_systems.csv`) and the aliases (`code_system_aliases.csv`) are shown, under
   a top-level node **Code systems**, as tables.
3. **All** issuers are shown, those of the registry and those with a directory, empty ones too
   (they will fill up with time).
4. Terminology texts (rubrics) are shown in **one language**, chosen by the global language
   selector of the tool (the AWB's Language; a Language selector is added to the BMMWB), else `en`.
5. Units: a **flat tree of the properties**, each node expandable to show the units defined for
   that property.
6. **Search** works for these resources (codes, concepts, value sets, properties, units).
7. **Reload** of the repositories is user-driven (they change slowly).
8. No counts on the Terminology and Units tabs for now.

## Implementation (2026-12-07)

* bmm-tools, module `terminologyUi` (package `org.splashform.terminologyUi`): `KnowledgeState`,
  `KnowledgePane` (tree and search), `KnowledgeView` / `knowledgeTab` (the views in tabs),
  `KnowledgeSearch`, `KnowledgeIcons` (`icons/knowledge`); `workbenchUi`'s `TableView` can
  highlight a row (and scroll to it).
* BMMWB: the left tabs Models / Terminology / Units (`LeftPanelTab`), a Language selector in the
  tool bar (the terminologies' languages, kept in `bmmwb.cfg.json` as `language`); the tabs of the
  resources are reopened with those of the classes on a reload.
* AWB GUI: the left tabs Terminology and Units after Archetypes and Templates
  (`LibraryState.knowledgeKind`); the resources open among the archetype tabs; the Language
  selector offers the terminologies' languages when a resource's tab is selected.
* Units: the left tree has the node Property-units; its view, on the right, is the flat tree of
  the properties, each expandable to its units (a tree-table: name, UCUM, conversion, coefficient,
  primary, openEHR code).


## Changes after review (2026-12-07)

* The issuers stay in the tree even if empty, labelled with their number of resources (code sets,
  terminology, value sets), e.g. `openehr (21)`, `hl7 (0)`; under an issuer, only the groups with
  something to show (Code sets, Terminology, Value sets).
* BMMWB: a value constraint of a feature type, `«issuer.id»`, that refers to a value set of the
  terminologies (or, failing that, a code set, e.g. `«iso.iso_639-1»`) is a link: a click selects
  the resource in the Terminology tree (the Terminology tab shown, the nodes above it expanded)
  and opens it.
