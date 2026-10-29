package org.splashform.adl2Shredder

import archetypeLibrary.ArchetypeEnv
import org.antlr.v4.kotlinruntime.CharStreams
import org.splashform.grammarUtils.Logger
import java.io.File
import java.nio.file.Files

/**
 * Shreds a single ADL2 archetype source file into the multi-file shredded form, under
 * `<targetParentDir>/<hridRoot>/v<majorVersion>/`.
 *
 * Only `authoredArchetype` (a plain archetype) is handled — `template`/`templateOverlay`/
 * `operationalTemplate` aren't converted anywhere else in this toolchain yet either (see
 * [org.splashform.aom2.model.archetype.AmmDefinitions]'s class doc), so they're logged and
 * skipped here too, pending a later task.
 *
 * Per [RepositoryShredder]'s class doc, the shredded form is meant to become the normative source
 * form, so this is deliberately tolerant: any failure (a bad header or archetype id, an archetype
 * whose reference model isn't loaded, an unsupported artefact type, a malformed ODIN/cADL/EL
 * section, or an unexpected exception while writing) is logged and the
 * file is skipped entirely, rather than aborting the whole repository walk or leaving partial
 * output behind. Finer-grained per-section failure reporting (an `errors.json` alongside whatever
 * did shred cleanly) is a later refinement.
 */
object ArchetypeShredder {

    private const val ARTEFACT_TAG: String = "archetype"

    fun shred(sourceFile: File, targetParentDir: File) {
        try {
            shredOrThrow(sourceFile, targetParentDir)
        } catch (e: Exception) {
            Logger.warn { "skipping ${sourceFile.path}: ${e.message}" }
        }
    }

    private fun shredOrThrow(sourceFile: File, targetParentDir: File) {
        val text = String(Files.readAllBytes(sourceFile.toPath()), Charsets.UTF_8).removePrefix("﻿")

        val reader = Adl2Shredder(false, false)
        val listener = Adl2ShredderListener(false, false, reader.errors, 0)
        reader.read(CharStreams.fromString(text, sourceFile.path), ARTEFACT_TAG, 0, listener)

        val adlObject = reader.resultTree
        when {
            // TODO: expand to handle template, overlay, OPT
            adlObject?.authoredArchetype() == null ->
                Logger.warn { "skipping ${sourceFile.path}: not a supported archetype (bad header, or a template/overlay/operational template)" }

            reader.errors.hasErrors() ->
                reader.errors.errors().forEach { err ->
                    Logger.warn { "skipping ${sourceFile.path}: ${err.qualifiedMessage()}" }
                }

            !listener.result.isValid ->
                Logger.warn { "skipping ${sourceFile.path}: could not determine a valid archetype id" }

            // a shredded archetype is only usable by the library if its RM is known
            !ArchetypeEnv.hasModelForArchetypeId(requireNotNull(listener.result.archetypeId)) ->
                Logger.warn { "skipping ${sourceFile.path}: no reference model loaded for archetype id ${listener.result.archetypeId}" }

            else -> ShreddedArchetypeWriter.write(listener.result, targetParentDir)
        }
    }
}
