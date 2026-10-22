plugins {
    kotlin("jvm")
    id("convention.build-convention")
    id("kotlin-publish")
}

dependencies {
    implementation(project(":ammUtils"))
    implementation("org.splashform:bmmModel:0.4.5")

    testImplementation(kotlin("test"))
}
