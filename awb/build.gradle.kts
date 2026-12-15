import org.gradle.internal.extensions.core.extra

plugins {
    kotlin("jvm")
    id("convention.build-convention")
    id("kotlin-publish")
    // the `run` task (and `installDist`/`distZip`) of the command-line tool
    application
}

val bmmToolsVersion = extra["bmmToolsVersion"]
val grammarToolsVersion = extra["grammarToolsVersion"]

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-cli:0.3.6")

    implementation(project(":ammUtils"))
    implementation(project(":ammModel"))
    implementation(project(":ammParser"))
    // the ADL 1.4 converter (--convert-adl14), with the SPLASH terminology it uses
    implementation(project(":adl14Converter"))
    implementation("org.splashform:terminology:$bmmToolsVersion")

    implementation("org.splashform:bmmModel:$bmmToolsVersion")
    implementation("org.splashform:bmmParser:$bmmToolsVersion")
    implementation("org.splashform:bmmOntology:$bmmToolsVersion")
    testImplementation("org.splashform:bmmParser:$bmmToolsVersion")

    implementation("org.splashform:grammarUtils:$grammarToolsVersion")

    testImplementation(kotlin("test"))
    testImplementation("org.splashform:testFixtures:$grammarToolsVersion")
}

application {
    // App.kt declares `@file:JvmName("ArchetypeWorkbench")`
    mainClass = "org.splashform.awb.ArchetypeWorkbench"
}
