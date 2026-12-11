package org.splashform.aom2.persistence

import org.splashform.aom2.model.archetype.RmOverlay
import org.splashform.aom2.model.archetype.RmVisibility
import org.splashform.aom2.model.archetype.VisibilityType
import org.splashform.aom2.model.archetype.Archetyped
import org.splashform.aom2.model.archetype.ArchetypedArtefact
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.aom2.model.archetype.Assertion
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.archetype.MultiplicityInterval
import org.splashform.aom2.model.archetype.OperationalTemplate
import org.splashform.aom2.model.archetype.Template
import org.splashform.aom2.model.archetype.TemplateOverlay
import org.splashform.aom2.model.constraint.ArchetypeSlot
import org.splashform.aom2.model.constraint.CArchetypeRoot
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CAttributeTuple
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CComplexObjectProxy
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.constraint.Cardinality
import org.splashform.aom2.model.constraint.ConstraintRef
import org.splashform.aom2.model.constraint.SiblingOrder
import org.splashform.aom2.model.primitive.CBoolean
import org.splashform.aom2.model.primitive.CDate
import org.splashform.aom2.model.primitive.CDateTime
import org.splashform.aom2.model.primitive.CDuration
import org.splashform.aom2.model.primitive.CInteger
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.primitive.CReal
import org.splashform.aom2.model.primitive.CString
import org.splashform.aom2.model.primitive.CTemporal
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.model.primitive.CTime
import org.splashform.aom2.model.primitive.ConstraintStatus
import org.splashform.aom2.model.primitive.ValueInterval
import org.splashform.aom2.model.terminology.ArchetypeTerm
import org.splashform.aom2.model.terminology.ArchetypeTerminology
import org.splashform.aom2.model.terminology.ValueSet
import org.splashform.resource.ResourceAnnotations
import org.splashform.resource.ResourceDescription
import org.splashform.resource.ResourceDescriptionItem
import org.splashform.resource.TranslationDetails
import java.math.BigDecimal

/**
 * Conversion of DTOs ([AomDtos]) to AOM2 model objects, using only the normal construction API
 * (constructors, factories, `putAttribute`, `putChild`, `putMember` etc.), in the same way as
 * the `deepCopy` functions of the model, so that all derived structures (object-graph
 * representation, paths, parent links) are built in the normal way.
 */
object DtoToAom {

    // ---------------- Archetypes ----------------

    /**
     * The archetype of [dto], in differential form if [isDifferential], else in flat form; it
     * is marked as valid, since only valid archetypes are serialised.
     */
    fun archetype(dto: ArchetypeDto, isDifferential: Boolean): Archetyped {
        val archetypeId = ArchetypeHrid.makeFromString(dto.archetypeId)
        val definition = complexObject(dto.definition)
        val terminology = terminology(dto.terminology)
        val rules = dto.rules?.map { it -> assertion(it) }
        val result: Archetyped = when (dto) {
            is AuthoredArchetypeDto ->
                AuthoredArchetype.make(dto.adlVersion, dto.rmRelease, archetypeId,
                    dto.uid, dto.buildUid, description(dto.description),
                    definition, terminology
                ).also { it -> setAuthoredParts(it, dto) }

            is TemplateDto ->
                Template.make(dto.adlVersion, dto.rmRelease, archetypeId, dto.uid,
                    dto.buildUid, description(dto.description), definition, terminology
                ).also { it ->
                        setAuthoredParts(it, dto)
                        it.setOverlays(dto.overlayIds)
                    }

            is OperationalTemplateDto ->
                OperationalTemplate.make(dto.adlVersion, dto.rmRelease, archetypeId,
                    dto.uid, dto.buildUid, definition, terminology
                ).also { opt ->
                        setArtefactParts(opt, dto)
                        dto.componentTerminologies.forEach { (archId, termDto) ->
                            opt.componentTerminologies[archId] = terminology(termDto).also { it -> it.isDifferential = false }
                        }
                    }

            is TemplateOverlayDto ->
                TemplateOverlay.makeAll(archetypeId, dto.parentArchetypeId, definition, rules, terminology)
        }
        result.parentArchetypeId = dto.parentArchetypeId
        result.rules = rules?.toMutableList()
        result.rmOverlay = dto.rmOverlay?.let { it ->
            RmOverlay().also { overlay ->
                it.rmVisibility.forEach { (path, v) ->
                    overlay.rmVisibility[path] = RmVisibility(v.visibility?.let { vis -> VisibilityType.fromKeyword(vis) }, v.alias)
                }
            }
        }
        if (isDifferential)
            result.setDifferential()
        else
            result.setFlat()

        result.isGenerated = dto.isGenerated
        result.isValid = true
        return result
    }

