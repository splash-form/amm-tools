# Objective

Create initial Archetype Workbench (AWB) UI application - multiphase.

## Detailed Requirement

The tool will follow the same general design as the BmmWorkbench, and will incorporate parts of the latter.

The application will read the awb.cfg and also the bmmwb.cfg. Currently, the awb cfg file includes BMM repo locations; this can now be ignored and the bmmwb.cfg can be used, as already done in bmm-tools. 

An initial window will be focused on one Archetype Library (= one repo location). Left hand tree will reproduce the ArchLibXxx hierarchy created in ArchetypeLibrary.semanticTree. We need a small control in the tree control to allow the 'rotating' of tree contents from this semantic hierarchy to the file system hierarchy available in ArchetypeLibrarySource.itemTree (from concrete class ArchetypeLibraryFileSource).

When an archetype is selected from the either tree, it will be displayed in the RHS of the tool, with a tool bar containing its identifier and, then, tabs for:

* Description
* Terminology
    * definitions
    * value sets
    * bindings
* Annotations
* Definition - a tree + grid control + some sidebar controls. This is the most complex control because it will allow viewing of differential archetype and inheritance flattend, with icons reflecting specialisation status. It will also allow overlaying of the full RM, the same structure as in the BmmWorkbench 'closure' control.
* Interface - subtabs
    * ADL2 paths: table of ADL2 path, RM type, AOM typpe
    * Interface tags: computed from paths
* Slots - map of slots and possible fillers using two sub controls
    * tree control of path / slot filler ids
    * tree control of archetypes containing slots fillable by this archetype: archetype id / slot path
* Source (CDL)
* CDL flat, with subtabs for format
    * ADL2
    * JSON
* OPT - only populated if a template, with serialised OPT ; with subtabs for format
    * ADL2
    * JSON
* Validity - compiler errors  & messages

Similarly to BmmWorkbench, we will allow new base tool windows to be launched for multiple archetype repositories, with compiler errors directed to the console of each.

We will also have Tools menu from which can be launched Exporter and Reporter tools, which will have appropriate UI for the ArchetypeExporter and ArchetypeReporter functions.

### Strategy

Review the amm-tools code, and also considering the BmmWorkbench GUI build, provide a proposal and plan for building a new ArchetypeWorkbench tool, most likely in a number of phases, starting with getting the general UI structure in place.

### Icon resources

For the definition tree, icons can be used that are specific to the RM. For openEHR, a set of low quality ico icons can be foudn in /home/thomas/openEHR/tools/adl-tools/apps/resources/icons/source/rm/openehr - the file names should correspond to openEHR class names. If these files cannot be decoded, I can provide textual definitions.


# Plan

## Decisions

