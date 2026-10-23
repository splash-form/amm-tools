import com.strumenta.antlrkotlin.gradle.AntlrKotlinTask
import org.gradle.api.tasks.PathSensitivity
import org.gradle.internal.extensions.core.extra
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    kotlin("jvm")
    id("antlr")
    id("com.strumenta.antlr-kotlin") version "1.0.8"
    id("convention.build-convention")
    id("kotlin-publish")
}

val antlrKotlinVersion = extra["antlrKotlinVersion"]
val antlrVersion = extra["antlrVersion"]

// Resolves .g4 source files from grammar-core and elParser for use by ANTLR -lib
val libGrammars by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes {
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named("antlr-grammar-source"))
    }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-cli:0.3.6")

    // grammar-core, elParser, and testFixtures come from the included grammar-tools build
    // (see settings.gradle.kts)
    libGrammars("org.splashform:grammar-core:0.2.2")
    libGrammars("org.splashform:elParser:0.2.2")

    implementation("org.splashform:elParser:0.2.2")
    // SyntaxReader/SyntaxUtils/CommonErrorListener now live in grammarUtils (moved from
    // elParser); elParser's own dependency on grammarUtils is `implementation`-scoped (not
    // exposed transitively), so this needs its own declaration here.
    implementation("org.splashform:grammarUtils:0.2.2")
    implementation(project(":ammModel"))
    implementation(project(":ammUtils"))

    // bmmModel/bmmParser come from the included bmm-tools build (see settings.gradle.kts).
    // bmmModel's BmmModelAccess is the real RM-model gate SharedArchetypeRmAccess delegates to;
    // bmmParser's BmmCompiler is test-only, to load a real reference model for tests to check against.
    implementation("org.splashform:bmmModel:0.4.5")
    testImplementation("org.splashform:bmmParser:0.4.5")

    antlr("org.antlr:antlr4:$antlrVersion")
    antlr("com.strumenta:antlr-kotlin-target:$antlrKotlinVersion")

    implementation("com.strumenta:antlr-kotlin-runtime:${antlrKotlinVersion}")
    testImplementation(kotlin("test"))
    testImplementation("org.splashform:testFixtures:0.2.2")
}

val syncLibGrammars by tasks.registering(Sync::class) {
    from(libGrammars)
    into(layout.buildDirectory.dir("antlr-lib"))
}

tasks {
    generateGrammarSource {
        // The default task is set up considering a Java source set,
        // which we might not have in a Kotlin project.
        // Using it is messier than simply registering a new task
        enabled = false
    }
}

val generateKotlinGrammarSource = tasks.register<AntlrKotlinTask>("generateKotlinGrammarSource") {
    dependsOn("cleanGenerateKotlinGrammarSource")
    dependsOn(syncLibGrammars)

    // dependsOn only orders execution; AntlrKotlinTask's own `arguments` (which carries the
    // -lib path) is a plain @Input string list, so without this explicit declaration Gradle's
    // up-to-date/build-cache check never notices when antlr-lib's *contents* (synced from the
    // grammar-tools included build) change, and can wrongly reuse a stale or incomplete cache
    // entry.
    inputs.dir(layout.buildDirectory.dir("antlr-lib"))
        .withPropertyName("antlrLibGrammars")
        .withPathSensitivity(PathSensitivity.RELATIVE)

    source = fileTree(layout.projectDirectory.dir("src/main/antlr")) {
        include("**/*.g4")
    }

    val pkgName = "org.splashform.ammParser.generated"
    packageName = pkgName

    val antlrLibDir = layout.buildDirectory.dir("antlr-lib").get().asFile
    arguments = listOf(
        "-Dlanguage=Kotlin",
        "-visitor",
        "-package", pkgName,
        "-encoding", "UTF-8",
        "-lib", antlrLibDir.absolutePath,
    )

    val outDir = "generatedSrc/${pkgName.replace(".", "/")}"
    outputDirectory = layout.buildDirectory.dir(outDir).get().asFile
}

tasks.withType<KotlinCompile> {
    dependsOn(generateKotlinGrammarSource)
}

tasks {
    findByName("compileTestKotlin")!!.dependsOn("generateTestGrammarSource")
}

kotlin {
    sourceSets {
        main {
            kotlin {
                srcDir(generateKotlinGrammarSource)
            }
        }
    }
}