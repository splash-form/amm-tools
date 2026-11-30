//
//  description: Antlr4 parser for cADL 1.4, the definition section of ADL 1.4 archetypes, based on
//               Cadl2Parser, with ADL 1.4 node ids (at-codes, optional except on the root),
//               `matches {*}`, the domain type constraints (C_DV_QUANTITY etc.), ordinal
//               constraints (`0|[local::at0003], 1|[local::at0004]; 0`), and the ADL 1.4 term
//               code constraints.
//

parser grammar Cadl14Parser;
options { tokenVocab=Cadl14Lexer; }
import Cadl2PrimitiveConstraintsParser, AdlPathParser;

//
//  ======================= Top-level Objects ========================
//

cRootObject: cComplexObject EOF ;

nodeId: '[' nodeIdCode ']' ;

nodeIdCode: AT_CODE | ADL14_AT_CODE ;

// ------------------- Complex constraint types ----------------------

cAttributes: cAttribute+ ;

cAttribute: ( adlPath | rmAttributeId ) cExistence? cCardinality? ( SYM_MATCHES '{' cAttributeBody '}' )? ;

cAttributeBody: cAttributeDef | cInlinePrimitiveObject | cOrdinal | '*' ;

cAttributeDef: cRegularObjectOrdered+ ;

cRegularObjectOrdered: siblingOrder? cRegularObject ;

siblingOrder: ( SYM_AFTER | SYM_BEFORE ) nodeId ;

cRegularObject:
      cComplexObject
    | cArchetypeRoot
    | cComplexObjectProxy
    | archetypeSlot
    | cDomainType
    | cOrdinal
    | cObjectType
    ;

cComplexObject: cObjectType SYM_MATCHES '{' ( cAttributes | '*' ) '}' ;

cArchetypeRoot: SYM_USE_ARCHETYPE rmTypeId '[' nodeIdCode ( ',' ( ARCHETYPE_REF | ARCHETYPE_HRID ) )? ']' cOccurrences? ;

cComplexObjectProxy: SYM_USE_NODE rmTypeId nodeId? cOccurrences? adlPath ;

cObjectType: rmTypeId nodeId? cOccurrences? ;

cDomainType: C_DOMAIN_TYPE ;

// DV_ORDINAL (or DV_SCALE) constraints
cOrdinal: ordinalTerm ( ',' ordinalTerm )* ( ';' assumedOrdinalValue )? ;
ordinalTerm: ( integerValue | realValue ) '|' TERM_CODE_CONSTRAINT ;
assumedOrdinalValue: integerValue | realValue ;

archetypeSlot: SYM_ALLOW_ARCHETYPE rmTypeId nodeId? ( SYM_CLOSED | cOccurrences? ( SYM_MATCHES '{' cIncludes? cExcludes? '}' )? ) ;
cIncludes : SYM_INCLUDE archetypeIdConstraint+ ;
cExcludes : SYM_EXCLUDE archetypeIdConstraint+ ;
archetypeIdConstraint: rmRelPath SYM_MATCHES '{' DELIMITED_REGEX '}' ;

// ADL 1.4 term code constraints, overriding the cADL 2 rule of Cadl2PrimitiveConstraintsParser
cTerminologyCode:
      TERM_CODE_CONSTRAINT
    | '[' ( AC_CODE | ADL14_AC_CODE ) ']'
    ;

// ------------------- existence and cardinality -----------------------
cExistence   : SYM_EXISTENCE SYM_MATCHES '{' existence '}' ;
existence    : INTEGER | INTEGER '..' INTEGER ;

cCardinality : SYM_CARDINALITY SYM_MATCHES '{' cardinality '}' ;
cardinality  : multiplicity ( multiplicityMod multiplicityMod? )? ; // max of two

cOccurrences : SYM_OCCURRENCES SYM_MATCHES '{' multiplicity '}' ;

multiplicity : INTEGER | '*' | INTEGER '..' ( INTEGER | '*' ) ;
multiplicityMod : orderingMod | uniqueMod ;
orderingMod  : ';' ( SYM_ORDERED | SYM_UNORDERED ) ;
uniqueMod    : ';' SYM_UNIQUE ;

// ------------------------- model references -------------------------
rmTypeId      : UC_ID ( '<' rmTypeId ( ',' rmTypeId )* '>' )? ;
rmAttributeId : LC_ID ;
