package org.splashform.aom2.persistence

import org.splashform.aom2.model.archetype.RmOverlay
import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.model.archetype.Assertion
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.archetype.MultiplicityInterval
import org.splashform.aom2.model.archetype.OperationalTemplate
import org.splashform.aom2.model.archetype.Template
import org.splashform.aom2.model.archetype.TemplateOverlay
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CComplexObjectProxy
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.constraint.Cardinality
import org.splashform.aom2.model.constraint.ConstraintRef
import org.splashform.aom2.model.primitive.CBoolean
import org.splashform.aom2.model.primitive.CDate
import org.splashform.aom2.model.primitive.CDateTime
import org.splashform.aom2.model.primitive.CDuration
import org.splashform.aom2.model.primitive.CInteger
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.primitive.CReal
import org.splashform.aom2.model.primitive.CString
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.model.primitive.CTime
import org.splashform.aom2.model.primitive.ValueInterval
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.resource.ResourceAnnotations
import org.splashform.resource.ResourceDescription
import org.splashform.resource.TranslationDetails

/**
 * Conversion of AOM2 model objects to their DTOs ([AomDtos]): a plain recursive walk, copying
 * only primary state.
 */
object AomToDto {

    // ---------------- Archetypes ----------------

    /** The DTO of [archetyped]; plain [Archetyped]s (neither authored nor overlays) aren't supported. */
    fun archetype(archetyped: Archetyped): ArchetypeDto = when (archetyped) {
        is OperationalTemplate -> OperationalTemplateDto(
            archetypeId = archetyped.archetypeId.physicalId,
            parentArchetypeId = archetyped.parentArchetypeId,
            isGenerated = archetyped.isGenerated,
            adlVersion = archetyped.adlVersion,
            rmRelease = archetyped.rmRelease,
            uid = archetyped.uid,
            buildUid = archetyped.buildUid,
            definition = complexObject(archetyped.definition),
            rules = rules(archetyped.rules),
            rmOverlay = rmOverlay(archetyped.rmOverlay),
            terminology = terminology(archetyped.terminology, ofOpt = true),
            annotations = annotations(archetyped.annotations),
            componentTerminologies = archetyped.componentTerminologies.mapValues { (_, compTerminology) -> terminology(compTerminology, ofOpt = true) }
        )

        is Template -> TemplateDto(
            archetypeId = archetyped.archetypeId.physicalId,
            parentArchetypeId = archetyped.parentArchetypeId,
            isGenerated = archetyped.isGenerated,
            adlVersion = archetyped.adlVersion,
            rmRelease = archetyped.rmRelease,
            uid = archetyped.uid,
            buildUid = archetyped.buildUid,
            isControlled = archetyped.isControlled,
            otherMetadata = archetyped.otherMetadata.toMap(),
            description = description(archetyped.description),
            translations = translations(archetyped.translations),
            definition = complexObject(archetyped.definition),
            rules = rules(archetyped.rules),
            rmOverlay = rmOverlay(archetyped.rmOverlay),
            terminology = terminology(archetyped.terminology),
            annotations = annotations(archetyped.annotations),
            overlayIds = archetyped.overlays.toList()
        )

        is AuthoredArchetype -> AuthoredArchetypeDto(
            archetypeId = archetyped.archetypeId.physicalId,
            parentArchetypeId = archetyped.parentArchetypeId,
            isGenerated = archetyped.isGenerated,
            adlVersion = archetyped.adlVersion,
            rmRelease = archetyped.rmRelease,
            uid = archetyped.uid,
            buildUid = archetyped.buildUid,
            isControlled = archetyped.isControlled,
            otherMetadata = archetyped.otherMetadata.toMap(),
            description = description(archetyped.description),
            translations = translations(archetyped.translations),
            definition = complexObject(archetyped.definition),
            rules = rules(archetyped.rules),
            rmOverlay = rmOverlay(archetyped.rmOverlay),
            terminology = terminology(archetyped.terminology),
            annotations = annotations(archetyped.annotations)
        )

        is TemplateOverlay -> TemplateOverlayDto(
            archetypeId = archetyped.archetypeId.physicalId,
            parentArchetypeId = archetyped.parentArchetypeId,
            isGenerated = archetyped.isGenerated,
            definition = complexObject(archetyped.definition),
            rules = rules(archetyped.rules),
            rmOverlay = rmOverlay(archetyped.rmOverlay),
            terminology = terminology(archetyped.terminology)
        )

        else -> throw IllegalArgumentException("unsupported archetype class ${archetyped::class.simpleName} for ${archetyped.archetypeId.physicalId}")
    }

