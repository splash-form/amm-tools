plugins {
    // Apply the shared build logic (JVM toolchain, common dependencies) from the
    // convention.build-convention plugin in buildSrc/src/main/kotlin/BuildConvention.kt.
    kotlin("jvm")
    id("convention.build-convention")
    id("kotlin-publish")

    // Apply Kotlin Serialization plugin from `gradle/libs.versions.toml`.
    // alias(libs.plugins.kotlinPluginSerialization)
}

dependencies {
    // Apply the kotlinx bundle of dependencies from the version catalog (`gradle/libs.versions.toml`).
    implementation(libs.bundles.kotlinxEcosystem)
    testImplementation(kotlin("test"))
}
