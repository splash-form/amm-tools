package buildsrc.convention

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.dependencies
import org.gradle.internal.extensions.core.extra

class BuildConvention : Plugin<Project> {
    override fun apply(target: Project) {

        val slf4jVersion = target.extra["slf4jVersion"]
        val reflectionsVersion = target.extra["reflectionsVersion"]
        val jUnitVersion = target.extra["jUnitVersion"]
        val commonsIoVersion = target.extra["commonsIoVersion"]
        val kotlinSerializationJsonVersion = target.extra["kotlinSerializationJsonVersion"]

        //val intelliJPlatformVersion = target.extra["intelliJPlatformVersion"]

        with (target) {
            group = "org.splashform"
            version = "0.3.4"

            pluginManager.apply("org.jetbrains.kotlin.plugin.serialization")

            dependencies {
                "implementation"("org.jetbrains.kotlin:kotlin-stdlib")
                "implementation"("org.jetbrains.kotlinx:kotlinx-serialization-json:$kotlinSerializationJsonVersion")

                "api"("org.slf4j:slf4j-api:$slf4jVersion")
                "implementation"("org.slf4j:slf4j-simple:$slf4jVersion")

                "implementation"("org.reflections:reflections:$reflectionsVersion")
                "implementation"("commons-io:commons-io:$commonsIoVersion")

                // Make the IntelliJ Platform Gradle Plugin available to convention plugins
                //implementation("org.jetbrains.intellij.platform:org.jetbrains.intellij.platform.gradle.plugin:2.5.0")

                "testImplementation"("org.junit.jupiter:junit-jupiter-api:${jUnitVersion}")
                "testImplementation"("org.junit.jupiter:junit-jupiter:${jUnitVersion}")
                "testRuntimeOnly"("org.junit.jupiter:junit-jupiter-engine:${jUnitVersion}")
            }
            val testTask = tasks.getByName("test") as Test
            testTask.useJUnitPlatform()
        }

        //target.dependencies.add("testImplementation", kotlin("test"))
        //target.kotlin.jvmToolchain(17)
    }
}