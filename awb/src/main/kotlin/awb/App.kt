@file:JvmName("ArchetypeWorkbench")

package org.splashform.awb

import org.splashform.adl14Converter.Adl14RepositoryConverter
import org.splashform.adl2Common.ArchetypeEnv
import awb.AppShell

import kotlinx.cli.ArgParser
import kotlinx.cli.ArgType
import kotlinx.cli.default
import kotlinx.cli.required
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.ArchetypeLibraryCompiler
import org.splashform.archetypeCompiler.ExportFileType
import org.splashform.archetypeCompiler.ExportForm
import org.splashform.archetypeCompiler.ExportSyntax
import org.splashform.archetypeLibrary.ArchLibItem
import org.splashform.archetypeLibrary.ArchetypeLibraryInterface
import org.splashform.archetypeGraph.KgSourceForm
import org.splashform.archetypeLibrary.IdCoding
import org.splashform.grammarUtils.LogLevel
import org.splashform.grammarUtils.Logger
import org.splashform.grammarUtils.logger.CompilerOptions
import org.splashform.terminology.TerminologyEnv
import org.splashform.grammarUtils.config.SplashConfig
import org.splashform.bmmOntology.IkmIriScheme
import java.io.File

object AwbAppSettings {
    // the config file of the SPLASH tools (or a directory holding it); if not set, SplashConfig.DEFAULT_FILE
    var cfgFile: String? = null
    var logging: String = "warn"

    // if set, compile the current library: COMPILE_ALL, or a regex matching archetype ids
    var compile: String? = null

    // if set, generate outputs with ADL 2 coding even from ADL 1.4-coded libraries; also set by
    // AppConfig.EXPORT_ADL2_CODING
    var adl2Coding: Boolean = false

    // if set, the root URI of the organisation of the IKM ontologies; else AppConfig.KG_ORG_ROOT_URI,
    // else the default (IkmIriScheme.DEFAULT_ORG_ROOT)
    var orgRootUri: String? = null

    // if set, the root IRI of the tool and base ontologies (IKM, TIRS); else AppConfig.TIRS_IKM_ROOT_IRI,
    // else the default (IkmIriScheme.DEFAULT_TIRS_IKM_ROOT)
    var tirsIkmRootIri: String? = null

    // if set, the repository directory whose ADL 1.4 archetypes (adl14/) are converted to legacy ADL 2 (adl2/)
    var convertAdl14: String? = null

    const val COMPILE_ALL: String = "all"
}

private const val PROGRAM_NAME = "ArchetypeWorkbench"

fun parseArgs(args: Array<String>) {

    // A fresh parser per call: option delegates register on the parser instance,
    // so a module-level singleton would double-register when awb.parseArgs runs twice
    // in one process (e.g. an embedding host invoking awb.main() repeatedly).
    val parser = ArgParser(PROGRAM_NAME)

    val cfgFile by parser.option(
        type = ArgType.String,
        fullName = "cfg",
        shortName = "c",
        description = "config file of the SPLASH tools, or a directory holding ${SplashConfig.DEFAULT_FILE.name} (default ${SplashConfig.DEFAULT_FILE})"
    )

    val logging by parser.option(
        type = ArgType.String,
        fullName = "logging-level",
        shortName = "l",
        description = "General logging level: debug | trace | info | warn | error"
    ).default("warn")

    val compilerReporting by parser.option(
        type = ArgType.String,
        fullName = "compiler-reporting-level",
        shortName = "r",
        description = "Set compiler logging level: warn | error"
    ).default("warn")

    val compile by parser.option(
        type = ArgType.String,
        fullName = "compile",
        shortName = "k",
        description = "compile the current library: '${AwbAppSettings.COMPILE_ALL}', or a regex matching archetype ids"
    )

    val adl2Coding by parser.option(
        type = ArgType.Boolean,
        fullName = "adl2-coding",
        shortName = "a",
        description = "generate outputs with ADL 2 codes, even from ADL 1.4-coded libraries"
    ).default(false)

    val convertAdl14 by parser.option(
        type = ArgType.String,
        fullName = "convert-adl14",
        description = "convert the ADL 1.4 archetypes (adl14/) of the repository at this directory to legacy ADL 2 (adl2/), before any compile"
    )

    val orgRootUri by parser.option(
        type = ArgType.String,
        fullName = "org-root-uri",
        description = "root URI of the organisation of the IKM ontologies (default: the config file's ${SplashConfig.KG_ORG_ROOT_URI}, else ${IkmIriScheme.DEFAULT_ORG_ROOT})"
    )

    val tirsIkmRootIri by parser.option(
        type = ArgType.String,
        fullName = "tirs-ikm-root-iri",
        description = "root IRI of the tool and base ontologies, IKM and TIRS (default: the config file's ${SplashConfig.TIRS_IKM_ROOT_IRI}, else ${IkmIriScheme.DEFAULT_TIRS_IKM_ROOT})"
    )
    parser.parse(args)

    // set the global config
    AwbAppSettings.cfgFile = cfgFile
    AwbAppSettings.logging = logging
    AwbAppSettings.compile = compile
    AwbAppSettings.adl2Coding = adl2Coding
    AwbAppSettings.convertAdl14 = convertAdl14
    AwbAppSettings.orgRootUri = orgRootUri
    AwbAppSettings.tirsIkmRootIri = tirsIkmRootIri

    CompilerOptions.reportingLevel = LogLevel.entries.firstOrNull { it ->
        it.name.equals(compilerReporting, ignoreCase = true)
    } ?: LogLevel.WARN
}

