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

## Shared grammars: grammar-core and elParser

`ammParser`'s ANTLR grammars (`Adl2Lexer.g4`, `Adl2Parser.g4`) import foundational grammars
(`OpenehrIdsLexer`, etc.) that this repo does not own. Those grammars — and the base ANTLR parser
framework (`ElReader`, `Cadl2Reader`, error-handling infra) — live in the sibling
[`grammar-tools`](../grammar-tools) repo, shared with `bmm-tools`, because grammar reuse across
`.g4` files is a **source-level** concern (ANTLR needs the raw grammar text at generation time, not
a compiled jar) and can't be satisfied by an ordinary binary Maven dependency alone.

This repo pulls `grammar-tools` in as a Gradle **composite build**:

```kotlin
// settings.gradle.kts
includeBuild("../grammar-tools")
```

`ammParser/build.gradle.kts` then references `grammar-core`, `elParser`, and `testFixtures` by
coordinate rather than `project()` (they aren't modules of this build):

```kotlin
libGrammars("org.splashform:grammar-core:0.1.0")
libGrammars("org.splashform:elParser:0.1.0")
implementation("org.splashform:elParser:0.1.0")
testImplementation("org.splashform:testFixtures:0.1.0")  // ReaderTestUtil, for reader tests
```

Gradle substitutes these with the real projects from the included build because the group/name
match — the version string is required syntactically but is not what drives substitution, so it
does not need to be bumped in lockstep with `grammar-tools`' actual version.

This is resolved entirely **at source level**: `elParser`'s own dependency on `grammarUtils`, and
`testFixtures`' own dependency on `elParser`, are plain `project()` references inside
`grammar-tools` (all three live in that repo together), so no `mavenLocal()` entry or
publish-to-mavenLocal step is needed for any of it to build.

To work on `grammar-core`/`elParser`/`testFixtures` source itself, edit the sibling
`../grammar-tools` checkout directly — changes are picked up immediately here via the included
build, no publish step needed for local iteration. `grammar-tools` is an independent git repo;
push changes there directly to share them with `bmm-tools` or CI.

This is the same wiring `bmm-tools` uses to consume `grammar-tools` — see its `CLAUDE.md` for the
fuller rationale (it originally owned these modules before they were extracted).
