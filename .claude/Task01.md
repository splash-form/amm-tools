# Objective

Cross-compile core parts of the AOM2 (archetype) meta-model classes, and supporting libraries, from original Eiffel code.

# Detailed Requirement

## Libraries to convert

The main library to convert is the meta-model of openEHR Archetypes. The main classes are found in /home/thomas/openEHR/tools/adl-tools/libraries/openehr/src/am/archetype. Since archetypes have inheritance and composition, somewhat like an object-oriented language, there are various other tools, such as flatteners and validators, found in /home/thomas/openEHR/tools/adl-tools/components/adl_compiler/src.

The core classes rely on some generic exernal libraries, that are found under /home/thomas/Eiffel/EOMF/library, in particular, the object_graph library, which provides the structural representation for the core archetype classes.

## Target locations

The newly created Kotlin classes will go into this project, as follows.

* openEHR/tools/adl-tools/libraries/openehr/src/am/archetype -> :ammModel/src/main/kotlin/model
* /home/thomas/openEHR/tools/adl-tools/components/adl_compiler/src/validator and comparator -> :ammModel/src/main/kotlin/validator, flattener, comparator.
* /home/thomas/Eiffel/EOMF/library, in particular/object_graph -> :ammUtils/src/main/kotlin/object_graph

## Strategy 

Not all Eiffel code needs to be converted. There are libraries in sibling directories of the ones mentioned above that I will no longer use, e.g. openehr/src/am/persistence, and quite a few others.

In the first pass, review the indicated Eiffel classes, and convert the object_graph library to start with.

Next convert the core archetype classes.

Then the comparator / flattener and validator classes.

On its own, this will not build anything working, as I have to integrate the new ammParser into these new classes.

## Unit tests

Create some unit tests for the object_graph library initially.

# Testing

Testing will be described in a subsequent task.

