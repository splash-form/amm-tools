# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

amm-tools is a Kotlin/JVM toolchain for parsing and modelling ADL2/AMM (Archetype Meta-Model)
definitions, structured the same way as the sibling `bmm-tools` project.

## Build Commands

```bash
./gradlew build       # Build all modules (includes ANTLR code generation)
./gradlew run          # Run the app module, if it declares a main class
./gradlew test         # Run all tests
./gradlew check        # Run all checks including tests
./gradlew clean        # Clean build outputs
```

## Shared grammars: grammar-core, elParser, and grammarUtils

`ammParser`'s ANTLR grammars (`Adl2Lexer.g4`, `Adl2Parser.g4`) import foundational grammars
(`OpenehrIdsLexer`, etc.) that this repo does not own. Those grammars live in the sibling
[`grammar-tools`](../grammar-tools) repo, shared with `bmm-tools`. The base ANTLR parser framework
(`ElReader`, `Cadl2Reader`, error-handling infra) — `elParser` — lives in the sibling
[`bmm-tools`](../bmm-tools) repo instead (moved there from `grammar-tools` to simplify the BMM/EL
metamodel interdependencies). Grammar reuse across `.g4` files is a **source-level** concern (ANTLR
needs the raw grammar text at generation time, not a compiled jar) and can't be satisfied by an
ordinary binary Maven dependency alone — true of both repos' shared grammars.

This repo pulls in both sibling repos as Gradle **composite builds**:

```kotlin
// settings.gradle.kts
includeBuild("../grammar-tools")
includeBuild("../bmm-tools")
```

(`includeBuild("../bmm-tools")` is also needed for `bmmModel`/`bmmParser`, consumed by the
archetype-repository catalogue code — see its own entry in `settings.gradle.kts` — and for
`workbenchUi`, the UI components of the workbenches, and `bmmUi`, the BMM icons and class closure
trees, both used by `awbGui`, and `bmmOntology`, the IRI scheme of the IKM ontologies of the BMM
models, used by `ammParser` for those of archetype libraries, and `bmmEvaluator`, the evaluation of
the `as_string` functions of BMM classes, used by `ammParser` for the SPLASH web templates, and
`terminologyUi`, the views of the terminology and units repositories, used by `awbGui`.)

## Applications

* `awb`: the command-line archetype tool (compile, export, report a library, and write its
  knowledge graph and IKM ontologies; `--convert-adl14 <repository>` converts a repository's
  ADL 1.4 archetypes to legacy ADL 2 first, see the ADL 1.4 converter below).
