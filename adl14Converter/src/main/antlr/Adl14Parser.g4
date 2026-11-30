//
//  description: Antlr4 parser for the top level of ADL 1.4 archetypes, modelled on Adl2Parser:
//               the text of each section is passed to the parser of its sub-language.
//

parser grammar Adl14Parser;
options { tokenVocab=Adl14Lexer; }

adlObject: archetype EOF ;

archetype:
    SYM_ARCHETYPE metaData? archetypeId
    specializeSection?
    conceptSection
    languageSection
    descriptionSection
    definitionSection
    invariantSection?
    ontologySection
    ;

archetypeId: ARCHETYPE_HRID | ARCHETYPE_REF ;

metaData: METADATA_START metaDataItem ( ';' metaDataItem )* METADATA_END ;

metaDataItem:
      metaDataValueItem
    | metaDataFlag
    ;

metaDataValueItem : ALPHANUM_ID '=' metaDataItemValue ;
metaDataFlag : ALPHANUM_ID ;

metaDataItemValue : ARCHETYPE_HRID | GUID | VERSION_ID | ALPHANUM_ID | OID ;

specializeSection  : SPECIALIZE_HEADER ( ARCHETYPE_HRID | ARCHETYPE_REF ) ;
conceptSection     : CONCEPT_HEADER CONCEPT_CODE ;
languageSection    : LANGUAGE_HEADER odinText ;
descriptionSection : DESCRIPTION_HEADER odinText ;
definitionSection  : DEFINITION_HEADER cadlText ;
invariantSection   : INVARIANT_HEADER invariantText? ;
ontologySection    : ONTOLOGY_HEADER odinText ;

odinText      : ODIN_LINE+ ;
cadlText      : CADL_LINE+ ;
invariantText : INVARIANT_LINE+ ;
