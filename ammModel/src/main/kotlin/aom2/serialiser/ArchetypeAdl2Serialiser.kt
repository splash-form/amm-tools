package org.splashform.aom2.serialiser

import org.splashform.aom2.common.Adl2SyntaxDefinitions
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_ADL_VERSION
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_ANNOTATIONS
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_ARCHETYPE
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_BUILD_UID
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_COMPONENT_TERMINOLOGIES
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_DEFINITION
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_DESCRIPTION
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_IS_CONTROLLED
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_IS_GENERATED
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_LANGUAGE
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_OPERATIONAL_TEMPLATE
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_RM_RELEASE
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_SPECIALIZE
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_TEMPLATE
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_TEMPLATE_OVERLAY
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_TERMINOLOGY
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_RM_OVERLAY
import org.splashform.aom2.common.Adl2SyntaxDefinitions.SYM_UID
import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.model.archetype.ArchetypedArtefact
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.archetype.OperationalTemplate
import org.splashform.aom2.model.archetype.Template
import org.splashform.aom2.model.archetype.TemplateOverlay
import org.splashform.aom2.serialiser.AnySerialiser.Companion.FMT_DOC_END
import org.splashform.aom2.serialiser.AnySerialiser.Companion.FMT_DOC_START
import org.splashform.aom2.serialiser.AnySerialiser.Companion.FMT_DOC_STYLES
import org.splashform.aom2.serialiser.AnySerialiser.Companion.FMT_END_BODY
import org.splashform.aom2.serialiser.AnySerialiser.Companion.FMT_NEWLINE
import org.splashform.aom2.serialiser.AnySerialiser.Companion.FMT_START_BODY
import org.splashform.aom2.serialiser.AnySerialiser.Companion.NATIVE_FORMAT_ITEMS
import org.splashform.aom2.serialiser.AnySerialiser.Companion.STYLE_IDENTIFIER
import org.splashform.aom2.serialiser.AnySerialiser.Companion.STYLE_KEYWORD
import org.splashform.aom2.visitor.CObjectVisitorIterator

/**
 * Serialiser of an archetype (any kind: authored archetype, template, template overlay or
 * operational template, in differential or flat form) to ADL2 syntax. Converted from the Eiffel
 * `ARCHETYPE_ADL_SERIALISER` (header and the putting together of the sections) and
 * `ADL_2_ENGINE.serialise_native` (generation of the sections): the definition is serialised by
 * [Cadl2SyntaxSerialiser], and the ODIN sections by [OdinSyntaxWriter].
 *
 * Not serialised yet: the rules section (not yet in the model, since rules are not converted).
 */
class ArchetypeAdl2Serialiser : AnySerialiser {

    override val symbols: Map<Int, String> = Adl2SyntaxDefinitions.ADL_SYMBOLS

    override val formatItems: Map<Int, String> = NATIVE_FORMAT_ITEMS

    /** Serialise [archetyped] to ADL2 text; [lang] is the language of any linguistic elements in the definition. */
    fun serialise(archetyped: Archetyped, lang: String = archetyped.defaultLanguage): String =
        serialiseArchetype(archetyped, lang, false)

    /**
     * Serialise [archetyped] to ADL2 text as a template overlay, i.e. with the `template_overlay`
     * keyword, no meta-data, and only the specialise statement, definition and terminology
     * sections, as in the source form of a template. Used for the flat forms of template overlays,
     * which are flat copies of their parents, and therefore authored archetypes; [lang] as for
     * [serialise].
     */
    fun serialiseAsOverlay(archetyped: Archetyped, lang: String = archetyped.defaultLanguage): String =
        serialiseArchetype(archetyped, lang, true)

    // ---------------- Implementation ----------------

