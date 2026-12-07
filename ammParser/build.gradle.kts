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
val bmmToolsVersion = extra["bmmToolsVersion"]
val grammarToolsVersion = extra["grammarToolsVersion"]
val rdf4jVersion = extra["rdf4jVersion"]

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

    // grammar-core and testFixtures come from the included grammar-tools build; elParser is
    // published from bmm-tools, via the included bmm-tools build (see settings.gradle.kts)
    libGrammars("org.splashform:grammar-core:$grammarToolsVersion")
    libGrammars("org.splashform:elParser:$bmmToolsVersion")

    implementation("org.splashform:elParser:$bmmToolsVersion")
    // SyntaxReader/SyntaxUtils/CommonErrorListener now live in grammarUtils (moved from
    // elParser); elParser's own dependency on grammarUtils is `implementation`-scoped (not
    // exposed transitively), so this needs its own declaration here.
    implementation("org.splashform:grammarUtils:$grammarToolsVersion")
    implementation(project(":ammModel"))
    implementation(project(":ammUtils"))

    // bmmModel/bmmParser come from the included bmm-tools build (see settings.gradle.kts).
    // bmmParser's BmmEnv holds the BMM repositories (reference models) the archetypes are checked
    // against.
    implementation("org.splashform:bmmModel:$bmmToolsVersion")
    implementation("org.splashform:bmmParser:$bmmToolsVersion")
    // bmmOntology: the IRI scheme of the IKM ontologies of the BMM models, also used for those of
    // archetype libraries (the RM types and attributes they refer to)
    implementation("org.splashform:bmmOntology:$bmmToolsVersion")
    // bmmEvaluator: the evaluation of the as_string functions of BMM classes, for the values of the
    // SPLASH web templates (swt)
    implementation("org.splashform:bmmEvaluator:$bmmToolsVersion")
    // Eclipse RDF4J: the RDF model and its RDF/XML writer, for the IKM ontologies of archetype libraries
    implementation("org.eclipse.rdf4j:rdf4j-model:$rdf4jVersion")
    implementation("org.eclipse.rdf4j:rdf4j-rio-api:$rdf4jVersion")
    implementation("org.eclipse.rdf4j:rdf4j-rio-rdfxml:$rdf4jVersion")

    antlr("org.antlr:antlr4:$antlrVersion")
    antlr("com.strumenta:antlr-kotlin-target:$antlrKotlinVersion")

    implementation("com.strumenta:antlr-kotlin-runtime:${antlrKotlinVersion}")
    testImplementation(kotlin("test"))
    testImplementation("org.splashform:testFixtures:$grammarToolsVersion")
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