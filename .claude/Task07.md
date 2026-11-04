# Objective

Further ADL Workbench conversion - serialisation.

## Detailed Requirement

The aim of this task is to implement serialisation of archetypes and templates. Initially, we will implement ADL2 syntax. The interface will be defined on the ArchLibArchetype, ArchLibTemplate etc classes. It can be simpler than in the Eiffel original. We do not need 'serialisation profiles'.

### ADL2 Syntax

Generating ADL2 will need a serialiser for the CADL2 part (i.e. definition) of the archetype, a small amount of custom code to serialise the top part of the archetype (meta-data), as well as an ODIN outputter. 

The class AchetypeAdl2Serialiser (already created) will be used for this (plus helper classes as needed). It will use the class Cadl2SyntaxSerialiser to serialise archetype.definition to CADL2 (aka .cdl) syntax.

Add needed SYM_XX and other serialisation-related definitions to Adl2SyntaxDefinitions.

#### ODIN sections

The strategy to use to generate the ODIN parts may be done from the in-memory objects. In the original Eiffel is is done by transforming the in-memory objects like ArchetypeTerminology and the parts of ResourceDescription to an in-memory DOM tree ('DT' in Eiffel), for which there is a generic ODIN serialiser. It may be better to just do it with custom code for each object, because ODIN is obsolete, and more generic code won't be used in the future.

#### Cadl2SyntaxSerialiser

This is derived from the Eiffel original CADL_SYNTAX_SERIALISER (/home/thomas/openEHR/tools/adl-tools/components/adl_compiler/src/syntax/cadl/serialiser).

It inherits from the interface AnySerialiser, derived/simplified from ANY_SERIALISER. I have created a placeholder version, including unimplemented functions symbol() and formatitem(). These should use MutableMaps that map symbol and format codes to literals. The maps need are in the Eiffel class NATIVE_CADL_SERIALISATION_PROFILE and NATIVE_SERIALISATION_PROFILE. These maps can be recreated inside Cadl2SyntaxSerialiser - make them abstract in AnySerialiser. Define the SYM_XXX constants in the class Adl2SyntaxDefinitions (already created, but empty). The FMT_XX constants can be defined in AnySerialiser for now.

In converting the CADL_SYNTAX_SERIALISER code, retain the symbol() and formatItem() calls, using the above tables. The apply_style() calls can be retained, you will see I hae made it a null call in AnySerialiser.

Cadl2SyntaxSerialiser also inherits from CVisitor, derived from C_VISITOR. Some of the original code remains to be converted there.

#### Rules

We will implement rules serialisation in a later step. It can be left out for now.

#### Templates with overlays

A template with overlays is a 'source form', aka differential archetype. So the differential serialised form needs to include the overlays. Note that each overlay is preceded by a long dashed line (i.e. a comment line).

#### RM Multiplicities

This needs to be supported in ArchLibTemplate.serialiseOptAdl2() and the CADL serialisation stage as a switch. It might even be used for normal archetypes at some point.

#### Comments

Comment output: the Eiffel serialiser used to write comments ("-- xxxx") after certain lines of CADL in the definition. This is no longer needed. However, please convert the Archetype.annotatedPath anyway, because it will be needed later.

#### Performing serialisation

ADL Serialisation is launched from ArchLibArchetype.serialiseDifferentialAdl2(), which calls AchetypeAdl2Serialiser.serialise(). A serialiseFlatAdl2() also needs to be implemented, that does the same but with the flat archetype. AchetypeAdl2Serialiser.serialise() does the work.

For creating a serialised OPT2, we need ArchLibTemplate.serialiseOptAdl2().

## Testing

First, create a test that successfully serialises just an archetype definition (i.e. the Cadl2 syntax part) and compares it to the original definition.cdl file in the file system. Other than whitespace, they should match.

Then test full archetype serialisation.

Finally, OPT serialisation.

Rountrip comparison strategy: strip comments from original; also strip whitespace from original, or else make any whitespace match any other whitespace.

Obviously the real serialised forms of archetypes and templates should be readable and use whitespace as it is used in the originals, or very close.

Good test archetypes are:
* CKM openEHR-EHR-EVALUATION.problem_diagnosis (in /home/thomas/openEHR/openEHR-CKM/adl2/local/archetypes/entry/evaluation)
* any specialised openEHR-EHR-CLUSTER.exam-xxx archetype e.g. openEHR-EHR-CLUSTER.exam-inspection-cervix.v0.0.1-alpha (/home/thomas/openEHR/openEHR-CKM/adl2/local/archetypes/cluster), since it will exercised flattening
* the openEHR-EHR-COMPOSITION.t_clinical_info_ds_sf.v1.0.0 template in  /home/thomas/Splash/splashlang/splash-archetypes/adl2/template/templates

