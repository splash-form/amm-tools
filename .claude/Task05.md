# Objective

Convert compiler class from adl-tools Eiffel project to Kotlin. 

# Detailed Requirement

## Source code

The source classes reside in /home/thomas/openEHR/tools/adl-tools/components/adl_compiler/src/interface. They implement a generic 'build manager' and specific descendant tools, each a singleton, to manage compilation, publishing and so on.

## Target locations

The BUILD_MANAGER class can be converted to a Kotlin class compiler-tools :grammarUtils/src/main/kotlin/compilerUtils/BuildManager.kt.

The other classes (ARCHETYPE_COMPILER etc) will be converted to same-named classes in amm-tools :ammParser/src/main/kotlin/archetypeCompiler.

## Strategy

### General

All classes should be given a package path prefixed by org.splashform, like existing classes in the system, even though we don't use directories to represent this.

During conversion, fix the spelling of artefact -> artifact everywhere you see it.

Ignore inheritance of SHARED_XXX classes, since in Kotlin these will become direct mentions of 'object' singletons, no inheritance needed.

### BUILD_MANAGER

This class is nearly generic, except for the routine build_artefact() which takes an argument of type ARCH_LIB_ARCHETYPE. When converting, make the class formally generic i.e. BuildManager<T>.

### ARCHETYPE_COMPILER, SHARED_ARCHETYPE_COMPILER, and related

Convert these classes to equivalents in :ammParser/src/main/kotlin/archetypeCompiler, using the generic parameter of BuildManager appropriately.

## Unit tests

I will perform some manual work once this conversion is complete. Just create a boilerplate test file that mentions the key classes, and ensure a build succeeds.


