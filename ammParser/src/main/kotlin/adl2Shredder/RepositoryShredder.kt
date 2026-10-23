package org.splashform.adl2Shredder

import archetypeLibrary.ArchetypeEnv
import org.antlr.v4.kotlinruntime.CharStreams
import org.splashform.archetypeLibrary.ArchetypeLibraryInterface
import org.splashform.archetypeLibrary.ArchetypeRepositoryInterface
import java.io.File
import java.nio.file.Files

object RepositoryShredder {

    /**
     * [repo] location of ADL2 source files, usually <repo-root>/adl2
     */
    fun shred(repo: ArchetypeRepositoryInterface) {
        var absSrcDir = File(repo.rootDir, "adl2")
        var absOutputDir = File(repo.rootDir, "adl2-shredded")

        // iterate on the whole file structure of the repo, reproduce the same structure in the shredded repo
        // and then shred the files from the source to the target location
        absSrcDir.walkTopDown().forEach { file ->


            // For each source archetype
            // create a reader - Adl2Shredder(false, false), and listener - Adl2ShredderListener(false, false, 0)
            // Boilerplate code something like:
//            val text = String(Files.readAllBytes(path), Charsets.UTF_8).removePrefix("﻿")
//            reader.read(CharStreams.fromString(text, path.toString()), artefactType, 0, listener)
//            // report results
//            if (reader.errors.hasErrors()) {
//                errorCount++
//                println("ERRORS: ----------------- ${path} ----------------")
//                println(reader.errors.errors()[0].qualifiedMessage()) // first error only
//                println()
//            }
//            if (reader.errors.hasWarnings()) {
//                println("WARNINGS:  ----------------- ${path} ----------------");
//                println(reader.errors.warnings()[0].qualifiedMessage()); // first error only
//                println();
//            }

        }
    }


}