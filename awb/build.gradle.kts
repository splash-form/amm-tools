plugins {
    kotlin("jvm")
    id("convention.build-convention")
    id("kotlin-publish")
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-cli:0.3.6")

    implementation(project(":ammUtils"))
    implementation(project(":ammModel"))
    implementation(project(":ammParser"))

    implementation("org.splashform:bmmModel:0.4.5")
    implementation("org.splashform:bmmParser:0.4.5")
    testImplementation("org.splashform:bmmParser:0.4.5")

    implementation("org.splashform:grammarUtils:0.2.2")

    testImplementation(kotlin("test"))
    testImplementation("org.splashform:testFixtures:0.2.2")
}