* `awbGui`: the archetype workbench, a desktop GUI (Compose Multiplatform) browsing archetype
  libraries, one per window:
  `./gradlew :awbGui:run --args="[--cfg <awb.cfg.json>] [--bmm-cfg <bmmwb.cfg.json>] [<library>]"`.
  Its library tree has a tab each for the archetypes and the templates and overlays (each under
  the archetype it specialises, those archetypes shown too), by RM class or by file (`LibraryTreeSource`, `LibraryArtefactKind`); its console is pinned
  under the panes by default, or can lie over them.
  The ADL texts shown (source, flat and OPT in ADL, `definition.cdl`) have their definition
  sections (cADL) coloured, by the compiler's cADL lexer (`adlLanguage.Cadl2Tokenizer`, finding the
  sections with `Adl2Lexer`), in the colours of the BMM workbench (`workbenchUi.CodePalette`).
  Its Tools menu has a dialog each (Task015) to export a library (`gen/`), write its reports
  (`reports/`), and its knowledge graph and IKM ontologies (`kg/`), each a grid of the outputs
  to tick (`ExportOutput`, `ReportOutput`); the settings, the same for all libraries, are kept in
  the `outputs` member of `awb.cfg.json` (`OutputSettings`), saved on each run. Only the files of
  the outputs ticked are written afresh. (`awb` itself does not use these settings yet.)
  Tools > ADL 1.4 conversion..., shown only for a library with an `adl14/` directory, opens a
  window to run the ADL 1.4 converter (`Adl14ToolState`; options: convert the `.oet` templates,
  convert the `.t.json` templates, open the library again and compile it), with its progress and result; the logs of the conversion
  replace those of the last one in `logs/` (see the ADL 1.4 converter below).
  Tools > TODO/FIXME... opens a window, kept on top, of the TODOs and FIXMEs of the library's
  artefacts, found in their shredded forms (`amm2Materializer.ShreddedTodoFinder`: the texts that
  can be translated, through the `todos` of the section DTOs, and the comments of
  `definition.cdl`), scanned again as their files change; a click on a location opens its page
  (the definition source at its line, the description, terminology or annotations).
  File > Add library... (also a button under the list of libraries, when none is shown) adds a
  library directory the user chooses to the config, named by its key, if
  `ArchetypeLibraries.validCandidateLibrary` and not in the config already (`AwbApp.addLibrary`,
  else a dialog says why), saves the config, and opens the library.
  The definition tree shows removed nodes (objects with `occurrences matches {0}`, common in flat
  templates, and attributes with `existence matches {0}`), with their subtrees, unless hidden by
  its "Hide removed" toggle. Flat forms keep removed nodes, with their subtrees (the flattener
  marks a node prohibited by its own id rather than deleting it, and keeps the objects of a
  prohibited attribute); OPTs have none (`OperationalTemplateBuilder` removes them, and the
  attributes left with no objects).
  The default value of an object (`.default matches {...}`) is a `.default` node after its
  attributes, expanding to its attributes and values, with icons of their own (`icons/am`:
  `default_block-*`, `c_attribute-default`, `c_complex_object-default-*`,
  `c_primitive_object-default-*`: hollow, with `=`), its labels and values in yellow; primitive
  defaults (`; = value`) show, in yellow, in the
  constraint column. The OPT tab's first sub-tab, Tree, shows the OPT as the definition tree, with
  the texts of the codes of included archetypes from their component terminologies.
  A `use_archetype` node of the definition tree has a context menu item Show in library tree,
  selecting the archetype, template or overlay it refers to in the library tree.
  The Id-coding button (top right, by Language) shows all codes (definition tree, terminology,
  paths, flat/OPT/definition source texts) in ADL 2 coding or ADL 1.4 coding (`CodeDisplay`: the
  ADL 1.4 codes recorded by the shredder, else `Adl2TermCodeTools.adl2CodeToAdl14Code`), in all
  windows, kept in `awb.cfg.json` (`display_id_coding`).
  Its menus are File, View, Library, Tools and Help (About). The tabs of an artefact's page have
  icons (`icons/tabs`, some derived from the openEHR BMM icons, see its `NOTICE.txt`); those of
  Validity and Conversion are red or yellow when their messages have errors or warnings.
  Tools > ADL 1.4 codes... opens a window, kept on top, of the ADL 2 codes of the artefact selected
  with their ADL 1.4 codes (from the shredder's code map), following the selection
  (`Adl14CodesToolState`).
  The left panel's tabs Terminology and Units (after Archetypes and Templates) show the knowledge
  resources, the terminology and units repositories, as in the BMM workbench (`terminologyUi` of
  bmm-tools, Task20): their trees and search, the resources opened among the archetype tabs, the
  terminologies' texts in the language of the Language selector (which offers the terminologies'
  languages when a resource's tab is selected), else `en`.
  File > Config... opens `awb.cfg.json` in the editor of the platform (as the BMM workbench's
  File > Config...), read again when a window is next focused.
  Compose needs Google's Maven repository (AndroidX dependencies), declared in `settings.gradle.kts`.

The SPLASH web template (swt, `ammParser`, package `org.splashform.swt`, Task19) of an OPT:
`SwtGenerator` makes a tree of path elements (`SwtNode`) from the in-memory OPT and the BMM
model of its RM, with no RM-specific rules: each non-builtin object is a path element (named from
its term in the language given, else `en`, else from its RM attribute; `:0` under a container
attribute; the alternatives after the first named from their terms or types), but an object of a
container type of a single-valued attribute (`isContainerType`: from the attributes generated);
builtin attributes are suffixes after a dot (`systolic/value.magnitude`), `._type` where an object's
type differs from its attribute's;
the properties of the BMM feature group `infrastructure` excluded; the mandatory RM attributes
not constrained generated, and optional ones (prefix `OPTIONAL_PREFIX`, empty for now) of the objects of the OPT as `SwtRmAttributes`
says; the value of an attribute of a builtin type its atom, else the string of the type's
`as_string` in the BMM (`BmmStringEvaluator`, module `bmmEvaluator` of bmm-tools), else
an object of its properties; no path deeper than `MAX_PATH_DEPTH` (20) segments, e.g. through templates included in
templates (the elements left out counted in `pathsTruncated`, and logged on export); example values
from the constraints, else per builtin type. `SwtWriter` writes it flat or
structured. Exported as `ExportOutput.SWT_FLAT` / `SWT_STRUCTURED` to
`gen/swt/opt/<id>.swt.flat.json` / `.swt.structured.json`; shown in awbGui's OPT tab (SWT flat,
SWT structured), the choice of RM attributes kept in `awb.cfg.json` (`swt_rm_attributes`).

The IKM ontologies (`org.splashform.archetypeIkm`, Task014) are OWL (RDF/XML, via Eclipse RDF4J)
versions of a library, in `kg/ikm-<safe model id>-<library>.owl`, one per BMM model, importing the
RM ontologies of the BMM tools' IKM publisher (`ikm-<safe model id>.owl`), with a `kg/catalog-v001.xml`
for Protégé that assumes all the ontologies are in one directory. awb writes them only if its
config has `/kg/ikm` = true (they are large: 305 MB for 1559 archetypes); also `/kg/ikm_languages`
(default: the original language of each archetype), `/kg/ikm_opt_definitions`.

