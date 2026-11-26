package org.splashform.amm2Materializer

import org.splashform.elParser.generated.ElParser
import org.splashform.elParser.generated.ElParserBaseVisitor

/**
 * This class provides an empty implementation of [ElParserVisitor],
 * which can be extended to create a visitor which only needs to handle a subset
 * of the available methods.
 *
 * @param T The return type of the visit operation.
 *   Use [Unit] for operations with no return type
 */
class Adl2RulesBuilderVisitor : ElParserBaseVisitor<Unit>() {
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTypeId(ctx: ElParser.TypeIdContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitSimpleTypeDecl(ctx: ElParser.SimpleTypeDeclContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitSimpleTypeName(ctx: ElParser.SimpleTypeNameContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTypeValueConstraint(ctx: ElParser.TypeValueConstraintContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitNamespaceId(ctx: ElParser.NamespaceIdContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitNamespaceSegmentId(ctx: ElParser.NamespaceSegmentIdContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitGenericTypeId(ctx: ElParser.GenericTypeIdContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExpression(ctx: ElParser.ElExpressionContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExprTernary(ctx: ElParser.ElExprTernaryContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExprImplies(ctx: ElParser.ElExprImpliesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExprOr(ctx: ElParser.ElExprOrContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExprAnd(ctx: ElParser.ElExprAndContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExprEquality(ctx: ElParser.ElExprEqualityContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExprComparison(ctx: ElParser.ElExprComparisonContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExprAddSub(ctx: ElParser.ElExprAddSubContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExprMultDiv(ctx: ElParser.ElExprMultDivContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExprExp(ctx: ElParser.ElExprExpContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExprNot(ctx: ElParser.ElExprNotContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExprPostfixUnary(ctx: ElParser.ElExprPostfixUnaryContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExprTerminal(ctx: ElParser.ElExprTerminalContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExprParen(ctx: ElParser.ElExprParenContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExprMatches(ctx: ElParser.ElExprMatchesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExprForAll(ctx: ElParser.ElExprForAllContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExprThereExists(ctx: ElParser.ElExprThereExistsContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElExprVoidComparison(ctx: ElParser.ElExprVoidComparisonContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElOrBinop(ctx: ElParser.ElOrBinopContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElEqualityBinop(ctx: ElParser.ElEqualityBinopContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElComparisonBinop(ctx: ElParser.ElComparisonBinopContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElAddSubBinop(ctx: ElParser.ElAddSubBinopContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElMultDivBinop(ctx: ElParser.ElMultDivBinopContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElAtom(ctx: ElParser.ElAtomContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElArithmeticValue(ctx: ElParser.ElArithmeticValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElTuple(ctx: ElParser.ElTupleContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElSimpleTerminal(ctx: ElParser.ElSimpleTerminalContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElValueGenerator(ctx: ElParser.ElValueGeneratorContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElBareRef(ctx: ElParser.ElBareRefContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElInstantiableRef(ctx: ElParser.ElInstantiableRefContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElScopedFeatureRef(ctx: ElParser.ElScopedFeatureRefContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElTopScoper(ctx: ElParser.ElTopScoperContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElBoundVariableId(ctx: ElParser.ElBoundVariableIdContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElVariableId(ctx: ElParser.ElVariableIdContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElConstantId(ctx: ElParser.ElConstantIdContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElFunctionCall(ctx: ElParser.ElFunctionCallContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElArgsList(ctx: ElParser.ElArgsListContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitElLcId(ctx: ElParser.ElLcIdContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDlDecisionTable(ctx: ElParser.DlDecisionTableContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDlCaseTable(ctx: ElParser.DlCaseTableContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDlConditionTable(ctx: ElParser.DlConditionTableContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDlConditionBranch(ctx: ElParser.DlConditionBranchContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDlConditionDefaultBranch(ctx: ElParser.DlConditionDefaultBranchContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDlGeneralCaseTable(ctx: ElParser.DlGeneralCaseTableContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDlGeneralCaseBranch(ctx: ElParser.DlGeneralCaseBranchContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDlGeneralCaseDefaultBranch(ctx: ElParser.DlGeneralCaseDefaultBranchContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDlSimpleCaseTable(ctx: ElParser.DlSimpleCaseTableContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDlSimpleCaseBranch(ctx: ElParser.DlSimpleCaseBranchContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDlSimpleCaseDefaultBranch(ctx: ElParser.DlSimpleCaseDefaultBranchContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCRootObject(ctx: ElParser.CRootObjectContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitNodeId(ctx: ElParser.NodeIdContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitNodeIdCode(ctx: ElParser.NodeIdCodeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttributes(ctx: ElParser.CAttributesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttribute(ctx: ElParser.CAttributeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttributeTail(ctx: ElParser.CAttributeTailContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttributeDef(ctx: ElParser.CAttributeDefContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCRegularObjectOrdered(ctx: ElParser.CRegularObjectOrderedContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitSiblingOrder(ctx: ElParser.SiblingOrderContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCRegularObject(ctx: ElParser.CRegularObjectContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCComplexObject(ctx: ElParser.CComplexObjectContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCArchetypeRoot(ctx: ElParser.CArchetypeRootContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCComplexObjectProxy(ctx: ElParser.CComplexObjectProxyContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCRegularPrimitiveObject(ctx: ElParser.CRegularPrimitiveObjectContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCObjectType(ctx: ElParser.CObjectTypeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitArchetypeSlot(ctx: ElParser.ArchetypeSlotContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCIncludes(ctx: ElParser.CIncludesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCExcludes(ctx: ElParser.CExcludesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitArchetypeIdConstraint(ctx: ElParser.ArchetypeIdConstraintContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttributeTuple(ctx: ElParser.CAttributeTupleContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttributeTupleAttrs(ctx: ElParser.CAttributeTupleAttrsContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCPrimitiveTuples(ctx: ElParser.CPrimitiveTuplesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCPrimitiveTuple(ctx: ElParser.CPrimitiveTupleContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCExistence(ctx: ElParser.CExistenceContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitExistence(ctx: ElParser.ExistenceContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCCardinality(ctx: ElParser.CCardinalityContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCardinality(ctx: ElParser.CardinalityContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCOccurrences(ctx: ElParser.COccurrencesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitMultiplicity(ctx: ElParser.MultiplicityContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitMultiplicityMod(ctx: ElParser.MultiplicityModContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitOrderingMod(ctx: ElParser.OrderingModContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitUniqueMod(ctx: ElParser.UniqueModContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRmTypeId(ctx: ElParser.RmTypeIdContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRmAttributeId(ctx: ElParser.RmAttributeIdContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCObjectMatcher(ctx: ElParser.CObjectMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCComplexObjectMatcher(ctx: ElParser.CComplexObjectMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttributesMatcher(ctx: ElParser.CAttributesMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttributeMatcher(ctx: ElParser.CAttributeMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCAttributeMatcherDef(ctx: ElParser.CAttributeMatcherDefContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCRegularObjectMatcher(ctx: ElParser.CRegularObjectMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCInlinePrimitiveObject(ctx: ElParser.CInlinePrimitiveObjectContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCInlineOrderedObject(ctx: ElParser.CInlineOrderedObjectContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCInlineDTemporalObject(ctx: ElParser.CInlineDTemporalObjectContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveObjectMatcher(ctx: ElParser.PrimitiveObjectMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitOrderedObjectMatcher(ctx: ElParser.OrderedObjectMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTemporalObjectMatcher(ctx: ElParser.TemporalObjectMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCBoolean(ctx: ElParser.CBooleanContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitBooleanMatcher(ctx: ElParser.BooleanMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAssumedBooleanValue(ctx: ElParser.AssumedBooleanValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCInteger(ctx: ElParser.CIntegerContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitIntegerMatcher(ctx: ElParser.IntegerMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAssumedIntegerValue(ctx: ElParser.AssumedIntegerValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCReal(ctx: ElParser.CRealContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRealMatcher(ctx: ElParser.RealMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAssumedRealValue(ctx: ElParser.AssumedRealValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCDateTime(ctx: ElParser.CDateTimeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateTimeMatcher(ctx: ElParser.DateTimeMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAssumedDateTimeValue(ctx: ElParser.AssumedDateTimeValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCDate(ctx: ElParser.CDateContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateMatcher(ctx: ElParser.DateMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAssumedDateValue(ctx: ElParser.AssumedDateValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCTime(ctx: ElParser.CTimeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTimeMatcher(ctx: ElParser.TimeMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAssumedTimeValue(ctx: ElParser.AssumedTimeValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCDuration(ctx: ElParser.CDurationContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDurationMatcher(ctx: ElParser.DurationMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAssumedDurationValue(ctx: ElParser.AssumedDurationValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCString(ctx: ElParser.CStringContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitStringMatcher(ctx: ElParser.StringMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAssumedStringValue(ctx: ElParser.AssumedStringValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCTerminologyCode(ctx: ElParser.CTerminologyCodeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTerminologyCodeMatcher(ctx: ElParser.TerminologyCodeMatcherContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveObject(ctx: ElParser.PrimitiveObjectContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveStructure(ctx: ElParser.PrimitiveStructureContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveValue(ctx: ElParser.PrimitiveValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveList(ctx: ElParser.PrimitiveListContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveArray(ctx: ElParser.PrimitiveArrayContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveSet(ctx: ElParser.PrimitiveSetContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveMap(ctx: ElParser.PrimitiveMapContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveMapEntry(ctx: ElParser.PrimitiveMapEntryContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveMapKey(ctx: ElParser.PrimitiveMapKeyContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveValues(ctx: ElParser.PrimitiveValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitPrimitiveInterval(ctx: ElParser.PrimitiveIntervalContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitStringValue(ctx: ElParser.StringValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitStringValues(ctx: ElParser.StringValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitIntegerValue(ctx: ElParser.IntegerValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitIntegerValues(ctx: ElParser.IntegerValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitIntegerInterval(ctx: ElParser.IntegerIntervalContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitIntegerIntervalRange(ctx: ElParser.IntegerIntervalRangeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitIntegerIntervals(ctx: ElParser.IntegerIntervalsContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRealValue(ctx: ElParser.RealValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRealValues(ctx: ElParser.RealValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRealInterval(ctx: ElParser.RealIntervalContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRealIntervalRange(ctx: ElParser.RealIntervalRangeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRealIntervals(ctx: ElParser.RealIntervalsContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitBooleanValue(ctx: ElParser.BooleanValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitBooleanValues(ctx: ElParser.BooleanValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCharacterValue(ctx: ElParser.CharacterValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitCharacterValues(ctx: ElParser.CharacterValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateValue(ctx: ElParser.DateValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateValues(ctx: ElParser.DateValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateInterval(ctx: ElParser.DateIntervalContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateIntervalRange(ctx: ElParser.DateIntervalRangeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateIntervals(ctx: ElParser.DateIntervalsContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTimeValue(ctx: ElParser.TimeValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTimeValues(ctx: ElParser.TimeValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTimeInterval(ctx: ElParser.TimeIntervalContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTimeIntervalRange(ctx: ElParser.TimeIntervalRangeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTimeIntervals(ctx: ElParser.TimeIntervalsContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateTimeValue(ctx: ElParser.DateTimeValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateTimeValues(ctx: ElParser.DateTimeValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateTimeInterval(ctx: ElParser.DateTimeIntervalContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateTimeIntervalRange(ctx: ElParser.DateTimeIntervalRangeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDateTimeIntervals(ctx: ElParser.DateTimeIntervalsContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDurationValue(ctx: ElParser.DurationValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDurationValues(ctx: ElParser.DurationValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDurationInterval(ctx: ElParser.DurationIntervalContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDurationIntervalRange(ctx: ElParser.DurationIntervalRangeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitDurationIntervals(ctx: ElParser.DurationIntervalsContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTermCodeValue(ctx: ElParser.TermCodeValueContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitTermCodeValues(ctx: ElParser.TermCodeValuesContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRelop(ctx: ElParser.RelopContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAdlPath(ctx: ElParser.AdlPathContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAdlPathSegment(ctx: ElParser.AdlPathSegmentContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitAdlPathPredicate(ctx: ElParser.AdlPathPredicateContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitIdCode(ctx: ElParser.IdCodeContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRmRelPath(ctx: ElParser.RmRelPathContext) {
        this.visitChildren(ctx)
    }
    /**
     * The default implementation returns the result of calling [visitChildren] on [ctx].
     */
    override fun visitRmPathSegment(ctx: ElParser.RmPathSegmentContext) {
        this.visitChildren(ctx)
    }

    override fun defaultResult() {
        TODO("Not yet implemented")
    }
}