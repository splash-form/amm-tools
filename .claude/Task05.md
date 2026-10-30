# Objective

Convert further compiler functionality from adl-tools Eiffel project to Kotlin in amm-tools.

## Note on terminology

In the new development, the acronyms 'AMM' and 'AMM2' (AMM = Archetype Meta-Model) are equivalents of 'AOM' and 'AOM2' (AOM = Archetype Object Model, the old term for a meta-model).

## Detailed Requirement

## Current state 

An initial conversion from earlier tasks created basic versions of ArchLibXxx classes, ArchetypeCompiler, ArchetypeRepository, ArchetypeLibrary and related classes. We have since developed archetype shredding, which changes the file system representation of an archetype from a single file to a 'shredded' multi-file form, and a 'materializer' capability that can parse shredded archetypes into memory. We have left the rules parsing alone for now.

Consequently, some functionality in the original we no longer need to reproduce:

* file system reading and writing is replaced by the shredding / materialisation, plus new functionality to write that we will develop later
* adl1.4 and adl1.5 archetypes (aka 'legacy' in some of the original code) can be ignored, the target system is ADL2 only
* so-called 'ad hoc' archetypes do not need to be supported
* Error handling is done in a different way
* we don't need to implement the Git repository functionality from the original.
* we already produced a new implementation of the 'AOM profile', now know as AmmProfile, and read in directly from a file in the Reference Model (i.e. BMM) repositories. Most uses of AOM_PROFILE need to be converted, but using the simpler new form already implemented.

## Task goals

The aim of this round of work is to be able to run compilation (including flattening and validation) from the root AWB application (simulating a request to compile coming from a guture GUI).

1. The main logic of the ArchLibArchetype and ArchLibAuthoredArchetype classes, ArchetypeCompiler, and relevant capabilities in ArchetypeLibrary need to be converted, if they were left in the previous rounds.
2. The classes ArchetypeFlattener, and the aom_phase_1_validator, aom_phase_2_validator etc classes are needed. The classes PARSER_VALDIATOR and ANY_VALIDATOR are likely to be useful
3. The class ADL_2_ENGINE was designed to encpasulate the parse and validate calls, plus re-entrant parser and amm2Validator instances. Its facilities is called from ArchLibArchetype. This can most likely be replaced with calls from ArchLibArchetype, that directly invoke the validators.
4. There is an Eiffel class called AOM_POST_PARSE_PROCESSOR, which is used to adjust archetypes once converted to AMM form. This will need to be converted as well.
5. Since there will be compiling of hundreds of archetypes in a library, attention should be paid to performance and uncontrolled instance creation. In the original, ADL_2_ENGINE, ARCHETYPE_COMPILER and other classes (or their parts) are 'once' in Eiffel, i.e. Kotlin 'object' and made re-entrant, to limit in-memory instance creation. In Kotlin, feel free to manage this via stateless objects (i.e. no retained internal state) for validation, and other places it makes sense.

## Source code

Many of the source classes reside in /home/thomas/openEHR/tools/adl-tools/components/adl_compiler/src/interface. They implement a generic 'build manager' and specific descendant tools, each a singleton, to manage compilation, publishing and so on. Generic classes are in /home/thomas/Eiffel/EOMF/library.

I have done a few renames to make things simpler for maintainers:

* ArchetypeCompiler -> ArchetypeLibraryCompiler
* ArchetypeExporter -> ArchetypeLibraryExporter
* ArchetypeFileSource -> ArchetypeLibraryFileSource

In scope for this round: Archetype-level overlayDifferential (metadata/id — distinct from the already-converted CObject one), rebuild/rollUpInheritanceStatus/importDefinition, the cross-reference indices (suppliersIndex/slotIndex/useNodeIndex/valueCodesIndex/termConstraintsIndex/tupleParentIndex/rulesIndex) on Archetype itself, an ARCHETYPE_PATH_ANALYSER equivalent.

AUTHORED_ARCHETYPE_VALIDATOR can probably be bypassed, since materialization takes care of the structural representation. We will however need to add in some validation if it is not already there to cross-check that all languages mentioned in languages.json are indeed present in the other translatable parts of the archetype description.

COMPILER_ERROR_TYPES probably not needed for now.

## Target locations

The BUILD_MANAGER class has been converted to a Kotlin class compiler-tools :grammarUtils/src/main/kotlin/compilerUtils/BuildManager.kt.