    /** Set the parts of [artefact] other than those given to its `make` function, from [dto]: its annotations. */
    private fun setArtefactParts(artefact: ArchetypedArtefact, dto: ArtefactParts) {
        artefact.annotations = dto.annotations?.let { it -> annotations(it) }
    }

    /** As for [setArtefactParts], and the authoring parts of [archetype]. */
    private fun setAuthoredParts(archetype: AuthoredArchetype, dto: AuthoredArchetypeParts) {
        setArtefactParts(archetype, dto)
        archetype.isControlled = dto.isControlled
        archetype.setOtherMetadata(dto.otherMetadata)
        dto.translations.forEach { (lang, trans) -> archetype.translations[lang] = translationDetails(trans) }
    }

    private fun assertion(dto: AssertionDto): Assertion = Assertion(dto.sourceText, dto.tag)

    // ---------------- Resource ----------------

    private fun description(dto: ResourceDescriptionDto): ResourceDescription =
        ResourceDescription(originalLanguage = dto.originalLanguage).also { desc ->
            desc.originalAuthor.clear()
            desc.originalAuthor.putAll(dto.originalAuthor)
            desc.setLifecycleState(dto.lifecycleState)
            dto.originalNamespace?.let { it -> desc.setOriginalNamespace(it) }
            dto.originalPublisher?.let { it -> desc.setOriginalPublisher(it) }
            desc.otherContributors.addAll(dto.otherContributors)
            dto.custodianNamespace?.let { it -> desc.setCustodianNamespace(it) }
            dto.custodianOrganisation?.let { it -> desc.setCustodianOrganisation(it) }
            dto.copyright?.let { it -> desc.setCopyright(it) }
            dto.licence?.let { it -> desc.setLicence(it) }
            desc.ipAcknowledgements.putAll(dto.ipAcknowledgements)
            desc.references.putAll(dto.references)
            dto.resourcePackageUri?.let { it -> desc.setResourcePackageUri(it) }
            desc.conversionDetails.putAll(dto.conversionDetails)
            desc.otherDetails.putAll(dto.otherDetails)
            dto.details.forEach { (lang, itemDto) -> desc.details[lang] = descriptionItem(itemDto) }
        }

    private fun descriptionItem(dto: ResourceDescriptionItemDto): ResourceDescriptionItem =
        ResourceDescriptionItem(dto.language, dto.purpose).also { item ->
            dto.use?.let { it -> item.setUse(it) }
            dto.misuse?.let { it -> item.setMisuse(it) }
            item.keywords.addAll(dto.keywords)
            item.originalResourceUri.putAll(dto.originalResourceUri)
            item.otherDetails.putAll(dto.otherDetails)
        }

    private fun translationDetails(dto: TranslationDetailsDto): TranslationDetails =
        TranslationDetails(dto.language).also { trans ->
            trans.author.putAll(dto.author)
            dto.accreditation?.let { it -> trans.setAccreditation(it) }
            trans.otherDetails.putAll(dto.otherDetails)
        }