1. Module names: `workbenchUi` (new library module in bmm-tools, holding bmmWorkbench's generic UI) and `awbGui` (new Compose app module in amm-tools). `awb` stays a command-line app, without Compose.
2. Compile policy: when a library is opened, compile all of it in the background, with a visual indicator: a simple progress bar at the bottom of the left-hand tree, as in the old ADL Workbench. Revisit once we see how fast it is.
3. Source views are read-only to start with; editing (adapting bmmWorkbench's `SourceEditor`) may come later.

## Architecture

### Modules

* bmm-tools: the `workbenchUi` package of bmmWorkbench (tree, table, tabs, split pane, search field, code editor, console, Markdown, icons; no BMM dependencies), plus `LoggerConsole`, move to a `workbenchUi` library module, used by bmmWorkbench and by amm-tools by coordinate (`org.splashform:workbenchUi`) via the existing `includeBuild("../bmm-tools")`. Generic window plumbing (window placement / content fitting, saved windows, compiler mutex) moves there too where practical, so it is not duplicated.
* bmm-tools, later (phase 4): the BMM class views (`ClassPage`, `ClosureTreeSource`, `BmmTreeSource`, `BmmIcons`) move to a `bmmUi` module, for the RM overlay of the Definition tab.
* amm-tools: new `awbGui` module (Compose desktop app). The startup logic shared with `awb` (reading the config, registering libraries) moves out of `awb/AppShell` into a small shared layer.

### Configuration

* Reference models come from `bmmwb.cfg` (`BmmEnv.readConfig`), as in bmmWorkbench; `reference_models` in `awb.cfg` is ignored (awb CLI changed accordingly).
* Libraries come from `awb.cfg` (`repository.locations`, `current_library_name`), plus a `windows` entry like bmmwb's. The GUI defaults to `~/.config/splash/awb.cfg.json`, with its own config object (reload if changed), not awb's global `AppConfig`.

### Runtime

* One window per library; never two windows on the same library.
* All windows share `ArchetypeEnv.workspace`; the reference models of `BmmEnv` are shared, compiled once when first needed.
* Each window gives its library its console's logger (`ArchetypeLibraries.extend(path, logger)`), so compiler messages go to that window's console.
* Compiles go through one compiler mutex, off the UI thread. A library is compiled in the background once opened; tree icons are refreshed via `ArchetypeLibraryCompiler.setArchetypeVisualUpdateAgent`.
* Note: `extend()` shreds legacy files, so opening a library may write to disk.

### Window layout

* Left: library tree, with a toggle in its header to switch between the semantic tree (`ArchetypeLibrary.semanticTree`) and the file-system tree (`ArchetypeLibrarySource.itemTree`), keeping the selection if possible; compile progress bar at its bottom.
* Right: toolbar with the archetype id (compile status, compile action), then the tabs listed above.
* Bottom: console.

### Icons

* The ADL Workbench icons under `/home/thomas/openEHR/tools/adl-tools/apps/resources/icons/source/` are decodable (16x16, 24-bit `.ico`, a few `.png`): `rm/openehr` (125 files, by openEHR class name, with `_reference` / `_slot` variants), and `archetype`, `am`, `elements`, `tool`. They will be converted to PNG resources as needed.

## Phases

1. Skeleton: extract `workbenchUi`; `awbGui` module, config, app / window structure (multi-window, saved windows); library tree with semantic / file toggle and status icons; background compile with progress bar; archetype toolbar; tabs Source (RO) and Validity; console.
2. Text views: Description, Terminology (definitions / value sets / bindings), Annotations, CDL flat (ADL2 / JSON), OPT (ADL2 / JSON, templates only); language selector.
3. Interface and Slots: ADL2 paths table (path, RM type, AOM type), interface tags; slots as two trees (slot path -> fillers; archetypes whose slots this one fills); ids link to archetypes.
4. Definition: tree-grid of the constraint tree, differential or flat, with specialisation-status icons and RM icons; optional overlay of the full RM (closure, from `bmmUi`). Needs a new tree-table widget in `workbenchUi`.
5. Tools: Tools menu with Exporter and Reporter windows (form, syntax, coding, output directory; progress; summary), modelled on the Publish window.

## Progress

### Phase 1 (2026-11-16) - done, not committed

* bmm-tools (branch `task013-workbench-ui`): `workbenchUi` module extracted from bmmWorkbench (generic widgets, `LoggerConsole`, tool icons), plus `PlacedWindow` (window placement / content fitting, used by both workbenches).
* amm-tools (branch `task013-awb-gui`):
    * ammParser: `ArchetypeEnv.loadReferenceModels(bmmConfigFile)`; `ArchetypeLibraryInterface.compile(fromScratch, isCancelled, onArchetype)` and `compile(archetype)`.
    * awb: reference models from `bmmwb.cfg` (`-b|--bmm-cfg`), `reference_models` of awb.cfg ignored.
    * awbGui: config (`AwbConfig`, incl. `windows`), app / windows (one per library, saved and restored), library tree (RM classes / files toggle, compile-state and openEHR RM icons), background compile with progress bar under the tree (Library menu: compile, from scratch, stop), archetype toolbar, Source (RO, `model/` files) and Validity tabs, console per window.
* Notes: one compiler lock for all windows (a long compile in one window delays opening a library in another; ammParser's tests show different libraries can compile concurrently, so this can be relaxed). The reference library (235 archetypes) compiles in well under a second.

### Phase 2 (2026-11-16) - done, not committed

* Archetype toolbar: Differential / Flat toggle (for Terminology and Annotations), language selector (languages of the archetype; falls back to the original language).
* Tabs: Description (property sheet: status, details in the language, original author, contributors, translation, publication, IP acknowledgements, references, conversion and other details), Terminology (Definitions / Value sets / Bindings tables, codes in natural order), Annotations (path / key / value), Source, Flat (ADL2 / JSON), OPT (ADL2 / JSON, templates only, when validated), Validity.
* Flat and OPT texts are generated with the compiler lock held, off the UI thread.

### Pending

* Convert the icons (archetype status, tools, openEHR RM classes; now 16x16 PNGs from the ADL Workbench .ico files) to SVG, with dark-theme variants, as in bmmWorkbench.

#### Adjustments after phase 2
- Source tab: only `model/definition.cdl`.
- New last tab "Adl14 codes": the `model/adl14_codes.json` code map as a 2-column table (ADL 2 code, ADL 1.4 code), in code order.
- Tree mode: one icon-only toggle (archetype_catalog / file_system icon) at the right of the tree's tool bar (new `toolBarEnd` slot of workbenchUi `TreeView`; `ToolButton` overload taking a `Painter`).
- Tree search (workbenchUi `SearchField`) where the mode buttons were: matches archetype ids and other node names anywhere, ignoring case; the text is a regex (e.g. `.*BP.*`), or literal if not a valid one. Choosing a match (or Enter, for the first) reveals and selects it.
- Library drop down (like the BMM WB reference model selector) left of the tree search: the name of the library shown, and the others of the config (with their paths; a check mark on the current one, an arrow on those shown in another window, which is brought to the front). Opening another library in a window now clears the archetype selected.

### Phase 3 (2026-11-16) - done, not committed
- Interface tab (`InterfaceViews.kt`), differential or flat (a template's flat form is its OPT), with sub-tabs:
  - ADL2 paths: table of path, RM type, AOM type (e.g. `C_COMPLEX_OBJECT`); filter All / Locatables / Data values / Primitives; Physical or Logical paths (in the language shown).
  - Interface tags: table of path and tag, with a choice of separator (`a_b`, `a-b`, `aB`).
- Slots tab (`SlotViews.kt`): two trees side by side - the slots (path, number of fillers) with the archetypes that can fill each; the archetypes with slots this one can fill, with those slots. Double click (or context menu) on an archetype shows it in the library tree.
- After each compile of the library, the slot fillers of all archetypes are worked out (`indexSlotOwners`), so that each knows the archetypes whose slots it can fill.
- Choices (filter, logical paths, separator) are kept per window from one archetype to the next.

### Phase 4 (2026-11-16) - done, not committed
- bmm-tools: new `bmmUi` module (`BmmIcons` with the `icons/bmm` SVGs; `ClosureTreeSource` and its nodes; `classKind`), moved out of bmmWorkbench, which uses it.
- workbenchUi: `TreeView` takes optional `columns` (`TableColumn<TreeItem>`), with `treeColumnTitle` / `treeColumnWeight`: a tree-table. `TextPart` has an optional `color`.
- awbGui Definition tab (`DefinitionViews.kt`), differential or flat: tree-table of the constraints (objects, attributes, primitive constraints, slots with their include/exclude assertions, archetype roots, use_node proxies), with columns Occ., Card., Constraint, Description.
  - Icons: new SVGs `icons/am` (generated by `awbGui/iconsrc/make_aom_icons.py`), by AOM kind, multiplicity (1, ?, +, *) and specialisation status (colour: added blue, redefined orange, inherited grey); option "RM icons" uses the openEHR RM class icons (with `_slot` / `_reference` variants) instead.
  - Specialisation status: from the node code at the archetype's level if added/redefined there; else in the flat form as set by the flattener; in the differential form an inherited code means redefined.
  - Option "RM properties": the properties of the RM class of each object not constrained, in teal, each expanding to its closure (from `bmmUi`).
  - Option "Node ids". Texts of inherited codes come from the flat archetype's terminology.
- Archetype tool bar: the compile summary shrinks (ellipsis) so that the form and language controls stay whole.

#### Adjustments after phase 4
- Definition: no Description column.
- "Domain" / "RM" toggle (instead of "RM icons"): Domain shows objects by the texts of their codes (the RM class only for nodes with no text), with domain icons; RM shows the RM classes with the generic AOM icons.
- Domain icons: the CKM SVG icons of openEHR RM classes (https://ckm.openehr.org/ckm/pics/rm/<name>.svg, Apache 2.0, by Thomas Beale for openEHR.org; 39 found; in `icons/rm/ckm`, with `_dark` variants made by `awbGui/iconsrc/make_dark_svgs.py`; mapping by class in `DefinitionViews.kt`, slots by the class of their fillers, intervals by the type of their limits); else the ADL Workbench PNGs; else the generic icons.

#### Adjustments 2 after phase 4
- Definition: initially expanded as far as the structure: the attributes, and the objects of the RM's locatable class (AMM profile `locatable_class`, formerly `archetype_parent_class`, e.g. LOCATABLE) except those with none under them (e.g. ELEMENTs, collapsed); the root always (`expandStructure`). Without a locatable class, all the constraints are expanded.
- RM icons (`bmmUi` `RmIcons`): SVGs named by class in lower case (`observation.svg`; variants `<class>-slot`, `<class>-reference`, `dv_interval-<parameter>`; else `slot`), a class without one taking that of its nearest ancestor (not Any). Looked up first in `<BMM repository>/resources/icons` (files, via `SvgIcons(dir, fileDirectory)`), then in `bmmUi` resources `icons/rm/<repository key>` (the CKM icons, renamed by class, for `openehr`), then the ADL Workbench PNGs (openEHR). Used by the Definition (Domain mode) and by the RM class nodes of the library tree.
- The bundled icons are in `bmmUi` rather than bmmWorkbench, as awbGui depends on `bmmUi` (not on bmmWorkbench); both apps can use them.

#### Adjustments 3 after phase 4
- No RM-specific icons in the tools: the bundled CKM copies (bmmUi) and the ADL Workbench RM PNGs (awbGui `icons/rm/openehr`) are removed. RM icons come only from the BMM repository: `<repo>/resources/icons/light/<name>.svg` and `dark/<name>_dark.svg` (`SvgIcons` takes a separate dark directory); otherwise the generic icons (AOM icons in the Definition, the class icon in the library tree).

#### Adjustments 4 after phase 4
- Definition: attributes have the BMM property icons (`BmmIcons.propertyPainter`; single/multiple, mandatory by the existence of the archetype else of the RM property); the generated `c_attribute` icons are removed.
- Node ids shown in the form `id4.1|text|` (code and bars subdued), after the RM class in RM mode (e.g. `ELEMENT id5|Systolic|`); a node with no text shows its code alone.
- Columns: Existence (of an attribute: that of the archetype, else in grey that of its RM property), Occ./Card. (the occurrences of an object, or the cardinality of an attribute), Constraint.

#### Icons redrawn (2026-11-16)
- openEHR BMM repo (`openehr-bmm/resources/icons`, light and dark): composition (15% bigger); new entry (composition page, light blue, dark blue box), care_entry (entry + ℞), section (page + 3 lines), ehr (outline cylinder), demographic (person), item (cluster in outline), item_tree (cluster in teal); slot, cluster-slot, element-slot: the arrow removed, a 3-sided box (open on the right) around the rest.
- Library tree: a package node (e.g. EHR, DEMOGRAPHIC) has the RM icon of its name (`RmIcons.painter(source, name)`), from the repository of the first class under it (a publisher's models can be in several repositories, e.g. org.openehr models in the splash repository); the domain node (e.g. healthcare) has the generic Model icon (`awbGui` `icons/library/model.svg`).
- The scripts are in bmm-tools `bin`: `make_openehr_icons.py` (the redrawn openEHR icons, the slot boxes - once only, marked - and optionally the generic Model icon) and `icon_sheet.py` (a PNG sheet of icons at 16/64 px on light and dark backgrounds).
- An RM class with no icon published with its RM has the BMM class icon (abstract or not), in the library tree and in the Definition (Domain mode).
- Package nodes (e.g. EHR, DEMOGRAPHIC) have a generic blue outline folder (`icons/library/package.svg`), not RM icons (the openEHR `ehr`, `demographic` icons removed); the domain node a yellow outline folder with the three-node model inside (`model.svg`). Both generated by `awbGui/iconsrc/make_library_icons.py`; the model icon is no longer made by `make_openehr_icons.py`.
- More openEHR icons (`make_openehr_icons.py`): item_structure (ITEM in grey, abstract); history (a blue time axis with an arrow, and 4 grey event lines of different heights and widths); event, point_event, interval_event (as history, with one line bright blue: medium, thin, thick); slot (a question mark in the box of slots). The package folder has a light variant for dark themes (`package_dark.svg`).
- Defaults of a new session: Flat (archetype tool bar); in the Definition, Domain, Node ids off.

#### Window layout (after phase 4)
- Right of the tree: a tool bar with the search of the tree (moved from the left; the library drop down stays there), and at the right Differential/Flat and the language; under it, one tab per archetype or template opened (closable), titled `<RM class>-<first 12 characters of the concept>` (e.g. OBSERVATION-blood_pressu), with the full id as its tooltip (workbenchUi `Tab.tooltip`). Each tab has a line with the icon, id and compile state, over the archetype's pages (Description ... Adl14 codes). Selecting an archetype in the tree opens (or selects) its tab; a new tab shows the page shown in the tab selected before; clicking a tab selects its archetype in the tree. `LibraryState.archetypeTabs` (`ArchetypeTabs`).
- Definition: the RM properties (not constrained) have no type in the Constraint column.

### Phase 5 (2026-11-16) - done, not committed
- Tools menu: Export... and Reports..., each opening a window of its own for the library of the window (`ToolWindows.kt`, `LibraryToolState`; `LibraryState.exportTool`, `reportsTool`). Runs in the application's scope, with the compiler (so not at the same time as a compile); closing the window does not stop a run. Messages go to the library's console, as before.
  - Export: form (differential, flat and OPTs, OPTs only), syntax (ADL2, JSON), coding (as the library, ADL 2, ADL 1.4), RM multiplicities (not for differential), output directory under the library root (default the standard generated directory for the settings). The output directory is deleted and regenerated, so: it must be relative, under the root, not the root, not `adl2` or `adl2-shredded`, not hidden; an existing non-empty directory other than one the tools generate needs "Replace and export".
  - Reports: the terminology of the binding reports (SNOMED CT, LOINC), and optionally the knowledge graph (from the differential or flat form); in `reports` and `kg`.
  - Progress (step, archetypes done of total), Stop, a summary of the result, and Open folder.
- ammParser: `BuildTracker` (start, progress, cancel) taken by `ArchetypeLibraryInterface.export`, `report`, `exportKnowledgeGraph` (optional `tracker`); report() skips the statistics if stopped.
- Checked on the scratch copies: export of the tpl library (29 files), CKM flat JSON with RM (1559 files, 71 invalid skipped, ADL 1.4 codes restored), CKM reports with the knowledge graph; the replace confirmation and the refusal of `adl2`. The runs were too quick to see the progress bar or Stop on screen (covered by `BuildTrackerTest`).
- Generated files layout (2026-11-17, from the user's new header of `ArchetypeLibraryInterface`): exports go to `gen/<syntax>` (`libraryGeneratedDir(path, syntax)`, `generatedDirName`), each form in `diff/`, `flat/`, `opt/`, mirroring `adl2`; names `.adls`, `.adl`, `.opt.adl` (ADL2), `.diff.json`, `.flat.json`, `.opt.json` (JSON; `AomForm.SRC.fileSuffix` is now `.diff`), with `+rm` before the syntax extension when the RM is included (`.opt+rm.json`, `+rm.adl`). `ExportFileKind` / `ExportFileType` (in `ArchetypeLibraryExporter.kt`) hold the rules. An export no longer deletes its directory: it removes only the files of the types it writes (then empty directories), so the forms, and the files with and without RM, live side by side. awb: its exports go to the default directories (the JSON OPTs-only export dropped, as the flat JSON export writes the same OPTs). awbGui: default output `gen/<syntax>`; the replace confirmation now asks only when a non-generated directory has files of the types written. `reports/` and `kg/` unchanged.

### Icons (2026-11-17) - done, not committed
- The PNG icons of archetypes and library trees (`icons/archetype`, from the ADL Workbench) are replaced by SVGs, generated by `awbGui/iconsrc/make_archetype_icons.py`: archetype (A), template (T), overlay (OV) in each compile state (grey: not compiled; badge orange: parsed, red: failed, green tick: valid, yellow tick: warnings), categories, catalogue, folders, model, model group, slot fillers; `_dark` variants where the colours need them. `AwbIcons` uses `SvgIcons` (its painters are now composable). The 7 unused PNGs (archetype_reference, compile, description, diff, errors, flat, template_category) are removed. The app icon (`icons/app/splash-logo.png`) stays a PNG.

### UI tweaks (2026-11-17) - done, not committed
- The Source tab shows the archetype's whole source file in `adl2/` (`ArchetypeLibraryInterface.legacySourceFile`: in the directory mirroring the shredded one, the file named after the id, else the one whose id it is); the definition (`definition.cdl`) moved to a Source sub-tab of the Definition tab (sub-tabs Tree, Source).
- Tab order: Description, Terminology, Definition, Interface, Slots, Source, Flat, OPT, Adl14 codes, Annotations, Validity.
- Archetype tab titles: the RM class's short name from `rm_short_names` in the RM's `amm_profile.json` (bmm-tools `AmmProfile.rmShortNames`, `rmShortName`), else its first 4 characters, then `-` and the start of the concept, e.g. OBS-blood_pressu.
- The tree by RM class opens out by default to the classes, with the leaf classes (only archetypes under them) collapsed; the file tree as before (first level).
