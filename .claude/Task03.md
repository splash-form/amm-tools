# Objective

Cross-compile core parts of the AOM2 (archetype) meta-model classes, and supporting libraries, from original Eiffel code.

Phase 3: archetype compiler classes, i.e. Archetype_flattener etc.

# Detailed Requirement

## Libraries to convert

In this Task, the object is to convert the library in /home/thomas/openEHR/tools/adl-tools/components/archetype_repository/src/library and a bit of archetype_repository/src/repository. There are some generic classes like FILE_CONTEXT that can be found in the EOMF library.

## Conversion notes

Not all Eiffel code needs to be converted. Elements of the code relating to 'adhoc' archetypes and also to 'legacy' (ADL 1.4) archetype files may be omitted - they are not needed in the new code.

You will see reference to DT_XXX classes and dt_xxx routines ('DT' = data_tree library in EOMF/library). These can be ignored - they implement the same capability as libraries like Jackson that enable JSON serialise and deserialise. We'll replace any Eiffel use of DT later. Where there are calls to dt_routines, put a TODO comment with the original call.

In the Eiffel archetype_repository/src/repository package, there is code designed to support git file repositories. We don't need this at the moment, so just convert the bare structuers provided by ARCHETYPE_REPOSITORY_INTERFACE and ARCHETYPE_REPOSITORY_INTERFACES. You can ignore 'remotes', 'clone' and similar, but we want to retain ARCHETYPE_REPOSITORY_DEFINITION, which implements an in-memory version of a simple meta-data file.

## Calling logic

The entry-point ARCHETYPE_REPOSITORY_INTERFACE.make, which takes a file-system path as an argument. Here, use ~/openEHR/tools/CKM-mirror as the repository location. The call ARCHETYPE_LIBRARY.populate is the driver call to actually get the archetypes read in. This is called ultimately from SHARED_ARCHETYPE_LIBRARIES.use_current_library.

## Target locations

The newly created Kotlin classes will go into :ammModel/src/main/kotlin/aom2/arch_library

## Strategy 

Steps as follows.

1. review the main code, and any referenced EOMF classes
2. produce a conversion proposal, that may include replacing some elements of the original code, e.g. relating to file reading, string handling etc, with more typical Kotlin (or Java) lib calls.
3. I will review and provide any adjustments needed
4. Commence conversion

## Unit tests

Create a unit test that populates the library from the archetypes in ~/openEHR/tools/CKM-mirror. The _repo files at the top of CKM-mirror are the meta-data files that correspond to ARCHETYPE_REPOSITORY_DEFINITION. Anything further will require more work.