    /** Serialise [archetyped] to ADL2 text, as a template overlay if [asOverlay]. */
    private fun serialiseArchetype(archetyped: Archetyped, lang: String, asOverlay: Boolean): String {
        val odinWriter = OdinSyntaxWriter()

        // serialise the languages and description
        var langSerialised = ""
        var descSerialised = ""
        if (archetyped is AuthoredArchetype && !asOverlay) {
            langSerialised = odinWriter.languageSection(archetyped.originalLanguage, archetyped.translations)
            descSerialised = odinWriter.descriptionSection(archetyped.description)
        } else if (archetyped is OperationalTemplate)
            // an OPT has no original language, translations or description: just its languages
            langSerialised = odinWriter.optLanguageSection(archetyped.languagesAvailable.sorted())

        // serialise the CADL2 part - just the definition
        val visitor = Cadl2SyntaxSerialiser(archetyped, lang)
        CObjectVisitorIterator(archetyped.definition, visitor).doAll()
        visitor.finalise()
        val defSerialised = visitor.result.toString()

        // rm_overlay
        val rmOverlaySerialised = archetyped.rmOverlay?.takeIf { it -> !it.isEmpty }?.let { it -> odinWriter.rmOverlaySection(it) } ?: ""

        // terminology
        val termSerialised = odinWriter.terminologySection(archetyped.terminology)

        // annotations
        val annotations = if (asOverlay) null else (archetyped as? ArchetypedArtefact)?.annotations
        val annSerialised = if (annotations != null && !annotations.isEmpty()) odinWriter.annotationsSection(annotations) else ""

        // OPT only: component_terminologies section
        val compTermsSerialised = if (archetyped is OperationalTemplate && archetyped.componentTerminologies.isNotEmpty())
            odinWriter.componentTerminologiesSection(archetyped.componentTerminologies)
        else
            ""

        // put it all together
        return serialiseFromParts(archetyped, asOverlay, langSerialised, descSerialised, defSerialised, rmOverlaySerialised, termSerialised, annSerialised, compTermsSerialised)
    }

    private fun serialiseFromParts(
        archetyped: Archetyped,
        asOverlay: Boolean,
        langSerialised: String,
        descSerialised: String,
        defSerialised: String,
        rmOverlaySerialised: String,
        termSerialised: String,
        annSerialised: String,
        compTermsSerialised: String
    ): String = buildString {
        append(formatItem(FMT_DOC_START))
        append(formatItem(FMT_DOC_STYLES))
        append(formatItem(FMT_START_BODY))

        append(archetypeIdSerialised(archetyped, asOverlay))

        // specialise statement
        archetyped.parentArchetypeId?.let { pid ->
            append(applyStyle(symbol(SYM_SPECIALIZE), STYLE_KEYWORD) + formatItem(FMT_NEWLINE))
            append(createIndent(1) + pid + formatItem(FMT_NEWLINE))
            append(formatItem(FMT_NEWLINE))
        }

        // language section
        if (langSerialised.isNotEmpty()) {
            append(applyStyle(symbol(SYM_LANGUAGE), STYLE_KEYWORD) + formatItem(FMT_NEWLINE))
            append(langSerialised)
        }

        // description section
        if (descSerialised.isNotEmpty()) {
            append(formatItem(FMT_NEWLINE) + applyStyle(symbol(SYM_DESCRIPTION), STYLE_KEYWORD) + formatItem(FMT_NEWLINE))
            append(descSerialised)
        }

        // definition section
        if (defSerialised.isNotEmpty()) {
            // the first section of an artefact with no language section follows the specialise statement directly
            if (langSerialised.isNotEmpty())
                append(formatItem(FMT_NEWLINE))
            append(applyStyle(symbol(SYM_DEFINITION), STYLE_KEYWORD) + formatItem(FMT_NEWLINE))
            append(defSerialised)
        }

        // rm_overlay section
        if (rmOverlaySerialised.isNotEmpty()) {
            append(formatItem(FMT_NEWLINE) + applyStyle(symbol(SYM_RM_OVERLAY), STYLE_KEYWORD) + formatItem(FMT_NEWLINE))
            append(rmOverlaySerialised)
        }

        // terminology section
        if (termSerialised.isNotEmpty()) {
            append(formatItem(FMT_NEWLINE) + applyStyle(symbol(SYM_TERMINOLOGY), STYLE_KEYWORD) + formatItem(FMT_NEWLINE))
            append(termSerialised)
        }

        // annotations section
        if (annSerialised.isNotEmpty()) {
            append(formatItem(FMT_NEWLINE) + applyStyle(symbol(SYM_ANNOTATIONS), STYLE_KEYWORD) + formatItem(FMT_NEWLINE))
            append(annSerialised)
        }

        // (operational templates) component terminologies
        if (compTermsSerialised.isNotEmpty()) {
            append(formatItem(FMT_NEWLINE) + applyStyle(symbol(SYM_COMPONENT_TERMINOLOGIES), STYLE_KEYWORD) + formatItem(FMT_NEWLINE))
            append(compTermsSerialised)
        }

        append(formatItem(FMT_END_BODY))
        append(formatItem(FMT_DOC_END))
    }