    private fun rules(rules: List<Assertion>?): List<AssertionDto>? = rules?.map { it -> assertion(it) }

    private fun assertion(assertion: Assertion): AssertionDto = AssertionDto(assertion.sourceText, assertion.tag)

    // ---------------- Resource ----------------

    private fun description(desc: ResourceDescription): ResourceDescriptionDto = ResourceDescriptionDto(
        originalLanguage = desc.originalLanguage,
        lifecycleState = desc.lifecycleState,
        originalAuthor = desc.originalAuthor.toMap(),
        originalNamespace = desc.originalNamespace.ifEmpty { null },
        originalPublisher = desc.originalPublisher.ifEmpty { null },
        otherContributors = desc.otherContributors.toList(),
        custodianNamespace = desc.custodianNamespace.ifEmpty { null },
        custodianOrganisation = desc.custodianOrganisation.ifEmpty { null },
        copyright = desc.copyright.ifEmpty { null },
        licence = desc.licence.ifEmpty { null },
        ipAcknowledgements = desc.ipAcknowledgements.toMap(),
        references = desc.references.toMap(),
        resourcePackageUri = desc.resourcePackageUri,
        conversionDetails = desc.conversionDetails.toMap(),
        otherDetails = desc.otherDetails.toMap(),
        details = desc.details.mapValues { (_, item) ->
            ResourceDescriptionItemDto(
                language = item.language,
                purpose = item.purpose,
                use = item.use.ifEmpty { null },
                misuse = item.misuse.ifEmpty { null },
                keywords = item.keywords.toList(),
                originalResourceUri = item.originalResourceUri.toMap(),
                otherDetails = item.otherDetails.toMap()
            )
        }
    )

    private fun translations(translations: Map<String, TranslationDetails>): Map<String, TranslationDetailsDto> =
        translations.mapValues { (_, trans) -> TranslationDetailsDto(trans.language, trans.author.toMap(), trans.accreditation, trans.otherDetails.toMap()) }

    private fun rmOverlay(rmOverlay: RmOverlay?): RmOverlayDto? =
        rmOverlay?.takeIf { it -> !it.isEmpty }?.let { it ->
            RmOverlayDto(it.rmVisibility.mapValues { (_, v) -> RmVisibilityDto(v.visibility?.keyword, v.alias) })
        }

    private fun annotations(annotations: ResourceAnnotations?): Map<String, Map<String, Map<String, String>>>? =
        annotations?.documentation?.mapValues { (_, pathTable) -> pathTable.mapValues { (_, items) -> items.toMap() } }

    // ---------------- Terminology ----------------

    /** The DTO of [terminology]; without its original language if [ofOpt] (that of an operational template, which has none). */
    fun terminology(terminology: ArchetypeTerminology, ofOpt: Boolean = false): TerminologyDto = TerminologyDto(
        originalLanguage = terminology.originalLanguage.takeUnless { ofOpt },
        conceptCode = terminology.conceptCode,
        termDefinitions = terminology.termDefinitions.mapValues { (_, terms) ->
            terms.mapValues { (_, term) -> ArchetypeTermDto(term.text, term.description, term.otherItems.toMap()) }
        },
        termBindings = terminology.termBindings.mapValues { (_, bindings) -> bindings.toMap() },
        valueSets = terminology.valueSets.mapValues { (_, vs) -> ValueSetDto(vs.id, vs.members.toList()) }
    )

    // ---------------- Constraint model ----------------

    fun complexObject(cco: CComplexObject): CComplexObjectDto = CComplexObjectDto(
        rmTypeName = cco.rmTypeName,
        nodeId = cco.nodeId,
        occurrences = multiplicity(cco.occurrences),
        siblingOrder = cco.siblingOrder?.let { it -> SiblingOrderDto(it.siblingNodeId, it.isBefore) },
        isDeprecated = cco.isDeprecated,
        attributes = cco.attributes.map { it -> attribute(it) },
        attributeTuples = tuples(cco),
        defaultObject = cco.defaultObject?.let { it -> complexObject(it) }
    )

    private fun attribute(ca: CAttribute): CAttributeDto = CAttributeDto(
        rmAttributeName = ca.rmAttributeName,
        isMultiple = ca.isMultiple,
        existence = multiplicity(ca.existence),
        cardinality = ca.cardinality?.let { it -> cardinality(it) },
        differentialPath = ca.differentialPath,
        constraintStatus = ca.constraintStatus?.keyword,
        children = ca.children.map { it -> cObject(it) }
    )

