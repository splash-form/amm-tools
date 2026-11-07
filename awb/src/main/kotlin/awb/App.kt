@file:JvmName("ArchetypeWorkbench")

package org.splashform.awb

import org.splashform.adl2Common.ArchetypeEnv
import awb.AppShell

import kotlinx.cli.ArgParser
import kotlinx.cli.ArgType
import kotlinx.cli.default
import kotlinx.cli.required
import org.splashform.archetypeCompiler.ArchetypeCompilerBuildArgs
import org.splashform.archetypeCompiler.ExportForm
import org.splashform.archetypeCompiler.ExportSyntax
import org.splashform.archetypeLibrary.ArchLibItem
import org.splashform.archetypeRepository.ArchetypeRepositoryInterface
import org.splashform.grammarUtils.LogLevel
import org.splashform.grammarUtils.Logger
import org.splashform.grammarUtils.logger.CompilerOptions

object AwbAppSettings {
    // location of App config file
    var cfgFileDir: String = "./awb.cfg"
    var logging: String = "warn"

    // if set, compile the current library: COMPILE_ALL, or a regex matching archetype ids
    var compile: String? = null

    const val COMPILE_ALL: String = "all"
}

private const val PROGRAM_NAME = "ArchetypeWorkbench"

fun parseArgs(args: Array<String>) {

    // A fresh parser per call: option delegates register on the parser instance,
    // so a module-level singleton would double-register when awb.parseArgs runs twice
    // in one process (e.g. an embedding host invoking awb.main() repeatedly).
    val parser = ArgParser(PROGRAM_NAME)

    val cfgFileDir by parser.option(
        type = ArgType.String,
        fullName = "cfg",
        shortName = "c",
        description = "location of awb.cfg file"
    ).required()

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
    parser.parse(args)

    // set the global config
    AwbAppSettings.cfgFileDir = cfgFileDir
    AwbAppSettings.logging = logging
    AwbAppSettings.compile = compile

    CompilerOptions.reportingLevel = LogLevel.entries.firstOrNull { it ->
        it.name.equals(compilerReporting, ignoreCase = true)
    } ?: LogLevel.WARN
}

fun parseOrFail(args: Array<String>) {
    try {
        parseArgs(args)
    } catch (e: Exception) {
        val usage = "Usage:\n  $PROGRAM_NAME -c|--cfg <cfg file location> [--logging <debug | trace | info | warn | error>] " +
            "[-k|--compile <${AwbAppSettings.COMPILE_ALL} | archetype id regex>]"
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

    val compile = AwbAppSettings.compile
    if (compile != null) {
        compileLibraries(compile)
        generateRepositoryOutputs()
    }
}

/**
 * Exports, in the [ExportForm], [ExportSyntax] and output directory (under the repository root)
 * of each, generated after the compile. None include RM multiplicities.
 */
private val REPOSITORY_EXPORTS: List<Triple<ExportForm, ExportSyntax, String>> = listOf(
    // differential ADL2 (.adls), for round-trip checks
    Triple(ExportForm.DIFFERENTIAL, ExportSyntax.ADL2, ArchetypeRepositoryInterface.GENERATED_DIFF_FILES_DIR),
    // differential JSON, e.g. for use as a persistent tool cache
    Triple(ExportForm.DIFFERENTIAL, ExportSyntax.JSON, ArchetypeRepositoryInterface.GENERATED_DIFF_JSON_FILES_DIR),
    // flat JSON, for use in operational systems
    Triple(ExportForm.FLAT, ExportSyntax.JSON, ArchetypeRepositoryInterface.GENERATED_FLAT_JSON_FILES_DIR),
    // operational templates only, in both syntaxes
    Triple(ExportForm.OPTS_ONLY, ExportSyntax.ADL2, ArchetypeRepositoryInterface.GENERATED_OPT_FILES_DIR),
    Triple(ExportForm.OPTS_ONLY, ExportSyntax.JSON, ArchetypeRepositoryInterface.GENERATED_OPT_JSON_FILES_DIR)
)

/**
 * For each repository, after the compile: run the [REPOSITORY_EXPORTS], then generate all the
 * reports and statistics into `reports/`. Each export and report step only compiles archetypes
 * not already compiled.
 */
private fun generateRepositoryOutputs() {
    ArchetypeEnv.repositoryInterfaces.forEach { repo ->
        println("\n\n================== repository ${repo.rootPath} =================\n")
        REPOSITORY_EXPORTS.forEach { (form, syntax, dirName) ->
            val summary = repo.export(form, syntax, includeRm = false, outputDirName = dirName)
            println("  export %-12s %-4s -> %-14s files: %5d  invalid skipped: %5d  failed: %5d".format(
                form, syntax, dirName, summary.filesWritten, summary.invalidSkipped, summary.failed))
        }
        val reportSummary = repo.report()
        println("  reports -> %-29s files: %5d  archetypes: %5d  failed: %5d".format(
            ArchetypeRepositoryInterface.REPORTS_DIR, reportSummary.filesWritten, reportSummary.archetypesProcessed, reportSummary.failed))
    }
}

/**
 * Compile the current library, as a future GUI would on user request: all archetypes if
 * [archetypeIdPattern] is [AwbAppSettings.COMPILE_ALL], else those whose ids match it (with their
 * lineages and suppliers). Each archetype's errors are logged as it is compiled.
 */
private fun compileLibraries(archetypeIdPattern: String) {
    val compiler = ArchetypeEnv.archetypeLibraryCompiler
    compiler.setConsoleUpdateAgent { msg -> Logger.debug { msg } }

    ArchetypeEnv.librariesGlobalIndex.libraries.keys.toList().forEach { key ->
        // useLibrary(key, true) replaces the library object in the index, so get it only afterwards
        ArchetypeEnv.librariesGlobalIndex.useLibrary(key, false)
        val lib = ArchetypeEnv.librariesGlobalIndex.currentLibrary

        println("\n\n================== library $key =================\n")
        lib.doAllSemantic(::printItem)

        compiler.setupBuild(ArchetypeCompilerBuildArgs(fromScratch = true))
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

        println("\n---------- compilation summary: $lib ----------")
        stateCounts.forEach { (state, count) -> println("  %-22s %5d".format(state, count)) }
    }
}

private fun printItem(ali: ArchLibItem) {
    //if (ali.subtreeArtefactCount(listOf("archetype")) > 0)
        println("  ".repeat(ali.depth) + ali.qualifiedName)
}
