# Objective

Refactor amm-tools to have just one library per repository.

## Detailed Requirement

We will simplify the tool by making a logical archetype library equivalent to a file system repository (usually a Git clone, but doesn't have to be.)

Only one control file, _repo.json will be needed at the root of a repo, no more _repo_lib.json files. We will no longer need library ids in paths under the top level directories.

In terms of software, we will no longer need both ArchetypeLibraryInterface and ArchetypeRepositoryInterface; we will collapse everything into the latter class. We will no longer need loops to iterate over archetype libraries in a repository.

We will keep ArchetypeRepositoryDefinition files, but consider the content to be what is currently in a _repo_lib file, except for shortname, whcih we don't use. I.e. only  root level _repo.json files will survive, but will have content from lib files (main field to use is idCoding). So we only need one class to represent the top level file, a merger of ArchetypeRepositoryDefinition and ArchetypeLibraryDefinition.

The classes ArchetypeLibraryGlobalIndex and ArchetypeRepositories are no longer both needed, they can be merged and simplified.

I have re-arranged two archetype repos, /home/thomas/Splash/splashlang/archetypes-adl2-tpl-demo and /home/thomas/Splash/splashlang/archetypes-reference to use the new structure and control files.

From the software point of view, we could just use ArchetypeLibrary/ies as the way of naming a repository of archetypes - i.e. get rid of 'ArchetypeRepository/ies' as a class name. This would reduce renaming, e.g. of classes like ArchLibXxx etc.

### Strategy

Carefully review the current software, and propose the cleanest possible sset of changes to implement this refactor. The resulting system should of course pass all existing tests, once they are adjusted. Note, that semantically there are no changes in the libraries, it is just that the libraries are now distributed 1:1 across repositories rather than N per repository.


## Decisions

### Classes

All classes are named `ArchetypeLibraryXxx`; the `archetypeRepository` package goes. A library is
a repository directory with a `_repo.json` file at its root.

| Old | New |
|---|---|
| `ArchetypeRepositoryDefinition` + `ArchetypeLibraryDefinition` | `ArchetypeLibraryDefinition`, read from `_repo.json`: `name`, `description`, `maintainer`, `maintainer_uri`, `idCoding` (default `adl2`). `shortName` and `remote` are dropped (`ArchetypeLibraryRemote` deleted). `key` = `maintainer-name`, e.g. `openEHR-CKM-mirror`. |
| `ArchetypeRepositoryInterface` + `ArchetypeLibraryInterface` | `ArchetypeLibraryInterface(rootPath)`: root path, definition, `adl2`/`adl2-shredded` dirs, `source` (an `ArchetypeLibraryFileSource` on the shredded dir), `library` (the in-memory library, built on first use; `refreshLibrary()`), `shred()` (with the library's `idCoding`), `export()`, `report()`, `exportKnowledgeGraph()`, without loops over libraries. |
| `ArchetypeRepositories` + `ArchetypeLibraryGlobalIndex` + `ArchetypeLibraryInterfaces` | `ArchetypeLibraries`: the libraries by key (interface, and in-memory library built on demand), lookup by root path, `extend(path)`, the current library. `ArchetypeEnv.libraries` replaces the three singletons. |

Members dropped as unused: `extendCreateLocal`, `validNewRepositoryPath`, `lastRepositoryInterface`,
`hasKey`, `wipeOut`, `reload`, `remove`, failed-interface bookkeeping, `populateLibraries`, and the
`export`/`report` pass-throughs of the set.

### Files and directories

- `_repo_lib.json` files are no longer read, and have been deleted from the repositories.
- No library level in the generated directories: `reports/<library key>/` becomes `reports/`, and
  `kg/<short name>/` becomes `kg/`. Exports already mirror `adl2/`.
- Knowledge graph URIs: the library segment is the library `name` (was `shortName`).

### awb

- `AppShell` extends `ArchetypeEnv.libraries` with each configured location; `App` iterates over
  the libraries.
- Bug fix: `AppConfig.CURRENT_LIBRARY_NAME` is `/repository/current_library_name`, matching
  `awb.cfg.json` (was `/repositories/...`, so never read).

### Tests

- `splash-archetypes` is retired: `TestRepositories` uses `archetypes-reference` (the former
  `ADLref` library) and `archetypes-adl2-tpl-demo` (the former `adl2_template` library).
- Library keys become `openEHR-CKM-mirror`, `openEHR-CKM-ADL2-test`, `splashform.org-SPLASH-ADL2-REF`
  and `splashform.org-SPLASH-ADL2-TPL`.

### Follow-up: no implicit current library, workspaces

- Every `ArchLibItem` holds the `library` it belongs to (constructor argument), used in place of
  `ArchetypeEnv.libraries.currentLibrary`.
- The compiler, exporter and reporter take the library in their build-setup arguments, and are
  no longer shared: `ArchetypeLibraryInterface` creates them for each operation, compiling under
  the library's lock (operations on one library are serialised, on different libraries may run
  concurrently). An export's summary carries its ADL 1.4 code restoration results.
- `ArchetypeLibraryInterface` holds its in-memory library (`library`, `refreshLibrary()`).
- `ArchetypeWorkspace`: a set of libraries (`ArchetypeLibraries`) used together, e.g. one per IDE
  project (a project-level service in a plugin). `ArchetypeEnv` keeps one default `workspace`
  (`ArchetypeEnv.libraries` is its libraries) for awb and the tests. The reference models
  (`BmmModelAccess`) remain shared by all workspaces.