fun parseOrFail(args: Array<String>) {
    try {
        parseArgs(args)
    } catch (e: Exception) {
        val usage = "Usage:\n  $PROGRAM_NAME [-c|--cfg <config file>] [--logging <debug | trace | info | warn | error>] " +
            "[-k|--compile <${AwbAppSettings.COMPILE_ALL} | archetype id regex>] [-a|--adl2-coding] [--convert-adl14 <repository directory>] " +
            "[--org-root-uri <uri>] [--tirs-ikm-root-iri <iri>]"
        System.err.println("Error: ${e.message}")
        System.err.println()
        System.err.println(usage)
        // Throw rather than exitProcess() so an embedding host (e.g. the IntelliJ
        // BMML plugin) can surface the failure instead of having its JVM killed.
        throw IllegalArgumentException("Invalid $PROGRAM_NAME arguments: ${e.message}", e)
    }
}

fun main(args: Array<String>) {
    parseOrFail(args)
    AppShell.initialise()

    AwbAppSettings.convertAdl14?.let { it -> convertAdl14(File(it)) }

    val compile = AwbAppSettings.compile
    if (compile != null) {
        compileLibraries(compile)
        generateLibraryOutputs()
    }
}

/**
 * Convert the ADL 1.4 archetypes of the repository at [repoDir] to legacy ADL 2 (Task16, see
 * [Adl14RepositoryConverter]), printing a summary (the full report is in the repository's
 * logs of the repository, one per conversion, replaced by each: [Adl14RepositoryConverter.ARCHETYPE_LOG_FILE],
 * [Adl14RepositoryConverter.OET_LOG_FILE]). If the repository is a library of the config, its
 * new legacy files are shredded, and the library rebuilt, for any compile that follows.
 */
private fun convertAdl14(repoDir: File) {
    val converter = Adl14RepositoryConverter(repoDir.absoluteFile, TerminologyEnv.availableAccess)
    require(converter.isValid) { "--convert-adl14: no ${Adl14RepositoryConverter.SOURCE_DIR}/ and ${Adl14RepositoryConverter.REPOSITORY_FILE} in $repoDir" }
    TerminologyEnv.repositoryProblems().forEach { it -> Logger.warn { it } }
    println("\n\n================== ADL 1.4 conversion of ${converter.repoDir} =================\n")
    val summary = converter.convert()
    println("  ${summary.statistics} -> ${Adl14RepositoryConverter.TARGET_DIR}")
    summary.failures.forEach { (file, messages) ->
        println("    $file")
        messages.forEach { it -> println("        $it") }
    }
    summary.reports.forEach { report -> println("  ${report.title} log: ${File(converter.repoDir, report.logFile)}") }

    val libraries = ArchetypeEnv.libraries
    if (libraries.hasPath(converter.repoDir.path)) {
        val libraryInterface = libraries.itemAtPath(converter.repoDir.path)
        libraryInterface.shred()
        libraryInterface.refreshLibrary()
    }
}

