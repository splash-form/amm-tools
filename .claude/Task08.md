# Objective

Further ADL Workbench conversion - reporting and statistics.

## Detailed Requirement

### Reports

Reporting is implemented in the Eiffel code in the class ARCHETYPE_REPORTER (/home/thomas/openEHR/tools/adl-tools/components/archetype_repository/src/reporting), which like ARCHETYPE_EXPORTER, inherits from BUILD_MANAGER. Actual reports are instances of ARCHETYPE_LIBRARY_REPORT.

In ARCHETYPE_REPORTER there are methods output_to_json() and output_to_csv(). These would be implemented differently from the Eiffel.

Reports are an ArchetypeLibrary level concept, i.e. they run over a whole library. In the amm-tools architecture, it will be convenient to enable them to be run across a whole repository, i.e. iterate over every library in the repo. An object in ArchetpeEnv would be a convenient entry point.

We don't need all the reports from the Eiffel - dont bother with LOINC_ARCHETYPE_MAP_REPORT or KEYWORDS_REPORT.

When reports are run, in the new repository structure, the output should go to /reports/<arch-library-name/<report-name>.<ext> where ext will be json or csv.

### Statistics

Statistical analysis is implemented in the ARCHETYPE_STATISTICAL_ANALYSER class (/home/thomas/openEHR/tools/adl-tools/components/archetype_repository/src/statistics). Statistics are generated from the ARCH_LIB_ARCHETYPE.generate_statistics, called by ARCHETYPE_LIBRARY.gather_statistics, called in turn by ARCHETYPE_LIBRARY.build_statistics.

In the Eiffel original, statistics are output by the GUI reading the contents of ARCHETYPE_STATISTICAL_REPORT. Here we need an ARCHETYPE_LIBRARY_STATS_REPORTER or similar that write the statistics out to an md (markdown) and/or JSON file. The output would go in the same place as reports for the library, in files called library-statistics.md and library-statistics.json.

## Target locations

Converted reporting classes can go in ammModel/.../aom2/reporting; statistical analyser classes in ammParser/.../archetypeStatistics.

## Unit tests


Create tests to exercise all reports and statistics for the openEHR-CKM and splash-archetypes repoitories.

## Decisions

Recorded after analysis of the Eiffel sources against the Kotlin code.

### Locations

The reports operate on `ArchLibArchetype` and `ArchetypeLibrary`, which are in ammParser, and ammModel
can't depend on ammParser. So everything goes in packages under ammParser, and nothing in ammModel:

- `archetypeReporting`:
    - the report data tree (`ReportData`, `ReportDataNode`, `ReportDataGroup`);
    - `ArchetypeLibraryReport` and the concrete reports;
    - the missing-codes visitor and its result classes;
    - `ArchetypeLibraryReporter`, a `BuildManager` modelled on `ArchetypeLibraryExporter`.
- `archetypeStatistics`:
    - `ArchetypeStatisticalAnalyser` and its definitions;
    - `ArchetypeStatisticalReport`, `StatisticalDatum`, `ReportedStatisticalDatum`, `RmClassStatistics`;
    - `ArchetypeLibraryStatistics`, `ArchetypeLibraryStatsReport`;
    - the stats reporter, which writes `library-statistics.md` and `library-statistics.json`.

### Entry points

- An `ArchetypeEnv.archetypeLibraryReporter` object (lazy, like the compiler and exporter) runs the
  reports over the current library.
- `ArchetypeRepositoryInterface.report()` iterates over every library in the repository: it compiles
  each library, then runs the reports and the statistics. Output goes to
  `<repo>/reports/<library-name>/<report-id>.<csv|json>`, plus `library-statistics.md` and
  `library-statistics.json` in the same directory.
- Only valid archetypes are reported on, as in the Eiffel `report_process_archetype`.

### Reports

The binding terminology is a reporter setting, defaulting to SNOMED CT, instead of the Eiffel's
hard-wired `loinc`. The report logic is otherwise the same as the Eiffel. Terminology ids in
archetypes vary (`SNOMED-CT`, `snomedct`, `LOINC`, `loinc`, ...), so binding lookups match the
terminology id case-insensitively, against a set of aliases for the chosen terminology. The ids of
the terminology-specific reports are derived from the terminology name, e.g.
`Snomed_archetype_id_map`.

| Report (Eiffel class) | Output | Content |
|---|---|---|
| `library_elements_report` (`LIBRARY_ELEMENTS_REPORT`) | CSV | One row per id-coded node: archetype id, id-code, path, `use_archetype` reference, description, binding code (in the chosen terminology) |
| `Arch_id_to_tpl_id_map` (`ARCH_ID_TO_TPL_ID_MAP`) | CSV | One row per (archetype used, template) pair |
| `Value_sets_report` (`VALUE_SETS_REPORT`) | JSON | For each archetype, its ac-codes with definitions and bindings, and their members with definitions |
| `Specialisation_graph` (`SPECIALIZATION_GRAPH`) | CSV | Each archetype with its specialisation lineage |
| `<Terminology>_archetype_id_map` (`LOINC_ARCHETYPE_MAP_REPORT`) | CSV | One row per bound node: binding code, archetype id, id-code, path, `use_archetype` reference, description |
| `Template_missing_codes` (`MISSING_CODES_VISITOR`, `ARCHETYPE_MISSING_CODES*`; the Eiffel adlc `TEMPLATES_MISSING_CODING` command) | JSON | For each valid template, visit the OPT. For each archetype root in it (keyed by OPT path), list the id-coded nodes with no binding in the chosen terminology, and the value-set constraints whose ac-code has no binding in any terminology |

