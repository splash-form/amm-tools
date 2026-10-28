# Objective

Augment the archetype shredder and materializer to materialize a full archetype from thhe shredded file representation.

# Detailed Requirement

## Design concept

We go beyond the materialisation of the non-model parts of an archetyped, demonstrated in the test case SectionMaterialzerTest, to materialize a full archetype, including the model syntax files under /model, from an archetype's shredded file area.

## Development approach

There is a new class ArchetypeMaterializer, whose constructor should take a path (or File) of the root of a shredded archetype file hierarchy. This class performs the same work as the test case SectionMaterializerTest, and also performs parsing of the model files, as follows.

It handles the definition.cdl file using the classes Cadl2Reader (from bmm-tools :elParser) and Adl2Cadl2Listener (already created in amm-tools :ammParser) to perform the initial parse to obtain a CRootObjectContext, i.e. the Antlr4 AST (dealing with errors on the way). If a successful parse is achieved, an instance of Cadl2BuilderVisitor (initial version created) is used to perform the Antlr4 AST -> Amm classes transform, in a similar way to how the BmmClassBuilderVisitor class is used to do the transform from AST -> BmmClass.

Once this is in place and works, we will perform further code conversion from the Eiffel original code of ArchLibArchetype and related classes, to perform the relevant compilation steps resulting in a fully parsed archetype.

## Strategy 

Steps as follows.

1. review the existing code in the :awb and :ammParser modules.
2. provide a proposal for me to review; including questions, unknowns
3. I will review and provide any adjustments needed
4. Commence development

## Unit tests

Create a unit test that materializes two archetypes, including the openEHR-EHR-OBSERVATION.blood_pressure archetype.





