import org.gradle.internal.extensions.core.extra

plugins {
    kotlin("jvm")
    id("convention.build-convention")
    id("kotlin-publish")
}

val bmmToolsVersion = extra["bmmToolsVersion"]
val grammarToolsVersion = extra["grammarToolsVersion"]

dependencies {
    implementation(project(":ammUtils"))
    implementation("org.splashform:bmmModel:$bmmToolsVersion")
    implementation("org.splashform:grammarUtils:${grammarToolsVersion}")

    testImplementation(kotlin("test"))
}