/**
 * An export generated after the compile, in [form] and [syntax], to the generated-files directory
 * of [syntax] (e.g. `gen/json`, in the directory of the form, e.g. `gen/json/flat`; see
 * [ArchetypeLibraryInterface.export]), without RM multiplicities. If [adl2CodingOnly], it always
 * has ADL 2 coding; otherwise the library's own coding, unless ADL 2 coding is forced
 * ([AwbAppSettings.adl2Coding]).
 */
private data class LibraryExport(
    val form: ExportForm,
    val syntax: ExportSyntax,
    val adl2CodingOnly: Boolean = false
)

private val LIBRARY_EXPORTS: List<LibraryExport> = listOf(
    // differential ADL2 (.adls), for round-trip checks: gen/adl2/diff
    LibraryExport(ExportForm.DIFFERENTIAL, ExportSyntax.ADL2),
    // differential JSON (.diff.json), e.g. for use as a persistent tool cache, which must match the
    // compiler's (ADL 2-coded) archetypes: gen/json/diff
    LibraryExport(ExportForm.DIFFERENTIAL, ExportSyntax.JSON, adl2CodingOnly = true),
    // flat JSON (.flat.json), for use in operational systems, with the OPTs (.opt.json): gen/json/flat, gen/json/opt
    LibraryExport(ExportForm.FLAT, ExportSyntax.JSON),
    // operational templates (.opt.adl) in ADL2: gen/adl2/opt
    LibraryExport(ExportForm.OPTS_ONLY, ExportSyntax.ADL2)
)

/**
 * For each library, after the compile: run the [LIBRARY_EXPORTS], then generate all the
 * reports and statistics into `reports/`, then the knowledge graph into `kg/`, from the form set
 * by [AppConfig.KG_FORM], and if [AppConfig.KG_IKM] (not by default), the IKM ontologies (with
 * their catalogue) into `kg/`, from the same form, under the organisation root URI of
 * [AwbAppSettings.orgRootUri], else [AppConfig.KG_ORG_ROOT_URI], else the default, and the TIRS/IKM
 * root IRI of [AwbAppSettings.tirsIkmRootIri], else [AppConfig.TIRS_IKM_ROOT_IRI], else the default, in the languages of [AppConfig.KG_IKM_LANGUAGES], with the definitions of OPTs if
 * [AppConfig.KG_IKM_OPT_DEFINITIONS], with the primitive object constraints if
 * [AppConfig.KG_IKM_PRIMITIVE_OBJECTS]. Each export and report step only compiles archetypes not
 * already compiled.
 */
private fun generateLibraryOutputs() {
    val adl2Coding = AwbAppSettings.adl2Coding || AppConfig.getBooleanOrDefault(AppConfig.EXPORT_ADL2_CODING, false)
    val kgForm = kgSourceForm()
    val isIkm = AppConfig.getBooleanOrDefault(AppConfig.KG_IKM, false)
    val ikmLanguages = AppConfig.getStringListOrDefault(AppConfig.KG_IKM_LANGUAGES, emptyList())
    val ikmOptDefinitions = AppConfig.getBooleanOrDefault(AppConfig.KG_IKM_OPT_DEFINITIONS, false)
    val ikmPrimitiveObjects = AppConfig.getBooleanOrDefault(AppConfig.KG_IKM_PRIMITIVE_OBJECTS, false)
    val ikmScheme = IkmIriScheme.forRoots(
        AwbAppSettings.orgRootUri ?: AppConfig.getStringOrDefault(AppConfig.KG_ORG_ROOT_URI, ""),
        AwbAppSettings.tirsIkmRootIri ?: AppConfig.getStringOrDefault(AppConfig.TIRS_IKM_ROOT_IRI, ""))
    ArchetypeEnv.libraries.forEach { library ->
        println("\n\n================== library ${library.key} (${library.rootPath}) =================\n")
        LIBRARY_EXPORTS.forEach { (form, syntax, adl2CodingOnly) ->
            val idCoding = if (adl2Coding || adl2CodingOnly) IdCoding.ADL2 else null
            val summary = library.export(form, syntax, includeRm = false, idCoding = idCoding)
            println("  export %-12s %-4s -> %-27s files: %5d  invalid skipped: %5d  failed: %5d".format(
                form, syntax, exportDirNames(form, syntax), summary.filesWritten, summary.invalidSkipped, summary.failed))
        }
        val reportSummary = library.report()
        println("  reports -> %-44s files: %5d  archetypes: %5d  failed: %5d".format(
            ArchetypeLibraryInterface.REPORTS_DIR, reportSummary.filesWritten, reportSummary.archetypesProcessed, reportSummary.failed))
        val kgSummary = library.exportKnowledgeGraph(kgForm)
        println("  knowledge graph (%-12s) -> %-21s files: %5d  archetypes: %5d  failed: %5d".format(
            kgForm, ArchetypeLibraryInterface.KG_DIR, kgSummary.filesWritten, kgSummary.archetypesProcessed, kgSummary.failed))
        if (isIkm) {
            val ikmSummary = library.exportIkm(kgForm, optDefinitions = ikmOptDefinitions, languages = ikmLanguages, scheme = ikmScheme,
                primitiveObjects = ikmPrimitiveObjects)
            println("  IKM ontologies   (%-12s) -> %-21s files: %5d  archetypes: %5d  failed: %5d".format(
                ikmLanguages.ifEmpty { listOf("original") }.joinToString(","), ArchetypeLibraryInterface.KG_DIR, ikmSummary.filesWritten, ikmSummary.archetypesProcessed, ikmSummary.failed))
        }
    }
}