    /** Artefact type, top-level meta-data and archetype id, followed by a blank line. */
    private fun archetypeIdSerialised(archetyped: Archetyped, asOverlay: Boolean): String = buildString {
        val archKwStr = StringBuilder(symbol(if (asOverlay) SYM_TEMPLATE_OVERLAY else artefactTypeSymbol(archetyped)))

        if (archetyped is ArchetypedArtefact && !asOverlay) {
            // the authoring metadata, of an authored archetype (not of an OPT)
            val authored = archetyped as? AuthoredArchetype
            val otherMetadata = authored?.otherMetadata ?: emptyMap()
            val kwList = mutableListOf<String>()

            // adl_version
            kwList.add(symbol(SYM_ADL_VERSION) + "=" + if (archetyped.isDifferential) archetyped.adlVersion else Adl2SyntaxDefinitions.LATEST_ADL_VERSION)

            // rm_release
            kwList.add(symbol(SYM_RM_RELEASE) + "=" + archetyped.rmRelease)

            // is_controlled flag
            val controlledKey = symbol(SYM_IS_CONTROLLED)
            if (authored?.isControlled == true || otherMetadata[controlledKey] == "true")
                kwList.add(controlledKey)

            // is_generated flag
            val generatedKey = symbol(SYM_IS_GENERATED)
            if (archetyped.isGenerated || otherMetadata[generatedKey] == "true")
                kwList.add(generatedKey)

            // uid, build_uid
            archetyped.uid?.let { it -> kwList.add(symbol(SYM_UID) + "=" + it) }
            archetyped.buildUid?.let { it -> kwList.add(symbol(SYM_BUILD_UID) + "=" + it) }

            // other meta-data; flags (recorded with the value "true") are output as their key only
            otherMetadata.forEach { (key, value) ->
                if (key != controlledKey && key != generatedKey)
                    kwList.add(if (value == "true") key else "$key=$value")
            }

            archKwStr.append(" (").append(kwList.joinToString("; ")).append(')')
        }

        append(applyStyle(archKwStr.toString(), STYLE_KEYWORD) + formatItem(FMT_NEWLINE))
        append(createIndent(1) + applyStyle(archetyped.archetypeId.physicalId, STYLE_IDENTIFIER) + formatItem(FMT_NEWLINE))
        append(formatItem(FMT_NEWLINE))
    }

    /** Symbol for the artefact type keyword of [archetyped]. */
    private fun artefactTypeSymbol(archetyped: Archetyped): Int =
        when (archetyped) {
            is OperationalTemplate -> SYM_OPERATIONAL_TEMPLATE
            is Template -> SYM_TEMPLATE
            is TemplateOverlay -> SYM_TEMPLATE_OVERLAY
            else -> SYM_ARCHETYPE
        }
}
