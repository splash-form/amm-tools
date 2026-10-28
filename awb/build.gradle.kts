import org.gradle.internal.extensions.core.extra

plugins {
    kotlin("jvm")
    id("convention.build-convention")
    id("kotlin-publish")
}

val bmmToolsVersion = extra["bmmToolsVersion"]
val grammarToolsVersion = extra["grammarToolsVersion"]

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-cli:0.3.6")

    implementation(project(":ammUtils"))
    implementation(project(":ammModel"))
    implementation(project(":ammParser"))

    implementation("org.splashform:bmmModel:$bmmToolsVersion")
    implementation("org.splashform:bmmParser:$bmmToolsVersion")
    testImplementation("org.splashform:bmmParser:$bmmToolsVersion")

    implementation("org.splashform:grammarUtils:$grammarToolsVersion")

    testImplementation(kotlin("test"))
    testImplementation("org.splashform:testFixtures:$grammarToolsVersion")
}
