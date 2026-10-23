@file:JvmName("ArchetypeWorkbench")

package org.splashform.awb

import archetypeLibrary.ArchetypeEnv
import awb.AppShell

import kotlinx.cli.ArgParser
import kotlinx.cli.ArgType
import kotlinx.cli.default
import kotlinx.cli.required
import org.splashform.archetypeLibrary.ArchLibItem

object AwbAppSettings {
    // location of App config file
    var cfgFileDir: String = "./awb.cfg"
    var logging: String = "warn"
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
        fullName = "logging level: debug | trace | info | warn | error",
        shortName = "l",
        description = "Enable logging"
    ).default("warn")
    parser.parse(args)

    // set the global config
    AwbAppSettings.cfgFileDir = cfgFileDir
    AwbAppSettings.logging = logging
}

fun parseOrFail(args: Array<String>) {
    try {
        parseArgs(args)
    } catch (e: Exception) {
        val usage = "Usage:\n  $PROGRAM_NAME -c|--cfg <cfg file location> [--logging <debug | trace | info | warn | error>]"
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

    ArchetypeEnv.repositoryInterfaces.repositories.forEach { println(it.key) }

    ArchetypeEnv.libraries.libraries.forEach { (key, lib) ->
        println("\n\n================== library $key =================\n")
        lib.doAllSemantic(::printItem)
    }
}

private fun printItem(ali: ArchLibItem) {
    //if (ali.subtreeArtefactCount(listOf("archetype")) > 0)
        println("  ".repeat(ali.depth) + ali.qualifiedName)
}
