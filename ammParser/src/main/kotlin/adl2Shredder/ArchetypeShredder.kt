package org.splashform.adl2Shredder

import org.splashform.adl14Coding.Adl14LineageResolver
import org.splashform.adl2Common.ArchetypeEnv
import org.antlr.v4.kotlinruntime.CharStreams
import org.splashform.grammarUtils.Logger
import java.io.File
import java.nio.file.Files

/**
 * Shreds a single ADL2 archetype or template source file into the multi-file shredded form,
 * under `<targetParentDir>/<hridRoot>/v<majorVersion>/` (see [ShreddedArchetypeWriter]).
 *
 * `authoredArchetype` and `template` (including its `template_overlay`s) are handled;
 * `operationalTemplate` (`.opt2`) source files aren't, so they're logged and skipped.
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

    /**
     * Shred [sourceFile] into [targetParentDir]. If the archetype is ADL 1.4-coded, its codes are
     * converted (see [adl14Coding.Adl14CodeConverter]) if [convertAdl14Codes], using [lineageResolver], if given,
     * to find the node ids of its specialisation parents; else it isn't shredded. Why a file is
     * skipped goes to [logger] (e.g. that of its library).
     */
    fun shred(sourceFile: File, targetParentDir: File, convertAdl14Codes: Boolean = false, lineageResolver: Adl14LineageResolver? = null, logger: Logger = Logger) {
        try {
            shredOrThrow(sourceFile, targetParentDir, convertAdl14Codes, lineageResolver, logger)
        } catch (e: Exception) {
            logger.warn { "skipping ${sourceFile.path}: ${e.message}" }
        }
    }

    private fun shredOrThrow(sourceFile: File, targetParentDir: File, convertAdl14Codes: Boolean, lineageResolver: Adl14LineageResolver?, logger: Logger) {
        val text = String(Files.readAllBytes(sourceFile.toPath()), Charsets.UTF_8).removePrefix("﻿")

        val reader = Adl2Shredder(false, false)
        val listener = Adl2ShredderListener(false, false, reader.errors, 0, convertAdl14Codes, lineageResolver)
        reader.read(CharStreams.fromString(text, sourceFile.path), ARTEFACT_TAG, 0, listener)

        val adlObject = reader.resultTree
        when {
            adlObject == null || adlObject.authoredArchetype() == null && adlObject.template() == null ->
                logger.warn { "skipping ${sourceFile.path}: not a supported artefact (bad header?)" }

            reader.errors.hasErrors() ->
                reader.errors.errors().forEach { err ->
                    logger.warn { "skipping ${sourceFile.path}: ${err.qualifiedMessage()}" }
                }

            !listener.result.isValid ->
                logger.warn { "skipping ${sourceFile.path}: could not determine a valid archetype id" }

            // a shredded archetype is only usable by the library if its RM is known
            !ArchetypeEnv.hasModelForArchetypeId(requireNotNull(listener.result.archetypeId)) ->
                logger.warn { "skipping ${sourceFile.path}: no reference model loaded for archetype id ${listener.result.archetypeId}" }

            // ditto for the overlays of a template
            listener.result.overlays.any { it -> !ArchetypeEnv.hasModelForArchetypeId(requireNotNull(it.archetypeId)) } ->
                logger.warn { "skipping ${sourceFile.path}: no reference model loaded for an overlay archetype id" }

            else -> ShreddedArchetypeWriter.write(listener.result, targetParentDir)
        }
    }
}
