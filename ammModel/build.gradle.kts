plugins {
    kotlin("jvm")
    id("convention.build-convention")
    id("kotlin-publish")
}

dependencies {
    implementation(project(":ammUtils"))

    testImplementation(kotlin("test"))
}
