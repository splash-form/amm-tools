# Objective

Create an ADL2 archetype 'shredder'. 

# Detailed Requirement

## Design concept

ADL2 archetypes are normally available as single file artifacts, containing multiple syntaxes, language translations and so on. The object of this work is to 'shred' this kind of file into what will become the new normative format, consisting of multiple files. The new format will allow easier parsing (one syntax per file) and easier generation of downstream artifacts.

The shredding operation involves parsing, but only sufficient to slice the archetype file up. One of the key parts of the operation is to convert the now-obsolete ODIN syntax into JSON (and probably YAML in the future).

## Repository structure

The overall structure of an archetype repository on which shredding can be performed is as follows:

<repo-root>
    +--- adl2/
    |       +--- flat ADL2 files, freely arranged in directories, with _repo_lib.json files to indicate logical 'libraries'
    |
    +--- adl2-shredded
            +--- copy of /adl2 file structure, but with archetype files replaced by the shredded structure shown below.

## Shredded form

The output structure is a small file system hierarchy, of the following form: 

<archetype id root (no version info)>/
    +--- v0/
    |     ...
    |
    +--- v1/
          +--- metadata.json                        # metadata from top of file
          +--- model/
          |     +--- definition.cdl                 # main definition part, in 'cadl2' syntax
          |     +--- rules.el                       # optional; rule in EL or BEL syntax
          |
          +--- languages.json
          |
          +--- description/
          |     +--- description.json
          |     +--- details/
          |             +--- details-en.json
          |             +--- details-jp.json
          |             +--- etc
          |
          +--- terminology/
          |     +--- term_definitions/
          |     |       +--- term_definitions-en.json
          |     |       +--- term_definitions-jp.json
          |     |       +--- etc
          |     |
          |     +--- term_bindings/
          |     |       +--- term_bindings-snomed.json
          |     |       +--- term_bindings-loinc.json
          |     |       +--- etc
          |     |
          |     +--- value_sets.json
          |
          +--- annotations.json

The root directory is something like "openEHR-EHR-OBSERVATION.blood_pressure", i.e. without the version part.

The metadata.json file typically would be as follows:

```json
{
    "id": "openEHR-EHR-OBSERVATION.blood_pressure.v2.0.8",
    "artefact_type": "archetype",
    "adl_version": "2.1.0",
    "rm_release": "1.0.3",
    "generated": false,
    "uid": "1811b084-29c0-4bec-bde3-c70b7a5bc28e"
}
```
It may also have a "specialise" value, for specialised archetypes.

The contents of the other JSON files are direct equivalents of the relevant elements of the ODIN text.

## Development approach

See amm-tools/ammParser/.../adl2shredder for initial code structure. The general idea is that all the archetypes in the source area will be visited and shredded into the target directory (within the same folder structure as the source area).

There is already an Adl2Shredder parser and an Adl2ShredderListener that could be used as a basis to perform the actual work.

One thing that has to be done is to implement an Odin listener or visitor (or maybe more than one) that creates in-memory data structures that can be serialised to JSON (and possibly to YAML at a later point.)

The *entry point* for the process is he awb App, which calls AppShell.initialise(). From there, calls are made to RepositoryShredder.shred().

## Strategy 

Steps as follows.

1. review the existing code in the :awb and :ammParser modules.
2. produce an implementation
3. I will review and provide any adjustments needed
4. Commence development

## Unit tests

Create a unit test that shreds one archetype.





