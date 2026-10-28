import org.gradle.internal.extensions.core.extra

plugins {
    kotlin("jvm")
    id("convention.build-convention")
    id("kotlin-publish")
}

val bmmToolsVersion = extra["bmmToolsVersion"]

dependencies {
    implementation(project(":ammUtils"))
    implementation("org.splashform:bmmModel:$bmmToolsVersion")

    testImplementation(kotlin("test"))
}