    private fun annotations(documentation: Map<String, Map<String, Map<String, String>>>): ResourceAnnotations =
        ResourceAnnotations().also { annots ->
            documentation.forEach { (lang, pathTable) -> annots.addAnnotationTable(pathTable, lang) }
        }

    // ---------------- Terminology ----------------

    /** The terminology of [dto], in differential form; flat-form setting is done by the owning archetype. */
    /**
     * The terminology of [dto]; one with no original language (of an operational template) is
     * given the OPT's default language of its languages, as the language its terms default to.
     */
    fun terminology(dto: TerminologyDto): ArchetypeTerminology =
        ArchetypeTerminology.makeDifferential(
            dto.originalLanguage ?: OperationalTemplate.defaultLanguageOf(dto.termDefinitions.keys) ?: Archetyped.DEFAULT_LANGUAGE,
            dto.conceptCode
        ).also { terminology ->
            dto.termDefinitions.forEach { (lang, terms) ->
                terminology.termDefinitions[lang] = terms.mapValuesTo(linkedMapOf()) { (code, term) -> ArchetypeTerm.makeAll(code, term.text, term.description, term.otherItems) }
            }
            dto.termBindings.forEach { (terminologyId, bindings) -> terminology.termBindings[terminologyId] = LinkedHashMap(bindings) }
            dto.valueSets.forEach { (code, vs) -> terminology.valueSets[code] = ValueSet(vs.id, vs.members) }
        }

    // ---------------- Constraint model ----------------

    fun complexObject(dto: CComplexObjectDto): CComplexObject =
        CComplexObject(dto.rmTypeName, dto.nodeId).also { cco ->
            setObjectParts(cco, dto)
            putAttributes(cco, dto.attributes, dto.attributeTuples)
            cco.defaultObject = dto.defaultObject?.let { it -> complexObject(it) }
        }

    private fun putAttributes(cco: CComplexObject, attributes: List<CAttributeDto>, tuples: List<List<String>>) {
        attributes.forEach { it -> cco.putAttribute(attribute(it)) }
        tuples.forEach { attrNames ->
            cco.putAttributeTuple(CAttributeTuple().also { tuple ->
                attrNames.forEach { it -> tuple.putMember(cco.attributeWithName(it)) }
                tuple.rebuild()
            })
        }
    }

    private fun attribute(dto: CAttributeDto): CAttribute =
        CAttribute(dto.rmAttributeName, dto.isMultiple, multiplicity(dto.existence), dto.cardinality?.let { it -> cardinality(it) }).also { ca ->
            dto.differentialPath?.let { it -> ca.setDifferentialPath(it) }
            ca.constraintStatus = dto.constraintStatus?.let { it -> ConstraintStatus.fromKeyword(it) }
            dto.children.forEach { it -> ca.putChild(cObject(it)) }
        }

    private fun cObject(dto: CObjectDto): CObject = when (dto) {
        is CComplexObjectDto -> complexObject(dto)

        is CArchetypeRootDto ->
            CArchetypeRoot(dto.rmTypeName, dto.nodeId, dto.archetypeRef).also { car ->
                setObjectParts(car, dto)
                putAttributes(car, dto.attributes, dto.attributeTuples)
                car.defaultObject = dto.defaultObject?.let { it -> complexObject(it) }
            }

        is CComplexObjectProxyDto ->
            CComplexObjectProxy(dto.rmTypeName, dto.nodeId, dto.targetPath).also { it -> setObjectParts(it, dto) }

        is ArchetypeSlotDto ->
            ArchetypeSlot(dto.rmTypeName, dto.nodeId).also { slot ->
                setObjectParts(slot, dto)
                slot.setIncludes(dto.includes.map { it -> assertion(it) })
                slot.setExcludes(dto.excludes.map { it -> assertion(it) })
                slot.isClosed = dto.isClosed
            }

        is ConstraintRefDto ->
            ConstraintRef(dto.target).also { cr ->
                dto.rmTypeName?.let { it -> cr.rmTypeName = it }
                setObjectParts(cr, dto)
                dto.externalReference?.let { it -> cr.setExternalReferenceFromString(it.value, it.syntax) }
            }

        is CPrimitiveObjectDto -> primitiveObject(dto).also { it -> setObjectParts(it, dto) }
    }

