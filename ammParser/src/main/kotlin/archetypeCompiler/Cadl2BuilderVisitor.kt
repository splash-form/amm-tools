// Generated from /home/thomas/Splash/splashform/grammar-tools/elParser/src/main/antlr/Cadl2Parser.g4 by ANTLR 4.13.1
package org.splashform.ammBuilder

import org.antlr.v4.kotlinruntime.tree.AbstractParseTreeVisitor
import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.elParser.generated.Cadl2Parser
import org.splashform.elParser.generated.Cadl2ParserBaseVisitor
import org.splashform.elParser.generated.Cadl2ParserVisitor

/**
 * This class provides an empty implementation of [Cadl2ParserVisitor],
 * which can be extended to create a visitor which only needs to handle a subset
 * of the available methods.
 *
 * @param T The return type of the visit operation.
 *   Use [Unit] for operations with no return type
 */
class Cadl2BuilderVisitor : Cadl2ParserBaseVisitor<Unit>() {

    lateinit var Result: CComplexObject

    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCRootObject(ctx: Cadl2Parser.CRootObjectContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitNodeId(ctx: Cadl2Parser.NodeIdContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitNodeIdCode(ctx: Cadl2Parser.NodeIdCodeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttributes(ctx: Cadl2Parser.CAttributesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttribute(ctx: Cadl2Parser.CAttributeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttributeTail(ctx: Cadl2Parser.CAttributeTailContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttributeDef(ctx: Cadl2Parser.CAttributeDefContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCRegularObjectOrdered(ctx: Cadl2Parser.CRegularObjectOrderedContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitSiblingOrder(ctx: Cadl2Parser.SiblingOrderContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCRegularObject(ctx: Cadl2Parser.CRegularObjectContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCComplexObject(ctx: Cadl2Parser.CComplexObjectContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCArchetypeRoot(ctx: Cadl2Parser.CArchetypeRootContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCComplexObjectProxy(ctx: Cadl2Parser.CComplexObjectProxyContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCRegularPrimitiveObject(ctx: Cadl2Parser.CRegularPrimitiveObjectContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCObjectType(ctx: Cadl2Parser.CObjectTypeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitArchetypeSlot(ctx: Cadl2Parser.ArchetypeSlotContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCIncludes(ctx: Cadl2Parser.CIncludesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCExcludes(ctx: Cadl2Parser.CExcludesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitArchetypeIdConstraint(ctx: Cadl2Parser.ArchetypeIdConstraintContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttributeTuple(ctx: Cadl2Parser.CAttributeTupleContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttributeTupleAttrs(ctx: Cadl2Parser.CAttributeTupleAttrsContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCPrimitiveTuples(ctx: Cadl2Parser.CPrimitiveTuplesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCPrimitiveTuple(ctx: Cadl2Parser.CPrimitiveTupleContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCExistence(ctx: Cadl2Parser.CExistenceContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitExistence(ctx: Cadl2Parser.ExistenceContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCCardinality(ctx: Cadl2Parser.CCardinalityContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCardinality(ctx: Cadl2Parser.CardinalityContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCOccurrences(ctx: Cadl2Parser.COccurrencesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitMultiplicity(ctx: Cadl2Parser.MultiplicityContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitMultiplicityMod(ctx: Cadl2Parser.MultiplicityModContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitOrderingMod(ctx: Cadl2Parser.OrderingModContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitUniqueMod(ctx: Cadl2Parser.UniqueModContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRmTypeId(ctx: Cadl2Parser.RmTypeIdContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRmAttributeId(ctx: Cadl2Parser.RmAttributeIdContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCObjectMatcher(ctx: Cadl2Parser.CObjectMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCComplexObjectMatcher(ctx: Cadl2Parser.CComplexObjectMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttributesMatcher(ctx: Cadl2Parser.CAttributesMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttributeMatcher(ctx: Cadl2Parser.CAttributeMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttributeMatcherDef(ctx: Cadl2Parser.CAttributeMatcherDefContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCRegularObjectMatcher(ctx: Cadl2Parser.CRegularObjectMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCInlinePrimitiveObject(ctx: Cadl2Parser.CInlinePrimitiveObjectContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCInlineOrderedObject(ctx: Cadl2Parser.CInlineOrderedObjectContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCInlineDTemporalObject(ctx: Cadl2Parser.CInlineDTemporalObjectContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveObjectMatcher(ctx: Cadl2Parser.PrimitiveObjectMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitOrderedObjectMatcher(ctx: Cadl2Parser.OrderedObjectMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTemporalObjectMatcher(ctx: Cadl2Parser.TemporalObjectMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCBoolean(ctx: Cadl2Parser.CBooleanContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitBooleanMatcher(ctx: Cadl2Parser.BooleanMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAssumedBooleanValue(ctx: Cadl2Parser.AssumedBooleanValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCInteger(ctx: Cadl2Parser.CIntegerContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitIntegerMatcher(ctx: Cadl2Parser.IntegerMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAssumedIntegerValue(ctx: Cadl2Parser.AssumedIntegerValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCReal(ctx: Cadl2Parser.CRealContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRealMatcher(ctx: Cadl2Parser.RealMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAssumedRealValue(ctx: Cadl2Parser.AssumedRealValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCDateTime(ctx: Cadl2Parser.CDateTimeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateTimeMatcher(ctx: Cadl2Parser.DateTimeMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAssumedDateTimeValue(ctx: Cadl2Parser.AssumedDateTimeValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCDate(ctx: Cadl2Parser.CDateContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateMatcher(ctx: Cadl2Parser.DateMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAssumedDateValue(ctx: Cadl2Parser.AssumedDateValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCTime(ctx: Cadl2Parser.CTimeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTimeMatcher(ctx: Cadl2Parser.TimeMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAssumedTimeValue(ctx: Cadl2Parser.AssumedTimeValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCDuration(ctx: Cadl2Parser.CDurationContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDurationMatcher(ctx: Cadl2Parser.DurationMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAssumedDurationValue(ctx: Cadl2Parser.AssumedDurationValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCString(ctx: Cadl2Parser.CStringContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitStringMatcher(ctx: Cadl2Parser.StringMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAssumedStringValue(ctx: Cadl2Parser.AssumedStringValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCTerminologyCode(ctx: Cadl2Parser.CTerminologyCodeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTerminologyCodeMatcher(ctx: Cadl2Parser.TerminologyCodeMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveObject(ctx: Cadl2Parser.PrimitiveObjectContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveStructure(ctx: Cadl2Parser.PrimitiveStructureContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveValue(ctx: Cadl2Parser.PrimitiveValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveList(ctx: Cadl2Parser.PrimitiveListContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveArray(ctx: Cadl2Parser.PrimitiveArrayContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveSet(ctx: Cadl2Parser.PrimitiveSetContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveMap(ctx: Cadl2Parser.PrimitiveMapContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveMapEntry(ctx: Cadl2Parser.PrimitiveMapEntryContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveMapKey(ctx: Cadl2Parser.PrimitiveMapKeyContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveValues(ctx: Cadl2Parser.PrimitiveValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveInterval(ctx: Cadl2Parser.PrimitiveIntervalContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitStringValue(ctx: Cadl2Parser.StringValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitStringValues(ctx: Cadl2Parser.StringValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitIntegerValue(ctx: Cadl2Parser.IntegerValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitIntegerValues(ctx: Cadl2Parser.IntegerValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitIntegerInterval(ctx: Cadl2Parser.IntegerIntervalContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitIntegerIntervalRange(ctx: Cadl2Parser.IntegerIntervalRangeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitIntegerIntervals(ctx: Cadl2Parser.IntegerIntervalsContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRealValue(ctx: Cadl2Parser.RealValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRealValues(ctx: Cadl2Parser.RealValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRealInterval(ctx: Cadl2Parser.RealIntervalContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRealIntervalRange(ctx: Cadl2Parser.RealIntervalRangeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRealIntervals(ctx: Cadl2Parser.RealIntervalsContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitBooleanValue(ctx: Cadl2Parser.BooleanValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitBooleanValues(ctx: Cadl2Parser.BooleanValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCharacterValue(ctx: Cadl2Parser.CharacterValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCharacterValues(ctx: Cadl2Parser.CharacterValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateValue(ctx: Cadl2Parser.DateValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateValues(ctx: Cadl2Parser.DateValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateInterval(ctx: Cadl2Parser.DateIntervalContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateIntervalRange(ctx: Cadl2Parser.DateIntervalRangeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateIntervals(ctx: Cadl2Parser.DateIntervalsContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTimeValue(ctx: Cadl2Parser.TimeValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTimeValues(ctx: Cadl2Parser.TimeValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTimeInterval(ctx: Cadl2Parser.TimeIntervalContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTimeIntervalRange(ctx: Cadl2Parser.TimeIntervalRangeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTimeIntervals(ctx: Cadl2Parser.TimeIntervalsContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateTimeValue(ctx: Cadl2Parser.DateTimeValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateTimeValues(ctx: Cadl2Parser.DateTimeValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateTimeInterval(ctx: Cadl2Parser.DateTimeIntervalContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateTimeIntervalRange(ctx: Cadl2Parser.DateTimeIntervalRangeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateTimeIntervals(ctx: Cadl2Parser.DateTimeIntervalsContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDurationValue(ctx: Cadl2Parser.DurationValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDurationValues(ctx: Cadl2Parser.DurationValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDurationInterval(ctx: Cadl2Parser.DurationIntervalContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDurationIntervalRange(ctx: Cadl2Parser.DurationIntervalRangeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDurationIntervals(ctx: Cadl2Parser.DurationIntervalsContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTermCodeValue(ctx: Cadl2Parser.TermCodeValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTermCodeValues(ctx: Cadl2Parser.TermCodeValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRelop(ctx: Cadl2Parser.RelopContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAdlPath(ctx: Cadl2Parser.AdlPathContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAdlPathSegment(ctx: Cadl2Parser.AdlPathSegmentContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAdlPathPredicate(ctx: Cadl2Parser.AdlPathPredicateContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitIdCode(ctx: Cadl2Parser.IdCodeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRmRelPath(ctx: Cadl2Parser.RmRelPathContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRmPathSegment(ctx: Cadl2Parser.RmPathSegmentContext) {
        this.visitChildren(ctx)
    }

    override fun defaultResult() { }

}