The comparator (`ammParser`, package `org.splashform.amm2Comparator`) is the inverse of the
flattener: `ArchetypeComparator.differential(flatParent, flatChild, refModel)` makes the
differential form of a flat specialised archetype (for archetypes authored or converted in flat
form, e.g. from ADL 1.4, Task16). It adds sibling orders where the child's order differs
(`SiblingOrderBuilder`, a longest common subsequence of node ids, as in Archie), removes what is
the same as the parent's (`DefinitionDifferentiator`), adding prohibitions of the parent's objects
the child doesn't have, compresses paths from the root (renamed objects included:
`/items[id2.1]/value`), and removes the terms, bindings, value sets, rules and annotations the
same as the parent's. With `adl14Mode = true` (for ADL 1.4 saved forms: forks of their parents,
with use_nodes not expanded), an object or attribute of the parent missing from the child, or a
language of the child not in the parent, is an error (`compare_e1..3`, to the `reporter`), and the
result is null. `ArchetypeComparatorTest` checks every specialised archetype of the CKM and
reference libraries: flattening its differential gives its flat form again, and so does compiling
a copy of the library with the differentials, in ADL, as the sources; and the same in ADL 1.4
mode, against forms flattened without expanding use_nodes.

Both read the archetype libraries from `~/.config/splash/awb.cfg.json` (`repository.locations`),
and the reference models from the BMM tools' `~/.config/splash/bmmwb.cfg.json`
(`reference_models`, see `ArchetypeEnv.loadReferenceModels`).

The ADL 1.4 converter (`adl14Converter`, package `org.splashform.adl14Converter`, Task16)
converts a repository's ADL 1.4 archetypes (`adl14/`) to legacy ADL 2 (`adl2/`: ADL 2 syntax
with the ADL 1.4 at-coding, which the shredder converts, `"id_coding": "adl14"`). `Adl14Reader`
reads an archetype with its own grammars (`Adl14Lexer`/`Adl14Parser`, line-oriented like
`Adl2Lexer`; `Cadl14Lexer`/`Cadl14Parser`, on the cADL 2 primitive grammars, with tokens for the
ADL 1.4 domain types `C_DV_QUANTITY <...>` and term constraints `[local::at1, at2]`), the ODIN
sections by the shredder's `OdinReader`. `Adl14ArchetypeConverter` builds an AOM 2 archetype with
ADL 2 codes (`Adl14Codes`: the shredder's conversions, and new codes from 9000 as in Archie),
with `Adl14DefinitionBuilder` (which also checks the units of `C_DV_QUANTITY` against the
units repository, as warnings), `Adl14TermConstraintConverter` (value sets, bindings, rubrics
from the SPLASH terminology) and `Adl14TerminologyBuilder`; `Adl14Conversion.legacyAdl2`
serialises it and restores the ADL 1.4 codes (`Adl14CodeRestorer`). A specialised archetype is
converted after its parent, in its saved (flat) form, its objects with no node ids taking those
of the parent's objects they match (or specialisations of them), `Adl14ChildReconciler` making
its codes and inherited terms consistent with the parent's; its differential form, the output,
is made by the comparator in ADL 1.4 mode, and given the parent's languages it lacks (terms
`*text (en)`). `Adl14RepositoryConverter` converts a whole repository: `adl14/**/*.adl` to
`adl2/**/<id>.adls` (replacing the `.adls` files there), `_repo.json` given `"id_coding":
"adl14"`, and a log per conversion, replaced by each (the time, e.g. `2026-04-01T13:20:01`, and
the statistics, then the sources not converted, those converted with errors, and the warnings;
`Adl14ConversionReport`): `logs/adl14_archetype_conversion.txt` for the archetypes,
`logs/oet_template_conversion.txt` for the OET templates (`logs/tjson_template_conversion.txt`
reserved for the `.t.json` converter), their statistics appended to `logs/conversion_history.txt`;
awb runs it with `--convert-adl14`. An included archetype not found
in any version is left out of its template with an error, so the template is converted with
errors (counted in the statistics, listed in the templates' log and the AWB's conversion window). Each
conversion also replaces `logs/adl14_conversion_messages.json` (`Adl14ConversionMessageFile`): for
each artefact converted (an archetype; a template, with its overlays), its source file and its
messages, each tagged with the artefact it is about; awbGui shows them in a Conversion tab
(`ConversionView`), only for artefacts converted from an original source. The Validity and
Conversion tabs are marked red (errors) or yellow (warnings only) (`Severity`); the icon of an
artefact everywhere (`AwbIcons.archetypeIconName`) takes the more severe of the two: a valid
artefact with conversion errors has a red badge with a tick (`*_error`). The library tree's context
menu of an archetype or template (not an overlay) has Open in file system (its `adl2` source file).
It also converts the repository's `.oet` templates (Task17): `OetReader` reads them,
`OetTemplateConverter` makes the template and an overlay per constrained inclusion, by applying
the rules (occurrences, renames and clones as specialised codes, inclusions as `use_archetype`
nodes, `hide_on_form` as `rm_overlay` visibility) and `OetConstraints` (texts, coded terms,
exclusions, types, quantities, counts, durations, events, names) to a copy of the saved form of
each archetype one level deeper, then differentiating it with the comparator (the new codes of
the template and its overlays from one counter, `Adl14CodeCounter`, so that no two are the same
in the OPT; an overlay named after its template and the archetype it specialises, each cut to
10..20 characters at a separator (`TemplateConversionContext.shortened`),
`t_heart_failure_clinic-reason_for_encounter`, then `_2`, `_3`, ... for the next overlays with
that name in the repository, and never the id of a template or archetype); an archetype
referenced in a version not there is taken in its newest major version.

