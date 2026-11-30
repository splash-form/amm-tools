// The settings file is the entry point of every Gradle build.
// Its primary purpose is to define the subprojects.
// It is also used for some aspects of project-wide configuration, like managing plugins, dependencies, etc.
// https://docs.gradle.org/current/userguide/settings_file_basics.html

dependencyResolutionManagement {
    // Use Maven Central as the default repository (where Gradle will download dependencies) in all subprojects.
    // mavenLocal() is needed because this build includes grammar-tools (see includeBuild below):
    // this repository list governs dependency resolution for the whole composite, including
    // grammar-tools' own external dependency on org.splashform:bmmUtils (published from bmm-tools
    // via `./gradlew :bmmUtils:publishToMavenLocal`), which its own settings.gradle.kts repos don't reach.
    @Suppress("UnstableApiUsage")
    repositories {
        mavenLocal()
        mavenCentral()
        // Compose Multiplatform's androidx dependencies (awbGui)
        google()
    }
}

plugins {
    // Use the Foojay Toolchains plugin to automatically download JDKs required by subprojects.
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.8.0"
}

//rootProject.name = "amm-tools"

// grammar-core and elParser are shared with bmm-tools via the sibling grammar-tools repo,
// pulled in as an included build so `libGrammars`/implementation dependency substitution on
// "org.splashform:grammar-core" / "org.splashform:elParser" resolves to real projects.
includeBuild("../grammar-tools")

// bmm-tools (bmmModel/bmmParser) is pulled in the same way, so dependency substitution on
// "org.splashform:bmmModel" / "org.splashform:bmmParser" resolves to real projects — needed so
// the archetype-repository catalogue code (Task03) can gate archetype loading on a real BMM
// reference model, held in bmmParser's BmmEnv. bmm-tools' own settings.gradle.kts also includes ../grammar-tools; Gradle
// de-duplicates nested includeBuild references to the same canonical directory.
includeBuild("../bmm-tools")

include(":ammParser")
include(":ammModel")
include(":ammUtils")
include(":adl14Converter")

include("awb")
include("awbGui")