The other classes (ARCHETYPE_COMPILER etc) will be converted to same-named classes in amm-tools :ammParser/src/main/kotlin/archetypeCompiler ; otherwise the target locations amm2Materializer, adl2Shredded will be used accordingly.

## Conversion Strategy

### General rules

All classes should be given a package path prefixed by org.splashform, like existing classes in the system, even though we don't use directories to represent this.

Ignore inheritance of SHARED_XXX classes, since in Kotlin these will become direct mentions of 'object' singletons, no inheritance needed.

Recreate the Eiffel 'feature' groups with comment lines like "// ---------------- access ---------------- " and similar.

### Order of work

Perform all the work necessary to achieve compilation of non-specialised archetypes, including handling of supplier lineage. This means flattening is not initially needed, nor validation relying on flattening. Once this is achieved, return to add flattening, and validation depending on it.

We will also come back later to deal with Annotations properly and also Rules.

### Parsing and Compilation

Because the new implementation is Antlr4-based, the parsing stage is more powerful than its Eiffel predecessor. For this reason, many errors will be caught either by Antlr parsing, or in the Cadl2BuilderVisitor pass, that previously were only caught by one of the Eiffel AOM_PHASE_N_VALIDATOR passes. The strategy we will use is that we catch errors as early as possible, and only continue processing an archetype (or template, later) if it has no errors in the previous pass. This means that some checks currently in the Eiffel AOM_PHASE_1_VALIDATOR (maybe a few in AOM_PHASE_2_VALIDATOR) will no longer be needed; however (IMPORTANT), don't skip checks in phase 1 or phase 2, that might still be entered if an archetype gets through parsing - e.g. relating to type errors that can only be properly checked with flattening (for specialised archetypes).

### Lineage construction

When an ArchLibAuthoredArchetype is created during the materialization pass, a chekc is made to see if it is specialised (look in meta-data.json), and if so, write the specialisation parent ref (which is often not a full archetpe id, it usually has partial version information, which has to be resolved later) to ArchLibAuthoredArchetype.parent_ref ('ref' here means: not id, just a 'reference' to the latest archetype matching the version part). Then, during ArchetypeLibrary.populateIndex(), there is a loop that processes all the ArchLibAuthoredArchetype objects, that connects them properly into the hierarchy.

### Flattening

In the amm2Flattener (ARCHETYPE_FLATTENER in the old code), there is a lot of intricate code which has been heavily tested. Unless you find a provable bug, this logic needs to be preserved via careful conversion. I would prefer to replace if/then/else changes with Kotlin when{} constructs for clarity, but the logic should not change.

In the original code, the amm2Flattener is invoked in a lazy fashion by a call to validate_flat(). This is not entirely necessary, and it may be clearer to just do it as a sequential compilation step (i.e. non-lazy).

### Annotations

Annotations can have multiple subsections. When we implement them, they will need a strategy like for description, i.e. an annotations/ directory then documentation/ with language-based files, but also (future) other subdirectories that are not necessarily language-based.

### Error handling

We want the whole system to use two modes of error handling:

1. Config, environment and other operational errors, including non-existent archetype repository, invalid archetype repository or library structure, broken .cfg file etc:
   a. Error causes an exception, reported through the Logger for the user to see
   b. Warning - non-fatal issue generates instant Logger output on the console but not an exception
   c. Trace / debug - visible on the console if the Logger level is set appropriately

2. Pre-comilation and compilation errors, related to the content of archetype repositories, including all Antlr parser errors (which currently are configured to generate an exception in my code):
   a. Classify as error or warning, generally following the VXXX or WXXX codes in the parser code
   b. Retain on a per-artefact basis (ArchLibArchetype), so that they be be inspected at will later on, e.g. in a GUI. This is schieved in the Eiffel code by inheritance of ANY_VALIDATOR into ARCH_LIB_ARCHETYPE; in Kotlin, inheritance will not be needed of course, just a per-node instance of an error accumulator.
   c. Accumulate all errors / warnings, and when compilation can go no further, output to the console (for now), preceded by a line (as I have done in the BMM compilation) indicating which archetype it is.

### Testing

Create tests that use the external openEHR-CKM archetype repository. For now, just hard-wire the location into the test class(es).

## PLAN

* Perform an analysis on the original and target code implicated in the above work.
* create a list of questions and unknowns for me to review
* we will iterate on the details
* when the unknowns are resolved, conversion can proceed.