    private fun tuples(cco: CComplexObject): List<List<String>> =
        cco.attributeTuples.map { tuple -> tuple.members.map { it -> it.rmAttributeName } }

    private fun cObject(co: CObject): CObjectDto {
        val occ = multiplicity(co.occurrences)
        val sibOrder = co.siblingOrder?.let { it -> SiblingOrderDto(it.siblingNodeId, it.isBefore) }
        return when (co) {
            is CArchetypeRoot -> CArchetypeRootDto(
                co.rmTypeName, co.nodeId, occ, sibOrder, co.isDeprecated,
                co.attributes.map { it -> attribute(it) }, tuples(co), co.archetypeRef, co.defaultObject?.let { it -> complexObject(it) }
            )

            is CComplexObjectProxy -> CComplexObjectProxyDto(
                co.rmTypeName, co.nodeId, occ, sibOrder, co.isDeprecated,
                co.targetPath
            )

            is CComplexObject -> complexObject(co)

            is ArchetypeSlot -> ArchetypeSlotDto(
                co.rmTypeName, co.nodeId, occ, sibOrder, co.isDeprecated,
                co.includes.map { it -> assertion(it) }, co.excludes.map { it -> assertion(it) }, co.isClosed
            )

            is ConstraintRef -> ConstraintRefDto(
                co.rmTypeName, co.nodeId, occ, sibOrder, co.isDeprecated,
                co.target, co.externalReference?.let { it -> ExternalReferenceDto(it.value, it.syntax) }
            )

            is CPrimitiveObject -> primitiveObject(co, occ, sibOrder)

            else -> throw IllegalArgumentException("unsupported constraint class ${co::class.simpleName} at ${co.path}")
        }
    }

    private fun primitiveObject(
        cpo: CPrimitiveObject,
        occ: MultiplicityDto?,
        sibOrder: SiblingOrderDto?
    ): CPrimitiveObjectDto =
        when (cpo) {
            is CBoolean -> CBooleanDto(
                occ, sibOrder, cpo.isDeprecated,
                cpo.allowedValues.toList(), cpo.assumedValue, cpo.defaultValue
            )

            is CInteger -> CIntegerDto(
                occ, sibOrder, cpo.isDeprecated,
                cpo.intervals.map { it -> interval(it) { v -> v } }, cpo.assumedValue, cpo.defaultValue
            )

            is CReal -> CRealDto(
                occ, sibOrder, cpo.isDeprecated,
                cpo.intervals.map { it -> interval(it) { v -> v.toString() } }, cpo.assumedValue?.toString(), cpo.defaultValue?.toString()
            )

            is CString -> CStringDto(
                occ, sibOrder, cpo.isDeprecated,
                cpo.values.toList(), cpo.assumedValue, cpo.defaultValue
            )

            is CDate -> CDateDto(occ, sibOrder, cpo.isDeprecated, cpo.pattern, cpo.assumedValue, cpo.defaultValue)

            is CTime -> CTimeDto(occ, sibOrder, cpo.isDeprecated, cpo.pattern, cpo.assumedValue, cpo.defaultValue)

            is CDateTime -> CDateTimeDto(occ, sibOrder, cpo.isDeprecated, cpo.pattern, cpo.assumedValue, cpo.defaultValue)

            is CDuration -> CDurationDto(occ, sibOrder, cpo.isDeprecated, cpo.pattern, cpo.assumedValue, cpo.defaultValue)

            is CTerminologyCode -> CTerminologyCodeDto(
                occ, sibOrder, cpo.isDeprecated,
                cpo.constraint.ifEmpty { null }, cpo.constraintStatus?.name?.lowercase(), cpo.valueSetTerms.toList(), cpo.assumedValue, cpo.defaultValue
            )

            else -> throw IllegalArgumentException("unsupported primitive constraint class ${cpo::class.simpleName} at ${cpo.path}")
        }

    // ---------------- Values ----------------

    private fun multiplicity(mi: MultiplicityInterval?): MultiplicityDto? =
        mi?.let { it -> MultiplicityDto(it.lower, if (it.upperUnbounded) null else it.upper) }

    private fun cardinality(card: Cardinality): CardinalityDto =
        CardinalityDto(checkNotNull(multiplicity(card.interval)), card.isOrdered, card.isUnique)

    private fun <T : Comparable<T>, V> interval(ivl: ValueInterval<T>, conv: (T) -> V): IntervalDto<V> =
        IntervalDto(ivl.lower?.let { it -> conv(it) }, ivl.upper?.let { it -> conv(it) }, ivl.lowerIncluded, ivl.upperIncluded)
}
