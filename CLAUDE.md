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

`ammParser/build.gradle.kts` then references `grammar-core` and `elParser` by coordinate rather
than `project()` (they aren't modules of this build):

```kotlin
libGrammars("org.splashform:grammar-core:0.1.0")
libGrammars("org.splashform:elParser:0.1.0")
implementation("org.splashform:elParser:0.1.0")
```

Gradle substitutes these with the real projects from the included build because the group/name
match — the version string is required syntactically but is not what drives substitution, so it
does not need to be bumped in lockstep with `grammar-tools`' actual version.

**Important:** because this build includes `grammar-tools`, this repo's
`dependencyResolutionManagement.repositories` (in `settings.gradle.kts`) governs dependency
resolution for the *whole* composite — including `elParser`'s own dependency on
`org.splashform:bmmUtils`, published from `bmm-tools`. That's why `mavenLocal()` is listed ahead of
`mavenCentral()` there: run `./gradlew :bmmUtils:publishToMavenLocal` from `bmm-tools` at least
once (and again whenever `bmmUtils` changes) before building this repo.

To work on `grammar-core`/`elParser` source itself, edit the sibling `../grammar-tools` checkout
directly — changes are picked up immediately here via the included build, no publish step needed
for local iteration. `grammar-tools` is an independent git repo; push changes there directly to
share them with `bmm-tools` or CI.

This is the same wiring `bmm-tools` uses to consume `grammar-tools` — see its `CLAUDE.md` for the
fuller rationale (it originally owned these modules before they were extracted).
