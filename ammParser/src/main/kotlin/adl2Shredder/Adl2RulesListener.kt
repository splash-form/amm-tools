package org.splashform.adl2Shredder

import org.antlr.v4.kotlinruntime.ParserRuleContext
import org.antlr.v4.kotlinruntime.tree.ErrorNode
import org.antlr.v4.kotlinruntime.tree.TerminalNode
import org.splashform.elParser.generated.ElParser
import org.splashform.elParser.generated.ElParserBaseListener

/**
 * This class provides an empty implementation of [ElParserListener],
 * which can be extended to create a listener which only needs to handle a subset
 * of the available methods.
 */
class Adl2RulesListener: ElParserBaseListener() {
    /**
     * The default implementation does nothing.
     */
    override fun enterTypeId(ctx: ElParser.TypeIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitTypeId(ctx: ElParser.TypeIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterSimpleTypeDecl(ctx: ElParser.SimpleTypeDeclContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitSimpleTypeDecl(ctx: ElParser.SimpleTypeDeclContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterSimpleTypeName(ctx: ElParser.SimpleTypeNameContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitSimpleTypeName(ctx: ElParser.SimpleTypeNameContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterTypeValueConstraint(ctx: ElParser.TypeValueConstraintContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitTypeValueConstraint(ctx: ElParser.TypeValueConstraintContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterNamespaceId(ctx: ElParser.NamespaceIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitNamespaceId(ctx: ElParser.NamespaceIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterNamespaceSegmentId(ctx: ElParser.NamespaceSegmentIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitNamespaceSegmentId(ctx: ElParser.NamespaceSegmentIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterGenericTypeId(ctx: ElParser.GenericTypeIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitGenericTypeId(ctx: ElParser.GenericTypeIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExpression(ctx: ElParser.ElExpressionContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExpression(ctx: ElParser.ElExpressionContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExprTernary(ctx: ElParser.ElExprTernaryContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExprTernary(ctx: ElParser.ElExprTernaryContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExprImplies(ctx: ElParser.ElExprImpliesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExprImplies(ctx: ElParser.ElExprImpliesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExprOr(ctx: ElParser.ElExprOrContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExprOr(ctx: ElParser.ElExprOrContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExprAnd(ctx: ElParser.ElExprAndContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExprAnd(ctx: ElParser.ElExprAndContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExprEquality(ctx: ElParser.ElExprEqualityContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExprEquality(ctx: ElParser.ElExprEqualityContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExprComparison(ctx: ElParser.ElExprComparisonContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExprComparison(ctx: ElParser.ElExprComparisonContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExprAddSub(ctx: ElParser.ElExprAddSubContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExprAddSub(ctx: ElParser.ElExprAddSubContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExprMultDiv(ctx: ElParser.ElExprMultDivContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExprMultDiv(ctx: ElParser.ElExprMultDivContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExprExp(ctx: ElParser.ElExprExpContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExprExp(ctx: ElParser.ElExprExpContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExprNot(ctx: ElParser.ElExprNotContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExprNot(ctx: ElParser.ElExprNotContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExprPostfixUnary(ctx: ElParser.ElExprPostfixUnaryContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExprPostfixUnary(ctx: ElParser.ElExprPostfixUnaryContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExprTerminal(ctx: ElParser.ElExprTerminalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExprTerminal(ctx: ElParser.ElExprTerminalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExprParen(ctx: ElParser.ElExprParenContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExprParen(ctx: ElParser.ElExprParenContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExprMatches(ctx: ElParser.ElExprMatchesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExprMatches(ctx: ElParser.ElExprMatchesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExprForAll(ctx: ElParser.ElExprForAllContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExprForAll(ctx: ElParser.ElExprForAllContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExprThereExists(ctx: ElParser.ElExprThereExistsContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExprThereExists(ctx: ElParser.ElExprThereExistsContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElExprVoidComparison(ctx: ElParser.ElExprVoidComparisonContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElExprVoidComparison(ctx: ElParser.ElExprVoidComparisonContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElOrBinop(ctx: ElParser.ElOrBinopContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElOrBinop(ctx: ElParser.ElOrBinopContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElEqualityBinop(ctx: ElParser.ElEqualityBinopContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElEqualityBinop(ctx: ElParser.ElEqualityBinopContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElComparisonBinop(ctx: ElParser.ElComparisonBinopContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElComparisonBinop(ctx: ElParser.ElComparisonBinopContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElAddSubBinop(ctx: ElParser.ElAddSubBinopContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElAddSubBinop(ctx: ElParser.ElAddSubBinopContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElMultDivBinop(ctx: ElParser.ElMultDivBinopContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElMultDivBinop(ctx: ElParser.ElMultDivBinopContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElAtom(ctx: ElParser.ElAtomContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElAtom(ctx: ElParser.ElAtomContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElArithmeticValue(ctx: ElParser.ElArithmeticValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElArithmeticValue(ctx: ElParser.ElArithmeticValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElTuple(ctx: ElParser.ElTupleContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElTuple(ctx: ElParser.ElTupleContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElSimpleTerminal(ctx: ElParser.ElSimpleTerminalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElSimpleTerminal(ctx: ElParser.ElSimpleTerminalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElValueGenerator(ctx: ElParser.ElValueGeneratorContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElValueGenerator(ctx: ElParser.ElValueGeneratorContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElBareRef(ctx: ElParser.ElBareRefContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElBareRef(ctx: ElParser.ElBareRefContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElInstantiableRef(ctx: ElParser.ElInstantiableRefContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElInstantiableRef(ctx: ElParser.ElInstantiableRefContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElScopedFeatureRef(ctx: ElParser.ElScopedFeatureRefContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElScopedFeatureRef(ctx: ElParser.ElScopedFeatureRefContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElTopScoper(ctx: ElParser.ElTopScoperContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElTopScoper(ctx: ElParser.ElTopScoperContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElBoundVariableId(ctx: ElParser.ElBoundVariableIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElBoundVariableId(ctx: ElParser.ElBoundVariableIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElVariableId(ctx: ElParser.ElVariableIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElVariableId(ctx: ElParser.ElVariableIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElConstantId(ctx: ElParser.ElConstantIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElConstantId(ctx: ElParser.ElConstantIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElFunctionCall(ctx: ElParser.ElFunctionCallContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElFunctionCall(ctx: ElParser.ElFunctionCallContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElArgsList(ctx: ElParser.ElArgsListContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElArgsList(ctx: ElParser.ElArgsListContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterElLcId(ctx: ElParser.ElLcIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitElLcId(ctx: ElParser.ElLcIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDlDecisionTable(ctx: ElParser.DlDecisionTableContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDlDecisionTable(ctx: ElParser.DlDecisionTableContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDlCaseTable(ctx: ElParser.DlCaseTableContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDlCaseTable(ctx: ElParser.DlCaseTableContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDlConditionTable(ctx: ElParser.DlConditionTableContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDlConditionTable(ctx: ElParser.DlConditionTableContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDlConditionBranch(ctx: ElParser.DlConditionBranchContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDlConditionBranch(ctx: ElParser.DlConditionBranchContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDlConditionDefaultBranch(ctx: ElParser.DlConditionDefaultBranchContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDlConditionDefaultBranch(ctx: ElParser.DlConditionDefaultBranchContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDlGeneralCaseTable(ctx: ElParser.DlGeneralCaseTableContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDlGeneralCaseTable(ctx: ElParser.DlGeneralCaseTableContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDlGeneralCaseBranch(ctx: ElParser.DlGeneralCaseBranchContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDlGeneralCaseBranch(ctx: ElParser.DlGeneralCaseBranchContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDlGeneralCaseDefaultBranch(ctx: ElParser.DlGeneralCaseDefaultBranchContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDlGeneralCaseDefaultBranch(ctx: ElParser.DlGeneralCaseDefaultBranchContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDlSimpleCaseTable(ctx: ElParser.DlSimpleCaseTableContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDlSimpleCaseTable(ctx: ElParser.DlSimpleCaseTableContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDlSimpleCaseBranch(ctx: ElParser.DlSimpleCaseBranchContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDlSimpleCaseBranch(ctx: ElParser.DlSimpleCaseBranchContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDlSimpleCaseDefaultBranch(ctx: ElParser.DlSimpleCaseDefaultBranchContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDlSimpleCaseDefaultBranch(ctx: ElParser.DlSimpleCaseDefaultBranchContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCRootObject(ctx: ElParser.CRootObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCRootObject(ctx: ElParser.CRootObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterNodeId(ctx: ElParser.NodeIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitNodeId(ctx: ElParser.NodeIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterNodeIdCode(ctx: ElParser.NodeIdCodeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitNodeIdCode(ctx: ElParser.NodeIdCodeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCAttributes(ctx: ElParser.CAttributesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCAttributes(ctx: ElParser.CAttributesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCAttribute(ctx: ElParser.CAttributeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCAttribute(ctx: ElParser.CAttributeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCAttributeTail(ctx: ElParser.CAttributeTailContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCAttributeTail(ctx: ElParser.CAttributeTailContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCAttributeDef(ctx: ElParser.CAttributeDefContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCAttributeDef(ctx: ElParser.CAttributeDefContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCRegularObjectOrdered(ctx: ElParser.CRegularObjectOrderedContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCRegularObjectOrdered(ctx: ElParser.CRegularObjectOrderedContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterSiblingOrder(ctx: ElParser.SiblingOrderContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitSiblingOrder(ctx: ElParser.SiblingOrderContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCRegularObject(ctx: ElParser.CRegularObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCRegularObject(ctx: ElParser.CRegularObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCComplexObject(ctx: ElParser.CComplexObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCComplexObject(ctx: ElParser.CComplexObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCArchetypeRoot(ctx: ElParser.CArchetypeRootContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCArchetypeRoot(ctx: ElParser.CArchetypeRootContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCComplexObjectProxy(ctx: ElParser.CComplexObjectProxyContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCComplexObjectProxy(ctx: ElParser.CComplexObjectProxyContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCRegularPrimitiveObject(ctx: ElParser.CRegularPrimitiveObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCRegularPrimitiveObject(ctx: ElParser.CRegularPrimitiveObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCObjectType(ctx: ElParser.CObjectTypeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCObjectType(ctx: ElParser.CObjectTypeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterArchetypeSlot(ctx: ElParser.ArchetypeSlotContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitArchetypeSlot(ctx: ElParser.ArchetypeSlotContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCIncludes(ctx: ElParser.CIncludesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCIncludes(ctx: ElParser.CIncludesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCExcludes(ctx: ElParser.CExcludesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCExcludes(ctx: ElParser.CExcludesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterArchetypeIdConstraint(ctx: ElParser.ArchetypeIdConstraintContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitArchetypeIdConstraint(ctx: ElParser.ArchetypeIdConstraintContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCAttributeTuple(ctx: ElParser.CAttributeTupleContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCAttributeTuple(ctx: ElParser.CAttributeTupleContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCAttributeTupleAttrs(ctx: ElParser.CAttributeTupleAttrsContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCAttributeTupleAttrs(ctx: ElParser.CAttributeTupleAttrsContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCPrimitiveTuples(ctx: ElParser.CPrimitiveTuplesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCPrimitiveTuples(ctx: ElParser.CPrimitiveTuplesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCPrimitiveTuple(ctx: ElParser.CPrimitiveTupleContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCPrimitiveTuple(ctx: ElParser.CPrimitiveTupleContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCExistence(ctx: ElParser.CExistenceContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCExistence(ctx: ElParser.CExistenceContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterExistence(ctx: ElParser.ExistenceContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitExistence(ctx: ElParser.ExistenceContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCCardinality(ctx: ElParser.CCardinalityContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCCardinality(ctx: ElParser.CCardinalityContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCardinality(ctx: ElParser.CardinalityContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCardinality(ctx: ElParser.CardinalityContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCOccurrences(ctx: ElParser.COccurrencesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCOccurrences(ctx: ElParser.COccurrencesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterMultiplicity(ctx: ElParser.MultiplicityContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitMultiplicity(ctx: ElParser.MultiplicityContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterMultiplicityMod(ctx: ElParser.MultiplicityModContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitMultiplicityMod(ctx: ElParser.MultiplicityModContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterOrderingMod(ctx: ElParser.OrderingModContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitOrderingMod(ctx: ElParser.OrderingModContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterUniqueMod(ctx: ElParser.UniqueModContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitUniqueMod(ctx: ElParser.UniqueModContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterRmTypeId(ctx: ElParser.RmTypeIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitRmTypeId(ctx: ElParser.RmTypeIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterRmAttributeId(ctx: ElParser.RmAttributeIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitRmAttributeId(ctx: ElParser.RmAttributeIdContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCObjectMatcher(ctx: ElParser.CObjectMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCObjectMatcher(ctx: ElParser.CObjectMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCComplexObjectMatcher(ctx: ElParser.CComplexObjectMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCComplexObjectMatcher(ctx: ElParser.CComplexObjectMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCAttributesMatcher(ctx: ElParser.CAttributesMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCAttributesMatcher(ctx: ElParser.CAttributesMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCAttributeMatcher(ctx: ElParser.CAttributeMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCAttributeMatcher(ctx: ElParser.CAttributeMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCAttributeMatcherDef(ctx: ElParser.CAttributeMatcherDefContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCAttributeMatcherDef(ctx: ElParser.CAttributeMatcherDefContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCRegularObjectMatcher(ctx: ElParser.CRegularObjectMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCRegularObjectMatcher(ctx: ElParser.CRegularObjectMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCInlinePrimitiveObject(ctx: ElParser.CInlinePrimitiveObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCInlinePrimitiveObject(ctx: ElParser.CInlinePrimitiveObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCInlineOrderedObject(ctx: ElParser.CInlineOrderedObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCInlineOrderedObject(ctx: ElParser.CInlineOrderedObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCInlineDTemporalObject(ctx: ElParser.CInlineDTemporalObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCInlineDTemporalObject(ctx: ElParser.CInlineDTemporalObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterPrimitiveObjectMatcher(ctx: ElParser.PrimitiveObjectMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitPrimitiveObjectMatcher(ctx: ElParser.PrimitiveObjectMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterOrderedObjectMatcher(ctx: ElParser.OrderedObjectMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitOrderedObjectMatcher(ctx: ElParser.OrderedObjectMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterTemporalObjectMatcher(ctx: ElParser.TemporalObjectMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitTemporalObjectMatcher(ctx: ElParser.TemporalObjectMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCBoolean(ctx: ElParser.CBooleanContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCBoolean(ctx: ElParser.CBooleanContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterBooleanMatcher(ctx: ElParser.BooleanMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitBooleanMatcher(ctx: ElParser.BooleanMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterAssumedBooleanValue(ctx: ElParser.AssumedBooleanValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitAssumedBooleanValue(ctx: ElParser.AssumedBooleanValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCInteger(ctx: ElParser.CIntegerContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCInteger(ctx: ElParser.CIntegerContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterIntegerMatcher(ctx: ElParser.IntegerMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitIntegerMatcher(ctx: ElParser.IntegerMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterAssumedIntegerValue(ctx: ElParser.AssumedIntegerValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitAssumedIntegerValue(ctx: ElParser.AssumedIntegerValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCReal(ctx: ElParser.CRealContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCReal(ctx: ElParser.CRealContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterRealMatcher(ctx: ElParser.RealMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitRealMatcher(ctx: ElParser.RealMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterAssumedRealValue(ctx: ElParser.AssumedRealValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitAssumedRealValue(ctx: ElParser.AssumedRealValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCDateTime(ctx: ElParser.CDateTimeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCDateTime(ctx: ElParser.CDateTimeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDateTimeMatcher(ctx: ElParser.DateTimeMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDateTimeMatcher(ctx: ElParser.DateTimeMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterAssumedDateTimeValue(ctx: ElParser.AssumedDateTimeValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitAssumedDateTimeValue(ctx: ElParser.AssumedDateTimeValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCDate(ctx: ElParser.CDateContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCDate(ctx: ElParser.CDateContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDateMatcher(ctx: ElParser.DateMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDateMatcher(ctx: ElParser.DateMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterAssumedDateValue(ctx: ElParser.AssumedDateValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitAssumedDateValue(ctx: ElParser.AssumedDateValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCTime(ctx: ElParser.CTimeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCTime(ctx: ElParser.CTimeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterTimeMatcher(ctx: ElParser.TimeMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitTimeMatcher(ctx: ElParser.TimeMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterAssumedTimeValue(ctx: ElParser.AssumedTimeValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitAssumedTimeValue(ctx: ElParser.AssumedTimeValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCDuration(ctx: ElParser.CDurationContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCDuration(ctx: ElParser.CDurationContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDurationMatcher(ctx: ElParser.DurationMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDurationMatcher(ctx: ElParser.DurationMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterAssumedDurationValue(ctx: ElParser.AssumedDurationValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitAssumedDurationValue(ctx: ElParser.AssumedDurationValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCString(ctx: ElParser.CStringContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCString(ctx: ElParser.CStringContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterStringMatcher(ctx: ElParser.StringMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitStringMatcher(ctx: ElParser.StringMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterAssumedStringValue(ctx: ElParser.AssumedStringValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitAssumedStringValue(ctx: ElParser.AssumedStringValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCTerminologyCode(ctx: ElParser.CTerminologyCodeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCTerminologyCode(ctx: ElParser.CTerminologyCodeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterTerminologyCodeMatcher(ctx: ElParser.TerminologyCodeMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitTerminologyCodeMatcher(ctx: ElParser.TerminologyCodeMatcherContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterPrimitiveObject(ctx: ElParser.PrimitiveObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitPrimitiveObject(ctx: ElParser.PrimitiveObjectContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterPrimitiveStructure(ctx: ElParser.PrimitiveStructureContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitPrimitiveStructure(ctx: ElParser.PrimitiveStructureContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterPrimitiveValue(ctx: ElParser.PrimitiveValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitPrimitiveValue(ctx: ElParser.PrimitiveValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterPrimitiveList(ctx: ElParser.PrimitiveListContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitPrimitiveList(ctx: ElParser.PrimitiveListContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterPrimitiveArray(ctx: ElParser.PrimitiveArrayContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitPrimitiveArray(ctx: ElParser.PrimitiveArrayContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterPrimitiveSet(ctx: ElParser.PrimitiveSetContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitPrimitiveSet(ctx: ElParser.PrimitiveSetContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterPrimitiveMap(ctx: ElParser.PrimitiveMapContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitPrimitiveMap(ctx: ElParser.PrimitiveMapContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterPrimitiveMapEntry(ctx: ElParser.PrimitiveMapEntryContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitPrimitiveMapEntry(ctx: ElParser.PrimitiveMapEntryContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterPrimitiveMapKey(ctx: ElParser.PrimitiveMapKeyContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitPrimitiveMapKey(ctx: ElParser.PrimitiveMapKeyContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterPrimitiveValues(ctx: ElParser.PrimitiveValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitPrimitiveValues(ctx: ElParser.PrimitiveValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterPrimitiveInterval(ctx: ElParser.PrimitiveIntervalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitPrimitiveInterval(ctx: ElParser.PrimitiveIntervalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterStringValue(ctx: ElParser.StringValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitStringValue(ctx: ElParser.StringValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterStringValues(ctx: ElParser.StringValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitStringValues(ctx: ElParser.StringValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterIntegerValue(ctx: ElParser.IntegerValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitIntegerValue(ctx: ElParser.IntegerValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterIntegerValues(ctx: ElParser.IntegerValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitIntegerValues(ctx: ElParser.IntegerValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterIntegerInterval(ctx: ElParser.IntegerIntervalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitIntegerInterval(ctx: ElParser.IntegerIntervalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterIntegerIntervalRange(ctx: ElParser.IntegerIntervalRangeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitIntegerIntervalRange(ctx: ElParser.IntegerIntervalRangeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterIntegerIntervals(ctx: ElParser.IntegerIntervalsContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitIntegerIntervals(ctx: ElParser.IntegerIntervalsContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterRealValue(ctx: ElParser.RealValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitRealValue(ctx: ElParser.RealValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterRealValues(ctx: ElParser.RealValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitRealValues(ctx: ElParser.RealValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterRealInterval(ctx: ElParser.RealIntervalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitRealInterval(ctx: ElParser.RealIntervalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterRealIntervalRange(ctx: ElParser.RealIntervalRangeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitRealIntervalRange(ctx: ElParser.RealIntervalRangeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterRealIntervals(ctx: ElParser.RealIntervalsContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitRealIntervals(ctx: ElParser.RealIntervalsContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterBooleanValue(ctx: ElParser.BooleanValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitBooleanValue(ctx: ElParser.BooleanValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterBooleanValues(ctx: ElParser.BooleanValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitBooleanValues(ctx: ElParser.BooleanValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCharacterValue(ctx: ElParser.CharacterValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCharacterValue(ctx: ElParser.CharacterValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterCharacterValues(ctx: ElParser.CharacterValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitCharacterValues(ctx: ElParser.CharacterValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDateValue(ctx: ElParser.DateValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDateValue(ctx: ElParser.DateValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDateValues(ctx: ElParser.DateValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDateValues(ctx: ElParser.DateValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDateInterval(ctx: ElParser.DateIntervalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDateInterval(ctx: ElParser.DateIntervalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDateIntervalRange(ctx: ElParser.DateIntervalRangeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDateIntervalRange(ctx: ElParser.DateIntervalRangeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDateIntervals(ctx: ElParser.DateIntervalsContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDateIntervals(ctx: ElParser.DateIntervalsContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterTimeValue(ctx: ElParser.TimeValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitTimeValue(ctx: ElParser.TimeValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterTimeValues(ctx: ElParser.TimeValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitTimeValues(ctx: ElParser.TimeValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterTimeInterval(ctx: ElParser.TimeIntervalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitTimeInterval(ctx: ElParser.TimeIntervalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterTimeIntervalRange(ctx: ElParser.TimeIntervalRangeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitTimeIntervalRange(ctx: ElParser.TimeIntervalRangeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterTimeIntervals(ctx: ElParser.TimeIntervalsContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitTimeIntervals(ctx: ElParser.TimeIntervalsContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDateTimeValue(ctx: ElParser.DateTimeValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDateTimeValue(ctx: ElParser.DateTimeValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDateTimeValues(ctx: ElParser.DateTimeValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDateTimeValues(ctx: ElParser.DateTimeValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDateTimeInterval(ctx: ElParser.DateTimeIntervalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDateTimeInterval(ctx: ElParser.DateTimeIntervalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDateTimeIntervalRange(ctx: ElParser.DateTimeIntervalRangeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDateTimeIntervalRange(ctx: ElParser.DateTimeIntervalRangeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDateTimeIntervals(ctx: ElParser.DateTimeIntervalsContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDateTimeIntervals(ctx: ElParser.DateTimeIntervalsContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDurationValue(ctx: ElParser.DurationValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDurationValue(ctx: ElParser.DurationValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDurationValues(ctx: ElParser.DurationValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDurationValues(ctx: ElParser.DurationValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDurationInterval(ctx: ElParser.DurationIntervalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDurationInterval(ctx: ElParser.DurationIntervalContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDurationIntervalRange(ctx: ElParser.DurationIntervalRangeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDurationIntervalRange(ctx: ElParser.DurationIntervalRangeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterDurationIntervals(ctx: ElParser.DurationIntervalsContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitDurationIntervals(ctx: ElParser.DurationIntervalsContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterTermCodeValue(ctx: ElParser.TermCodeValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitTermCodeValue(ctx: ElParser.TermCodeValueContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterTermCodeValues(ctx: ElParser.TermCodeValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitTermCodeValues(ctx: ElParser.TermCodeValuesContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterRelop(ctx: ElParser.RelopContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitRelop(ctx: ElParser.RelopContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterAdlPath(ctx: ElParser.AdlPathContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitAdlPath(ctx: ElParser.AdlPathContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterAdlPathSegment(ctx: ElParser.AdlPathSegmentContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitAdlPathSegment(ctx: ElParser.AdlPathSegmentContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterAdlPathPredicate(ctx: ElParser.AdlPathPredicateContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitAdlPathPredicate(ctx: ElParser.AdlPathPredicateContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterIdCode(ctx: ElParser.IdCodeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitIdCode(ctx: ElParser.IdCodeContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterRmRelPath(ctx: ElParser.RmRelPathContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitRmRelPath(ctx: ElParser.RmRelPathContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterRmPathSegment(ctx: ElParser.RmPathSegmentContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitRmPathSegment(ctx: ElParser.RmPathSegmentContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun enterEveryRule(ctx: ParserRuleContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun exitEveryRule(ctx: ParserRuleContext) {}

    /**
     * The default implementation does nothing.
     */
    override fun visitTerminal(node: TerminalNode) {}

    /**
     * The default implementation does nothing.
     */
    override fun visitErrorNode(node: ErrorNode) {}
}