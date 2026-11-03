# Objective

Further ADL Workbench conversion - ADL2 templates, overlays and operational templates.

## Detailed Requirement

The goal is for adls files that contain templates (keyword 'template' instead of 'archetype' on line 1) are supported. Example templates can be found at /home/thomas/Splash/splashlang/splash-archetypes/adl2/template/templates.

They need to be parsed by the Adl2Shredder, similar to archetypes. This will require further implementation in Adl2ShredderListener.enterTemplate() and also enterTemplateOverlay(). The latter will need to instantiate a new Adl2ShredderListener each time, since an 'overlay' is a small archetype. The result of shredding a template is as for an archetype with the following changes:

* in he shredded area for an archetype (i.e. in a directory named after the archetype, minus version info), there will be a new sub-directory overlays/, and beneath that will be the same substructure as for an archetype, except no 'language.json' or 'description' directory. So the overall structure for a template will be something like this:

<archetype id root (no version info)>/
    +--- v0/
    |     ...
    |
    +--- v1/
          +--- id                                   # full id for quick access
          +--- metadata.json                        # metadata from top of file
          +--- model/
          |     +--- definition.cdl                 # main definition part, in 'cadl2' syntax
          |     +--- rules.el                       # optional; rule in EL or BEL syntax
          |
          +--- languages.json
          |
          +--- description/
          |     +--- description.json
          |     +--- details/
          |             +--- en.json
          |             +--- jp.json
          |             +--- etc
          |
          +--- terminology/
          |     +--- term_definitions/
          |     |       +--- en.json
          |     |       +--- jp.json
          |     |       +--- etc
          |     |
          |     +--- term_bindings/
          |     |       +--- snomed.json
          |     |       +--- loinc.json
          |     |       +--- etc
          |     |
          |     +--- value_sets.json
          |
          +--- annotations.json
          |
          +--- overlays/
                |
                +---<overlay 1 id root (no version info)>/
                |       +--- v1/
                |             +--- id
                |             +--- metadata.json
                |             +--- model/
                |             |     +--- definition.cdl
                |             |     +--- rules.el
                |             |
                |             +--- terminology/
                |                   +--- term_definitions/
                |                   |       +--- en.json
                |                   |       +--- jp.json
                |                   |       +--- etc
                |                   |
                |                   +--- term_bindings/
                |                   |       +--- snomed.json
                |                   |       +--- loinc.json
                |                   |       +--- etc
                |                   |
                |                   +--- value_sets.json
                |              
                |
                +---<overlay 2 id root>/
                        +--- v1/
                              +--- etc

* once a template is shredded, it needs to be materialised, as for an archetype. We will need the metatype classes Template, TemplateOverlay, and OperationalTemplate, converted from the Eiffel originals, (see in /home/thomas/openEHR/tools/adl-tools/libraries/openehr/src/am/archetype) which are very simple.

We also need the types ArchLibTemplate and ArchLibTemplateOverlay to be converted (originals in /home/thomas/openEHR/tools/adl-tools/components/archetype_repository/src/library).

Validation will required the AOM_PHASE_4_VALIDTOR to be converted (to sAmmPhase4Validator).

Lastly, we need the TemplateFlattener class (original in /home/thomas/openEHR/tools/adl-tools/components/adl_compiler/src/comparator), ad also RmFlattener.

As for the ArchLibXxx classes already converted, we will leave serialisation to the next phase, since it will be handled differently from the Eiffel approach.

The end point of this task is for an in-memory OperationalTemplate to be correctly constructed.

## Unit Tests

Use the templates in the /home/thomas/Splash/splashlang/splash-archetypes/adl2/template library area as the basis for tests. 