/** The directories of the forms an export in [form] and [syntax] writes to, e.g. `gen/json/flat, gen/json/opt`. */
private fun exportDirNames(form: ExportForm, syntax: ExportSyntax): String =
    ExportFileType.ofExport(form, syntax, includeRm = false).joinToString(", ") { it ->
        "${ArchetypeLibraryInterface.generatedDirName(syntax)}/${it.kind.dirName}"
    }

/** The knowledge graph source form set by [AppConfig.KG_FORM]; differential if not set or not valid. */
private fun kgSourceForm(): KgSourceForm {
    val value = AppConfig.getStringOrDefault(AppConfig.KG_FORM, KgSourceForm.DIFFERENTIAL.name)
    return KgSourceForm.entries.firstOrNull { it -> it.name.equals(value, ignoreCase = true) } ?: KgSourceForm.DIFFERENTIAL.also { _ ->
        Logger.warn { "invalid ${AppConfig.KG_FORM} '$value'; using ${KgSourceForm.DIFFERENTIAL}" }
    }
}

/**
 * Compile the current library, as a future GUI would on user request: all archetypes if
 * [archetypeIdPattern] is [AwbAppSettings.COMPILE_ALL], else those whose ids match it (with their
 * lineages and suppliers). Each archetype's errors are logged as it is compiled.
 */
private fun compileLibraries(archetypeIdPattern: String) {
    val compiler = ArchetypeLibraryCompiler()
    compiler.setConsoleUpdateAgent { msg -> Logger.debug { msg } }

    ArchetypeEnv.libraries.keys.forEach { key ->
        // useLibrary(key, true) replaces the library object in the index, so get it only afterwards
        ArchetypeEnv.libraries.useLibrary(key, false)
        val lib = ArchetypeEnv.libraries.currentLibrary

        println("\n\n================== library $key =================\n")
        lib.doAllSemantic(::printItem)

        compiler.setupBuild(ArchetypeCompilerBuildArgs(lib, fromScratch = true))
        if (archetypeIdPattern.equals(AwbAppSettings.COMPILE_ALL, ignoreCase = true))
            compiler.buildAll()
        else {
            compiler.buildMatchingArtefacts(archetypeIdPattern)
            // a targeted build doesn't go through buildAll, so return the compiler to its initial state here
            compiler.finaliseBuild()
        }

        val stateCounts = sortedMapOf<String, Int>()
        lib.doAllArchetypes { ara ->
            stateCounts.merge(ara.compilationState.displayName, 1, Int::plus)
        }

        println("\n---------- compilation summary: $key ----------")
        stateCounts.forEach { (state, count) -> println("  %-22s %5d".format(state, count)) }
    }
}

private fun printItem(ali: ArchLibItem) {
    //if (ali.subtreeArtefactCount(listOf("archetype")) > 0)
        println("  ".repeat(ali.depth) + ali.qualifiedName)
}