    private fun primitiveObject(dto: CPrimitiveObjectDto): CPrimitiveObject =
        when (dto) {
            is CBooleanDto ->
                CBoolean().also { cb ->
                    cb.allowedValues.addAll(dto.constraint)
                    dto.assumedValue?.let { it -> cb.setAssumedValue(it) }
                    cb.setDefaultValue(dto.defaultValue)
                }

            is CIntegerDto ->
                CInteger().also { ci ->
                    dto.constraint.forEach { it -> ci.addInterval(interval(it) { v -> v }) }
                    dto.assumedValue?.let { it -> ci.setAssumedValue(it) }
                    ci.setDefaultValue(dto.defaultValue)
                }

            is CRealDto ->
                CReal().also { cr ->
                    dto.constraint.forEach { it -> cr.addInterval(interval(it) { v -> BigDecimal(v) }) }
                    dto.assumedValue?.let { it -> cr.setAssumedValue(BigDecimal(it)) }
                    cr.setDefaultValue(dto.defaultValue?.let { it -> BigDecimal(it) })
                }

            is CStringDto ->
                CString().also { cs ->
                    dto.constraint.forEach { it -> cs.addString(it) }
                    dto.assumedValue?.let { it -> cs.setAssumedValue(it) }
                    cs.setDefaultValue(dto.defaultValue)
                }

            is CDateDto -> temporal(CDate(), dto)

            is CTimeDto -> temporal(CTime(), dto)

            is CDateTimeDto -> temporal(CDateTime(), dto)

            is CDurationDto -> temporal(CDuration(), dto)

            is CTerminologyCodeDto ->
                CTerminologyCode().also { ctc ->
                    dto.constraint?.let { it -> ctc.constraint = it }
                    ctc.constraintStatus = dto.constraintStatus?.let { it -> ConstraintStatus.valueOf(it.uppercase()) }
                    ctc.setValueSetTerms(dto.valueSetTerms)
                    ctc.assumedValue = dto.assumedValue
                    ctc.defaultValue = dto.defaultValue
                }
        }

    private fun <T : CTemporal> temporal(ct: T, dto: CTemporalDto): T = ct.also { it ->
        dto.pattern?.let { pattern -> it.setPattern(pattern) }
        it.assumedValue = dto.assumedValue
        it.defaultValue = dto.defaultValue
    }

    /** Set the state common to all object nodes, on [co], which is not yet attached to a parent. */
    private fun setObjectParts(co: CObject, dto: CObjectDto) {
        dto.occurrences?.let { it -> co.setOccurrences(checkNotNull(multiplicity(it))) }
        co.siblingOrder = dto.siblingOrder?.let { it -> SiblingOrder(it.siblingNodeId, it.isBefore) }
        co.isDeprecated = dto.isDeprecated
    }

    // ---------------- Values ----------------

    private fun multiplicity(dto: MultiplicityDto?): MultiplicityInterval? = dto?.let { it ->
        if (it.upper == null) MultiplicityInterval.makeUpperUnbounded(it.lower) else MultiplicityInterval(it.lower, it.upper)
    }

    private fun cardinality(dto: CardinalityDto): Cardinality =
        Cardinality(checkNotNull(multiplicity(dto.interval)), dto.isOrdered, dto.isUnique)

    private fun <V, T : Comparable<T>> interval(dto: IntervalDto<V>, conv: (V) -> T): ValueInterval<T> =
        ValueInterval(dto.lower?.let { it -> conv(it) }, dto.upper?.let { it -> conv(it) }, dto.lowerIncluded, dto.upperIncluded)
}
