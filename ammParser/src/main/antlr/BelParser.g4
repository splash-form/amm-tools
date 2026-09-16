//
//  description: Antlr4 grammar for openEHR Basic Expression Language specified at
//               https://specifications.openehr.org/releases/LANG/latest/basic_expression_language.html
//  author:      Thomas Beale <thomas.beale@openehr.org>
//  contributors:Pieter Bos <pieter.bos@nedap.com>
//  support:     openEHR Specifications PR tracker <https://openehr.atlassian.net/projects/SPECPR/issues>
//  copyright:   Copyright (c) 2016- openEHR Foundation <http://www.openEHR.org>
//  license:     Apache 2.0 License <http://www.apache.org/licenses/LICENSE-2.0.html>
//

parser grammar BelParser;
options { tokenVocab=BelLexer; }
import Cadl2PrimitiveConstraintsParser, AdlPathParser;

//
// NOTE (2026-09-16): There is a remaining FULL AMBIGUITY in this grammar:
// Root cause: statementBlock is statement+ with no statement separator, and adlPath's segment loop
// (( '/' adlPathSegment )+) has no unique terminator either. So when one path-bearing statement is
// immediately followed by another, ANTLR's full-context prediction genuinely can't locally rule
// out that the next statement's /segment[id] might belong to the current path's loop instead — because,
// from the ATN's point of view, every iteration of statement+ looks identical.
//

//
//  ======================= Top-level Objects ========================
//


statementBlock: statement+ EOF ;

// ------------------------- statements ---------------------------
statement: declaration | assignment | assertion;

declaration:
      variableDeclaration
    | constantDeclaration
    ;

variableDeclaration: variableName ':' typeId ( SYM_ASSIGNMENT expression )? ;

constantDeclaration: constantName ':' typeId  ( SYM_EQ primitiveObject )? ;

assignment:
      binding
    | localAssignment
    ;

//
// The following is the means of binding a data context path to a local variable
// TODO: remove this rule when proper external bindings are supported
binding: variableName SYM_ASSIGNMENT adlPath ;

localAssignment: variableName SYM_ASSIGNMENT expression ;

assertion: ( ( LC_ID | UC_ID ) ':' )? expression ;

// ========================== EL Expressions ==========================

//
// Expressions are either value-generators, or operator expressions (containing value-generators)
//
expression:
      elExpr
    ;

// ------------------- Boolean-returning operator expressions --------------------

//
// Expressions evaluating to boolean values, using standard precedence
// The equalityBinop ones are not strictly necessary, but allow the use
// of booleanLeaf = true, which some people like.
//
// elExpr and arithExpr are split into two tiers so that comparison/logical
// operators (looser) can only take arithmetic expressions (tighter) as
// operands, rather than each other. Putting them as flat sibling alternatives
// of a single left-recursive rule caused a genuine FULL AMBIGUITY: e.g. for
// "a = b + c", ANTLR's precedence climbing cannot tell "+c" binding tightly
// to "b" (the intended reading) apart from "+c" being re-applied to the
// whole completed "a = b" comparison once the outer loop regains control -
// both are legal derivations of the same token sequence. Confirmed via a
// standalone antlr4 Java-target build with -diagnostics: the ambiguity
// disappears once comparisons/logical operators can no longer recurse back
// into themselves at the same level as arithmetic operators.
//
elExpr:
      SYM_NOT elExpr                                                    #elExprNot
    | elExpr SYM_AND elExpr                                             #elExprAnd
    | elExpr SYM_XOR elExpr                                             #elExprXor
    | elExpr SYM_OR elExpr                                              #elExprOr
    | elExpr SYM_IMPLIES elExpr                                         #elExprImplies
    | SYM_FOR_ALL VARIABLE_ID ':' valueRef '|' elExpr                   #elExprForAll
    | SYM_THERE_EXISTS VARIABLE_ID ':' valueRef '|' elExpr              #elExprThereExists
    | elComparableExpr                                                  #elExprComparable
    ;

//
// elExprCompare / elExprMatches / elExprTernary / a bare arithExpr used to be
// separate sibling alternatives that each started with arithExpr. Since
// arithExpr can be arbitrarily long (nested paths, parens, etc.), ANTLR had
// to look arbitrarily far ahead to know which alternative applied - and
// nested inside statementBlock's repeating statement+ loop that lookahead
// became genuinely unresolvable, producing a real (if heuristic, "exact:
// false") FULL AMBIGUITY. Parsing arithExpr exactly once and then deciding
// via a single token of lookahead whether an optional comparable-tail
// follows removes that ambiguity entirely.
//
elComparableExpr: arithExpr elComparableTail? ;

elComparableTail:
      elComparisonBinop arithExpr                                       #elExprCompare
    | SYM_MATCHES '{' cInlinePrimitiveObject '}'                        #elExprMatches
    | '?' elSimpleTerminal ':' elSimpleTerminal                         #elExprTernary
    ;

//
// Arithmetic/path-valued expressions - the operand type for comparison and
// logical operators in elExpr above.
//
arithExpr:
      adlPath                                                           #arithExprPath
    | variableSubPath                                                   #arithExprBoundVar
    | <assoc=right> arithExpr '^' arithExpr                             #arithExprExp
    | arithExpr ( '/' | '*' | '%' ) arithExpr                           #arithExprMultDiv
    | arithExpr ( '+' | '-' ) arithExpr                                 #arithExprAddSub
    | elAtom                                                            #arithExprAtom
    ;

//
// The usual binary comparison operators.
//
elComparisonBinop:
      SYM_EQ
    | SYM_NE
    | SYM_GT
    | SYM_LT
    | SYM_LE
    | SYM_GE
    ;

//
// Atomic Boolean-valued expression elements
// TODO: SYM_EXISTS alternative to be replaced by defined() predicate
elAtom:
      booleanValue
    | arithmeticValue
    | stringValue
    | characterValue
    | termCodeValue
    | SYM_EXISTS ( adlPath | variableSubPath )
    | '(' elExpr ')'
    | valueRef
    ;

arithmeticValue:
      integerValue
    | realValue
    | dateValue
    | dateTimeValue
    | timeValue
    | durationValue
    ;

//
// A narrower terminal, used where only a leaf value (no operators) is syntactically valid,
// e.g. decision-table branches and ternary results.
//
elSimpleTerminal:
      booleanValue
    | arithmeticValue
    | stringValue
    | termCodeValue
    | valueRef
    ;

//
// instances references: data references, variables, and function calls.
//
valueRef:
      functionCall
    | variableName
    | constantName
    ;

variableName: VARIABLE_ID ;

// TODO: change to [] form, e.g.     book_list [{title.contains("Quixote")}]
variableSubPath: VARIABLE_ID adlPath;

constantName: UC_ID ;

functionCall: LC_ID '(' exprList? ')' ;

exprList: expression ( ',' expression )* ;

typeId: UC_ID ( '<' typeId ( ',' typeId )* '>' )? ;
