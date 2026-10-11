plugins {
    kotlin("jvm")
    id("convention.build-convention")
    id("kotlin-publish")
}

dependencies {
    implementation(project(":ammUtils"))

    // bmmModel/bmmParser come from the included bmm-tools build (see settings.gradle.kts).
    // bmmModel's BmmModelAccess is the real RM-model gate SharedArchetypeRmAccess delegates to;
    // bmmParser's BmmCompiler is test-only, to load a real reference model for tests to check against.
    implementation("org.splashform:bmmModel:0.4.4")
    testImplementation("org.splashform:bmmParser:0.4.4")

    testImplementation(kotlin("test"))
}