And the Archetype Designer templates (`.t.json`, Task18; `logs/tjson_template_conversion.txt`):
`AdJsonReader` reads them leniently (`AdJsonTemplate`, the parts kept as JSON);
`AdJsonTemplateConverter` makes each artefact (the template, and each AD overlay) from its AD
definition, a differential nested from the root, as an ADL 2 differential (codes through the
parents' code maps; objects without node ids taking those of the parent's objects they match by
RM type; prohibitions by the parent's ids, without content; one-row tuples as plain attributes,
tuples in the parent's order; duration intervals in the pattern, `PD/|P14D..P99D|`), then flattens
it onto its parent and differentiates it again with the comparator. The template's id is from its
name, its version its `sem_ver`; an included template (`referenceType: templateId`) is a
`use_archetype` of the converted template (all templates' names reserved first, in the shared
`TemplateConversionContext`); AD's local code lists (`local_terms`...) become new local codes with
their texts, in a value set (their codes dropped), SNOMED lists the same, bound to the codes;
`defaultValue`s become `.default` objects. Malformed or not-valid source constructs are errors
(e.g. a list replacing a parent's value set with codes not in it, a SNOMED "code" that is an ECL
expression, a node the parent hasn't got). The OET and `.t.json` converters are tested on
`~/dev/karolinska/karolinska-models` (`Adl14ConverterTest`).

AOM 2 here also has constraint strengths (`CAttribute.constraintStatus`, cADL
`matches {preferred ...}`, also `extensible`, `example`) and the `rm_overlay` section
(`Archetype.rmOverlay`: `rm_visibility` by path, a visibility and an alias), read from
`rm_overlay.json`, serialised, flattened, differentiated, and merged into OPTs (an included
archetype's settings under the path of its root).

`ammParser/build.gradle.kts` then references `grammar-core`/`testFixtures` (from `grammar-tools`),
`elParser` (from `bmm-tools`), and `grammarUtils` (from `grammar-tools`) all by coordinate rather
than `project()` (none of them are modules of this build):

```kotlin
libGrammars("org.splashform:grammar-core:0.1.0")
libGrammars("org.splashform:elParser:0.1.0")
implementation("org.splashform:elParser:0.1.0")
implementation("org.splashform:grammarUtils:0.1.0")
testImplementation("org.splashform:testFixtures:0.1.0")  // ReaderTestUtil, for reader tests
```

Gradle substitutes these with the real projects from whichever included build publishes that
group/name — the version string is required syntactically but is not what drives substitution, so
it does not need to be bumped in lockstep with either sibling repo's actual version. It makes no
difference to this repo's build files which sibling repo a given coordinate's project actually
lives in, only that it's reachable via one of the `includeBuild` entries above.

This is resolved entirely **at source level**: `elParser`'s own dependency on `grammarUtils` is by
coordinate against the included `grammar-tools` build (the two live in separate repos now), so no
`mavenLocal()` entry or publish-to-mavenLocal step is needed for any of it to build.

To work on `grammar-core`/`testFixtures`/`grammarUtils` source, edit the sibling `../grammar-tools`
checkout; to work on `elParser` source, edit the sibling `../bmm-tools` checkout. Either way,
changes are picked up immediately here via the included build, no publish step needed for local
iteration. Both are independent git repos; push changes there directly to share them with the
other sibling repo or with CI.

This is the same wiring `bmm-tools` uses to consume `grammar-tools` — see its `CLAUDE.md` for the
fuller rationale (it originally owned `grammar-core`/`grammarUtils`/`testFixtures` before they were
extracted, and `elParser` before it moved on to `grammar-tools` and then back to `bmm-tools`).
