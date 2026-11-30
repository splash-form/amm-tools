//
//  description: Antlr4 lexer for the top level of ADL 1.4 archetypes, modelled on Adl2Lexer: a
//               line-oriented grammar finding the sections of an archetype, each of which is
//               parsed in a second pass by the parser of its sub-language (cADL 1.4, ODIN).
//

lexer grammar Adl14Lexer;
import OpenehrIdsLexer;

channels {
    COMMENT
}

// ------------------- MODE: default --------------------
CMT_LINE   : '--' .*? EOL -> channel(COMMENT) ;
EOL        : '\r'? '\n'   -> channel(HIDDEN) ;
WS         : [ \t\r]+     -> channel(HIDDEN) ;

SYM_ARCHETYPE : 'archetype' -> mode (HEADER) ;

// ------------------- MODE: header section --------------------
mode HEADER;
WS_H : WS -> channel(HIDDEN) ;
CMT_LINE_H : CMT_LINE -> channel(COMMENT), type (CMT_LINE) ;

SPECIALIZE_HEADER : EOL SYM_SPECIALIZE WS? EOL -> mode (SPECIALIZE) ;
fragment SYM_SPECIALIZE : 'specialise' | 'specialize' ;
CONCEPT_HEADER : EOL SYM_CONCEPT WS? EOL -> mode (CONCEPT) ;
fragment SYM_CONCEPT : 'concept' ;

METADATA_START : '(' ;
METADATA_END   : ')' ;
SYM_EQ         : '=' ;
SYM_SEMI_COLON : ';' ;

ARCHETYPE_HRID2 : ARCHETYPE_HRID -> type (ARCHETYPE_HRID) ;
ARCHETYPE_REF3  : ARCHETYPE_REF -> type (ARCHETYPE_REF) ;
GUID2           : GUID -> type (GUID) ;
VERSION_ID2     : VERSION_ID -> type (VERSION_ID) ;
ALPHANUM_ID     : [a-zA-Z0-9][a-zA-Z0-9_]* ;
OID             : INTEGER ( '.' INTEGER )+ ;
EOL_H           : EOL -> channel(HIDDEN) ;

// ------------------- MODE: specialise section --------------------
mode SPECIALIZE;
WS_S            : WS -> skip ;
CMT_LINE_S      : CMT_LINE -> channel(COMMENT), type (CMT_LINE) ;
CONCEPT_HEADER2 : EOL SYM_CONCEPT WS? EOL -> mode (CONCEPT), type (CONCEPT_HEADER) ;
ARCHETYPE_HRID3 : ARCHETYPE_HRID -> type (ARCHETYPE_HRID) ;
ARCHETYPE_REF2  : ARCHETYPE_REF -> type (ARCHETYPE_REF) ;
EOL_S           : EOL -> channel(HIDDEN) ;

// ------------------- MODE: concept section --------------------
mode CONCEPT;
WS_C             : WS -> skip ;
CMT_LINE_C       : '--' ~[\n]* -> channel(COMMENT), type (CMT_LINE) ;
LANGUAGE_HEADER  : EOL SYM_LANGUAGE WS? EOL -> mode (LANGUAGE) ;
fragment SYM_LANGUAGE : 'language' ;
CONCEPT_CODE     : '[' ~[\]\n]* ']' ;
EOL_C            : EOL -> channel(HIDDEN) ;

// ------------------- MODE: language section --------------------
mode LANGUAGE;
DESCRIPTION_HEADER       : SYM_DESCRIPTION WS? EOL -> mode (DESCRIPTION) ;
ODIN_LINE                : NON_EOL* EOL ;
fragment SYM_DESCRIPTION : 'description' ;
fragment NON_EOL         : ~'\n' ;

// ------------------- MODE: description section --------------------
mode DESCRIPTION ;
DEFINITION_HEADER        : SYM_DEFINITION WS? EOL -> mode (DEFINITION) ;
fragment SYM_DEFINITION  : 'definition' ;
ODIN_LINE_DESC           : NON_EOL* EOL -> type (ODIN_LINE) ;

// ------------------- MODE: definition section --------------------
mode DEFINITION ;
INVARIANT_HEADER         : SYM_INVARIANT WS? EOL -> mode (INVARIANT) ;
ONTOLOGY_HEADER          : SYM_ONTOLOGY WS? EOL -> mode (ONTOLOGY) ;
CADL_LINE                : NON_EOL* EOL ;
fragment SYM_INVARIANT   : 'invariant' | 'rules' ;
fragment SYM_ONTOLOGY    : 'ontology' | 'terminology' ;

// ------------------- MODE: invariant section --------------------
mode INVARIANT ;
ONTOLOGY_HEADER2         : SYM_ONTOLOGY WS? EOL -> mode (ONTOLOGY), type (ONTOLOGY_HEADER) ;
INVARIANT_LINE           : NON_EOL* EOL ;

// ------------------- MODE: ontology section --------------------
// allow for a final line with no EOL
mode ONTOLOGY;
ODIN_LINE_ONT            : ( NON_EOL* EOL | NON_EOL+ ) -> type (ODIN_LINE) ;
