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
import Cadl2PrimitiveConstraintsParser;

//
// This is a simplified parser designed to parse the legacy openEHR 'Basic Expression Language'.
// See https://specifications.openehr.org/releases/LANG/development/BEL.html
//

//
//  ======================= Top-level Objects ========================
//


statementBlock: statement+ EOF ;

// ------------------------- statements ---------------------------
statement: ( declaration | assignment | assertion ) ';' ;

declaration:
      variableDeclaration
    | constantDeclaration
    ;

variableDeclaration: variableName ':' typeId ( SYM_ASSIGNMENT elExpression )? ;

constantDeclaration: constantName ':' typeId  ( SYM_EQ primitiveObject )? ;

assignment:
      binding
    | localAssignment
    ;

//
// The following is the means of binding a data context path to a local variable
// TODO: remove this rule when proper external bindings are supported
binding: variableName SYM_ASSIGNMENT ADL_PATH ;

localAssignment: variableName SYM_ASSIGNMENT elExpression ;

assertion: ( ( LC_ID | UC_ID ) ':' )? elExpression ;

// ========================== EL Expressions ==========================

elExpression: elExprImplies ;

// ------------------- Stratified expression rules --------------------

elExprImplies: elExprOr ( SYM_IMPLIES elExprOr )* ;

elExprOr: elExprAnd ( elOrBinop elExprAnd )* ;

elExprAnd: elExprEquality ( SYM_AND elExprEquality )* ;

elExprEquality: elExprComparison ( elEqualityBinop elExprComparison )* ;

elExprComparison: elExprAddSub ( elComparisonBinop elExprAddSub )* ;

elExprAddSub: elExprMultDiv ( elAddSubBinop elExprMultDiv )* ;

elExprMultDiv: elExprExp ( elMultDivBinop elExprExp )* ;

// Uses RHS recursion to achieve right-associativity
elExprExp: elExprNot ( '^' elExprExp )? ;

elExprNot: SYM_NOT? elExprTerminal ;

elExprTerminal:
      elExprVoidComparison
    | elExprParen
    | elAtom
    | elExprMatches
    | elExprForAll
    | elExprThereExists
    ;

elExprParen: '(' elExpression ')' ;

elExprMatches: valueRef SYM_MATCHES '{' cInlinePrimitiveObject '}' ;

elExprForAll: SYM_FOR_ALL VARIABLE_ID ':' valueRef '|' elExpression ;

elExprThereExists: SYM_THERE_EXISTS VARIABLE_ID ':' valueRef '|' elExpression ;

//
// Equivalent of aaa != Void, or similar. We use instead the form ∃aaa
//
elExprVoidComparison: SYM_EXISTS ( ADL_PATH | variableSubPath ) ;

//
// --------- Various operators ----------
//

elOrBinop:
      SYM_OR
    | SYM_XOR
    ;

elEqualityBinop:
      SYM_EQ
    | SYM_NE
    ;

elComparisonBinop:
      SYM_GT
    | SYM_LT
    | SYM_LE
    | SYM_GE
    ;

elAddSubBinop:
      '+'
    | '-'
    ;

elMultDivBinop:
      '/'
    | '*'
    | '%'
    ;

//
// ----------- Semantic and structural atoms -------------
//

elAtom:
      booleanValue
    | arithmeticValue
    | stringValue
    | characterValue
    | termCodeValue
    | primitiveStructure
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
// instances references: data references, variables, and function calls.
//
valueRef:
      functionCall
    | variableName
    | constantName
    | ADL_PATH
    | variableSubPath
    ;

variableName: VARIABLE_ID ;

variableSubPath: VARIABLE_ID ADL_PATH;

constantName: UC_ID ;

functionCall: LC_ID '(' exprList? ')' ;

exprList: elExpression ( ',' elExpression )* ;

typeId: UC_ID ( '<' typeId ( ',' typeId )* '>' )? ;
