//
//  description: Antlr4 lexer for cADL 1.4, the definition section of ADL 1.4 archetypes, based on
//               Cadl2Lexer. In addition to the cADL 2 tokens, it has a token each for:
//                - the ADL 1.4 domain type constraints (`C_DV_QUANTITY <...>` etc.), whose ODIN
//                  text is parsed in a second pass;
//                - the ADL 1.4 term code constraints (`[local::at0001, at0002; at0001]`,
//                  `[openehr::253]`), including any comments within them.
//

lexer grammar Cadl14Lexer;
import Cadl2PrimitiveConstraintsLexer, GeneralIdsLexer;

channels {
    COMMENT
}

// ------------------ lines and comments ------------------
CMT_LINE : '--' .*? EOL -> channel(COMMENT) ;
EOL      : '\r'? '\n'   -> skip ;
WS       : [ \t\r]+     -> skip ;

// ----------------------- keywords -----------------------
SYM_EXISTENCE   : 'existence' ;
SYM_OCCURRENCES : 'occurrences' ;
SYM_CARDINALITY : 'cardinality' ;
SYM_ORDERED     : 'ordered' ;
SYM_UNORDERED   : 'unordered' ;
SYM_UNIQUE      : 'unique' ;
SYM_USE_NODE    : 'use_node' ;
SYM_USE_ARCHETYPE : 'use_archetype' ;
SYM_ALLOW_ARCHETYPE : 'allow_archetype' ;
SYM_INCLUDE     : 'include' ;
SYM_EXCLUDE     : 'exclude' ;
SYM_AFTER       : 'after' ;
SYM_BEFORE      : 'before' ;
SYM_CLOSED      : 'closed' ;

SYM_MATCHES  : 'matches' | 'is_in' | '∈' ;

// ------------------ ADL 1.4 domain types ------------------
// e.g. C_DV_QUANTITY <property = <[openehr::125]> list = <...>>; the ODIN block is matched with
// its nested blocks, strings and intervals (which may contain '<' and '>')
C_DOMAIN_TYPE : 'C_' [A-Z_]+ [ \t\r\n]* ODIN_BLOCK ;
fragment ODIN_BLOCK    : '<' ( ODIN_BLOCK | ODIN_STRING | ODIN_INTERVAL | ~[<>"|] )* '>' ;
fragment ODIN_STRING   : '"' ( ~["\\] | '\\' . )* '"' ;
fragment ODIN_INTERVAL : '|' ~[|]* '|' ;

// ------------------ ADL 1.4 term code constraints ------------------
// e.g. [local::at0001, at0002; at0001], [openehr::253], [local::]; may span lines, with comments
TERM_CODE_CONSTRAINT : '[' [ \t\r\n]* TERMINOLOGY_ID_14 [ \t\r\n]* '::' ( TERM_COMMENT | ~[\]] )* ']' ;
fragment TERMINOLOGY_ID_14 : [a-zA-Z] [a-zA-Z0-9_.\-]* ( '(' ~[)\]\n]* ')' )? ;
fragment TERM_COMMENT : '--' ~[\n]* ;