`KEYWORDS_REPORT` is not converted.

The missing-codes report is converted as a report of the reporter, not as a separate command. It is the
only report that runs on templates' OPTs. The others select artefacts as in the Eiffel:

| Report | Artefacts reported on |
|---|---|
| Library elements report, terminology map | Archetypes only, not templates or overlays |
| Value sets report | Everything except templates |
| Archetype id to template id map | Templates only |
| Specialisation graph | Everything |

### Output formats

- **CSV:**
    - a header row of column names (`arch_id`, `id_code`, `path`, ...), which the Eiffel doesn't have;
    - standard CSV quoting (RFC 4180) of every field, replacing the Eiffel quoting agent on one column
      and the hand-added quotes in `Specialisation_graph`.
- **JSON:** written with kotlinx.serialization from the report data tree, without type names, as the
  Eiffel `output_to_json` does.
- **CSV or JSON:** as in the Eiffel `do_finalise_build`, table reports are written as CSV, and tree
  reports as JSON.

### Statistics

- Statistics are generated in differential mode, as in the Eiffel `gather_statistics`:
  `ArchLibArchetype.generateStatistics(inDifferentialMode)` uses the parent's flat form for
  specialised archetypes.
- `ArchetypeLibrary.buildStatistics` and `gatherStatistics` produce:
    - the compilation statistics;
    - the per-RM-schema `ArchetypeStatisticalReport`s, merged across archetypes;
    - the terminology-bindings table.
- The JSON and markdown output both contain:
    - the compilation counts: total, valid, specialised, client and supplier archetypes;
    - the per-RM archetype metrics, each with total, min, max and average: nodes, archetypable
      nodes, data value nodes, id/at/ac codes, and id/at/ac code bindings;
    - the RM class and attribute breakdown, grouped by archetype parent class, data value parent
      class and primitive. The Eiffel only showed this in the GUI;
    - the terminology-bindings table: archetypes per terminology.
- Metric names are the texts from the Eiffel message database, e.g. "Archetypable nodes".

### Conversion notes

- **Gaps to fill in the Kotlin model:** `Archetype.semanticPath`, `pathMapMatchingRmType`,
  `pathsMatchingRmType`, `locatableDescriptions` and `interfaceDescriptions`, and in
  `ArchLibArchetype`, `locatablePathMap` and `locatableDescriptions`. These use the AMM profile's
  `archetypeParentClass` from the BMM model.
- **Primitive types:** BMM `is_primitive_type` is now `BmmClass.isBuiltin`.
- **Domain types:** the analyser's `C_DOMAIN_TYPE` branch (`constrained_rm_attributes`) is dropped,
  since the Kotlin AOM has no `CDomainType`.
- **Eiffel bug:** `ARCHETYPE_REPORTER.reports` registers `report3` twice. This is harmless and isn't
  reproduced.


## Implementation notes

Deviations from the Eiffel found during implementation:

- **RM class groups.** The Eiffel uses the archetype parent class table (e.g. `LOCATABLE`) as its
  default table, so classes that are neither data values nor primitives, e.g. `CODE_PHRASE`, are
  reported as `LOCATABLE` classes. Here they go in a separate `Any` group.
- **Supplier archetype count.** An archetype's slot owners are only posted when the slot fillers
  of the owning archetypes are computed, which happens on demand (in the Eiffel, from the GUI). So
  in batch use, the count of supplier archetypes was always 0. `ArchetypeLibrary.buildStatistics`
  now computes the slot fillers of every archetype first.
- **`StatisticalDatum.merge`.** In the Eiffel, an unset (zero) minimum stays zero when merged with
  a set one. Here it takes the other minimum.
- **Averages.** These are truncated to integers, as in the Eiffel.
- **Statistics are not cached.** They are not rebuilt on access after further compile activity:
  `buildStatistics` is called explicitly, by `ArchetypeLibraryStatsReporter`.
- **Descriptions.** "(ITEM NOT FOUND}" (an Eiffel typo) is written "(ITEM NOT FOUND)". Texts are
  in the context language (default `en`) if the terminology has it, else in the original language.
  The Eiffel assumes `en` is present.
- **Terminology aliases.** The LOINC aliases include `LNC` and `LNC205`, which occur in CKM.
- **Missing codes.** For a value-set constraint whose identified parent node can't be found, the
  constraint is skipped rather than failing.
