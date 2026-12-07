import org.gradle.internal.extensions.core.extra
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// The archetype workbench: a desktop (Compose Multiplatform) browser of archetype libraries,
// each in a window of its own. The command-line tool is the `awb` module.
plugins {
    kotlin("jvm")
    id("convention.build-convention")

    // Compose compiler plugin: its version must be that of the Kotlin plugin (from buildSrc)
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.0"
    // Compose Multiplatform (desktop)
    id("org.jetbrains.compose") version "1.8.2"
}

val bmmToolsVersion = extra["bmmToolsVersion"]
val grammarToolsVersion = extra["grammarToolsVersion"]
val kotlinSerializationJsonVersion = extra["kotlinSerializationJsonVersion"]

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    // the generic UI components of the workbenches (from bmm-tools)
    implementation("org.splashform:workbenchUi:$bmmToolsVersion")
    // the BMM icons and closure trees, for the RM over the definition of archetypes
    implementation("org.splashform:bmmUi:$bmmToolsVersion")
    // terminologyUi: the views of the terminologies and units, shared with the BMM workbench
    implementation("org.splashform:terminologyUi:$bmmToolsVersion")

    implementation(project(":ammUtils"))
    implementation(project(":ammModel"))
    implementation(project(":ammParser"))
    implementation(project(":adl14Converter"))
    implementation("org.splashform:terminology:$bmmToolsVersion")
    implementation("org.splashform:bmmModel:$bmmToolsVersion")
    implementation("org.splashform:bmmParser:$bmmToolsVersion")
    implementation("org.splashform:grammarUtils:$grammarToolsVersion")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:$kotlinSerializationJsonVersion")

    testImplementation(kotlin("test"))
}

compose.desktop {
    application {
        // ArchetypeWorkbench.kt declares `@file:JvmName("ArchetypeWorkbenchGui")`
        mainClass = "org.splashform.awbGui.ArchetypeWorkbenchGui"

        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Dmg, TargetFormat.Msi)
            packageName = "archetype-workbench"
            packageVersion = "1.0.0"
            linux {
                // the SPLASH logo (splash-media images-src/logo/splash-logo4.png), squared on its own background
                iconFile.set(project.file("src/main/resources/icons/app/splash-logo.png"))
            }
        }
    }
}
