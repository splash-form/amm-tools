# Default values in ADL 2 syntax (alternative to Task18's JSON)

The JSON implementation of default values (Task18) is on the branch `task18-default-values`, tagged `json-default-values`, in bmm-tools, amm-tools and archetypes-reference. This is a simpler alternative: default values in ordinary cADL syntax, and held in the AOM in the existing constraint classes.

## The idea (2026-12-02)

**Primitive defaults:** `; = value` after the constraint of a primitive object, after any assumed value:

    magnitude matches {|0.0..<1000.0|; = 50.0}
    defining_code matches {[ac1; at5; = at6]}

**Complex defaults:** a `.default matches {...}` block after an object's block, in which each attribute has a single value, or an object (with its RM type) of attributes with single values:

    DV_ORDINAL[id9000] matches {
        [value, symbol] matches {
            [{1}, {[at5]}],
            [{2}, {[at6]}]
        }
    }.default matches {
        value matches {2}
        symbol matches {[at6]}
    }

The grammar is reduced to these shapes. The other way would be to allow full cADL in a `.default` block, and check in the builder that it has these shapes. The reduced grammar is better: the parser then rejects the other shapes (e.g. a range where a single value is expected), and the builder has less to check.

## Review of the grammar (bmm-tools, uncommitted on `main`)

The changes are in `Cadl2Lexer` (`SYM_DEFAULT: '.default'`), `Cadl2Parser` (`defaultBlock`) and `Cadl2PrimitiveConstraintsParser` (`default...Value` for each primitive type). They generate without errors or warnings, for cADL and EL.

Tested with the generated parser:
- **Sample 1** (primitive defaults) parses.
- **Sample 2** (the `.default` block) does not:
  - `defaultAttributes: rmAttributeId SYM_MATCHES defaultObject`, then `defaultObject: rmTypeId SYM_MATCHES defaultAttributes`. These recurse without end, and allow only one attribute per block.
  - There is no `{ value }` form, so `value matches {2}` gets "expecting UC_ID".
- **`[ac1; = at6]`** is rejected: the terminology default is only allowed after an assumed value (`[ac1; at5; = at6]`).
- **`defaultTimeValue`** takes `timeValues` (a list), where the others take a single value.
- **An object with only a default** (a template changing only the default) is not possible: `.default` must follow a `matches {...}` block of attributes.

**Corrected version**, tested on a copy (both samples parse, as do a nested object with an external code, `[ac1; = at6]`, `[ac1; at5; = at6]`, a duration default, and an object with only a default; a range in a `.default` block is rejected):

    // Cadl2Parser.g4
    cRegularObject:
          cObjectType defaultBlock        // an object with only a default (e.g. in a template)
        | cComplexObject
        | ...
        ;

    defaultBlock: SYM_DEFAULT SYM_MATCHES '{' defaultAttribute+ '}' ;
    defaultAttribute: rmAttributeId SYM_MATCHES '{' ( primitiveValue | defaultObject ) '}' ;
    defaultObject: rmTypeId SYM_MATCHES '{' defaultAttribute+ '}' ;

    // Cadl2PrimitiveConstraintsParser.g4
    cTerminologyCode: '[' ( AC_CODE ( ';' AT_CODE )? defaultTerminologyValue? | AT_CODE ) ']' ;
    defaultTimeValue: ';' '=' timeValue ;

`primitiveValue` (`PrimitiveValuesParser`) gives strings, numbers, booleans, characters, dates, times, durations and term codes. Term codes cover `[at6]` and qualified ones (`[SNOMED-CT::43741000]`).

Points to note:
- `.default` becomes a token in EL and BMML too (they import the cADL lexer), so `x.default` there would not be a feature call. Neither BMM repository has a feature named `default`.
- The primitive default rules are also reachable inside tuples (`[{1; = 2}, ...]`). The builder should reject them there.
- Lists (container attributes, e.g. `DV_TEXT.mappings`) can't be given in a `.default` block. That's fine for the defaults in the Karolinska `.oet` and `.t.json` templates.

## Complexity

**AOM:**
- Primitive defaults follow the assumed values, which every primitive class already has: `assumedValue`, `validValue(value)` (the value within the constraint), copying, and `asString`. A `defaultValue` is added the same way to `CBoolean`, `CString`, `CTerminologyCode`, `COrdered` (`CInteger`, `CReal`) and the temporal classes.
- A complex default is a `CComplexObject` tree (`CComplexObject.defaultObject`, or on `CDefinedObject`), whose attributes hold single-valued `CPrimitiveObject`s or nested `CComplexObject`s. No new value model, and no kotlinx JSON.
- The default tree is not part of the definition: it is not in the path map, and not visited by the constraint visitors (path computation, validation of the definition), except where asked for.

**Builder** (`Cadl2BuilderVisitor`):
- Primitive defaults: one line each, as for assumed values (`ctx.defaultIntegerValue()?.let { ... }`), plus a `validValue` check: VDFV, "default value not allowed by the constraint".
- Complex defaults: a small recursive build of `defaultAttribute`/`defaultObject` into a `CComplexObject`. It reuses the primitive value parsing (`parseInt`, `unquoteString`...) and the RM attribute checks already used for attributes (VCARM: the attribute is a property of the RM type; single vs container). The RM type of a `defaultObject` must conform to that of the property (as VCORMT).
- What the JSON version needed and this doesn't:
  - `CadlJsonBuilder`, with the JSON checks (duplicate keys, booleans, escapes);
  - the `_type` handling;
  - `DefaultValueValidator`'s RM walk;
  - the pinned paths, their placement in flat forms, and phase 3 checks.

  A default is always on the object it's for, which the archetype constrains.

**Validation, new:**
- Each value of a `.default` block allowed by the object's own constraint on the same attribute. For example, `value 2` and `symbol [at6]` must be a row of the tuple, and a code must be in its value set. This is the phase 2 check that the JSON version had not done yet. Here, the constraint objects are of the same kind as the default ones, so `validValue` serves for the primitives.
- Mandatory RM properties: does a `.default` block have to give a complete instance (e.g. `DV_CODED_TEXT` both `value` and `defining_code`)? Or can the defaults of its primitive objects complete it? **(decision)**

**Serialiser:**
- `; = value` is one more line in each primitive `asString`, after the assumed value.
- `.default matches {...}` is the existing serialisation of a `CComplexObject` tree, with single values.

**DTOs:**
- a `default_value` on each primitive DTO, as for `assumed_value`;
- a `default_object` (`CComplexObjectDto`) on `C_complex_object` and `C_archetype_root`.

**Shredder and ADL 1.4 codes:** nothing to do. `[at6]` and `; = at6` are codes outside strings, so `Adl14CodeConverter` and `Adl14CodeRestorer` already convert and restore them. The JSON version needed a special case for `"code_string"`.

**Flattener:**
- a child's primitive default replaces the parent's (on the primitive object's overlay);
- a child's `.default` block replaces the parent's whole.
- No placement step.

**Comparator:** a default the same as the parent's is removed (comparing `asString`); an object whose only change is its default is kept.

**OPT:** kept with the objects.

**AWB:** the primitive defaults show in the constraint column through `asString`; a `.default` block as a node, or in the constraint column.

**Converters:**
- OET `default` (Task17) and `.t.json` `defaultValue` both map to these forms. For example:
  - `DV_TEXT`: `.default matches { value matches {"Snus"} }`
  - `DV_CODED_TEXT`: `defining_code matches {[ac1; = at54]}`, or a `.default` block with an external code
  - `DV_QUANTITY`: `magnitude matches {...; = 0}`, or a `.default` block
  - `DV_DURATION`: `value matches {...; = P14D}`
- The empty `DV_IDENTIFIER {}` defaults are dropped.

**Overall:** less code than the JSON version, and more of it reuse. The bulk is plumbing the primitive defaults through the eight primitive classes, their DTOs and the builder, alongside the assumed values. In the JSON version, the bulk was new machinery: the JSON builder, the RM walker, the path placement and the code conversion special case.

## Decisions to take

1. Adopt the corrected grammar above, or a variant?
2. Must a `.default` block give a complete RM instance (all mandatory properties)?
3. Precedence between a primitive default and a `.default` block that gives the same attribute (e.g. `magnitude matches {...; = 50}` and `.default matches { magnitude matches {60} }`): an error, or does one win?
4. Primitive defaults in tuples: an error (VDFV), or allowed, each row's primitive giving its own default?

## Decisions (2026-12-02)

1. **Grammar:** the user's version, with the corrections:
   - `cTerminologyCode: '[' ( AC_CODE assumedTerminologyValue? defaultTerminologyValue? | AT_CODE ) ']'`, so `[ac1; = at6]` and `[ac1; at5; = at6]` are both allowed;
   - an object with only a default: `TYPE[id] matches {}.default matches {...}` (an alternative of `cRegularObject`);
   - `defaultBlock`, `defaultAttribute`, `defaultObject` as proposed.
2. **Incomplete defaults:** a `.default` block need not give a complete instance: the defaults of the primitive objects of the object may complete it.
3. **Both kinds on one attribute:** a primitive default and a `.default` block value for the same attribute is an error (VDFCF).
4. **Tuples:** no defaults in tuples (VDFTP).

## Implementation (2026-12-02)

**AOM:**
- `defaultValue` beside `assumedValue` in `CBoolean`, `CString`, `CTerminologyCode`, `COrdered` (`CInteger`, `CReal`) and `CTemporal`; copied, and written in `asString` as `; = value`.
- `CPrimitiveObject.hasDefaultValue` and `defaultValueText`, for the code handling all kinds alike.
- `CComplexObject.defaultObject`: the `.default` block, a `CComplexObject` tree of single-valued constraints, not part of the definition; copied, and replaced by a child's in flattening (`overlayDefault`).
- `Archetype.defaultObjects` lists them.
- `valueCodesIndex` includes the defaults of terminology codes, so a code used only as a default is used.
- A primitive redefinition with the same value constraint and a different default conforms (`CPrimitiveObject.cConformsTo`): the redefinition of only a default.

**Builder** (`Cadl2BuilderVisitor`):
- the primitive defaults, as the assumed values, and the assumed terminology value from its new rule;
- `.default` blocks (`buildDefaultBlock`): an integer given for a real property is a real; a container attribute is an error (VDFCN), as is a repeated one (VCATU);
- defaults in tuples are an error (VDFTP).

**Validation:**
- Post-parse: the term codes of the default trees are mapped as those of the definition.
- Phase 2: the RM checks of the definition (VCARM, VCORMT) are run on the default trees. Their paths in messages are those in the default tree (e.g. `/value`).
- Phase 3, on the flat form, with value sets expanded and inherited constraints:
  - a primitive default must be allowed by its constraint (VDFV);
  - each value of a `.default` block must be allowed by the object's constraint on that attribute, and its values of a tuple's attributes must be a row (VDFV);
  - an attribute may not have both kinds of default (VDFCF).

**Serialiser:** primitive defaults through `asString`; `}.default matches {...}` after an object's block, and `matches {}.default matches {...}` for an object with only a default.

**DTOs:** `default_value` on the primitive DTOs, `default_object` on `C_complex_object` and `C_archetype_root`. `Adl14CodeRestorer` restores the codes of `default_value` and `default_object` in DTO JSON.

**ADL 1.4 codes:** nothing new in `Adl14CodeConverter` or the restorer's ADL text path: `; = at0054` and `{[at0006]}` are converted and restored as other codes.

**Flattener, comparator, OPT:**
- A child's primitive object replaces the parent's, default included. A child's `.default` block replaces the parent's.
- The comparator removes a `.default` block the same as the parent's, and keeps an object whose only change is its default.
- The OPT builder gives a `use_archetype` node the default of its archetype's root, unless it has its own.

**AWB:** primitive defaults show in the constraint column (`asString`); a `.default` block is a node `.default` after the attributes, with its values on one line.

**Tests:**
- `DefaultValueTest`: the builder, with primitive, terminology and complex defaults, nested objects and objects with only a default, the errors, and serialisation round trips.
- `DefaultValueTemplateTest`: on the new test artefacts of `archetypes-reference`:
  - `adl2/archetypes/features/default_values/openEHR-EHR-OBSERVATION.default_values.v1.0.0.adls`;
  - `adl2/templates/openEHR-EHR-OBSERVATION.t_default_values_test.v1.0.0.adls` (PASS);
  - `adl2/templates/openEHR-EHR-OBSERVATION.t_default_values_bad.v1.0.0.adls` (FAIL: VDFCF, two VDFV).

  They are checked through differential, flat and OPT forms, ADL and DTO round trips.
- `Adl14CodeConverterTest.convertsAndRestoresTheCodesOfDefaultValues`.

**Open:**
- A root object can't have only a default (`cRootObject` is `cComplexObject | cObjectType`): accepted as is.
- In a default tree, a date or time value is held as the pattern of a `CDate`, `CTime`, `CDateTime` or `CDuration` (written back as written). Its validity against the object's constraint is not checked, as for assumed values.
- Next: the `.t.json` converter (`AdJsonTemplateConverter`, Task18), with its `defaultValue`s in these forms; malformed ones errors, as for OET.

## OET defaults (2026-12-02)

`OetConstraints.applyDefault` converts the `default` of an OET rule into a default of the data value of its node:
- `true`, `false`: of the `value` of a `DV_BOOLEAN`;
- `local::atNNNN::text`: of the `defining_code` of a `DV_CODED_TEXT`, a code of its value set (`[ac1; = at6]`);
- `T::code::text` or `T | code | text |`, of another terminology: a `.default` of a `DV_CODED_TEXT` with that text and a `CODE_PHRASE`. The `DV_CODED_TEXT` replaces a `DV_TEXT`, as for coded values;
- a text: the code of the term with that text in the value set of a `DV_CODED_TEXT`, if there is one; else of the `value` of a `DV_TEXT`.

Each goes on the primitive constraint of its attribute (`; = value`) if there is one, else in a `.default` block of the data value object.

**Problems:**
- A default that fits no data value object of the node is not converted, with a warning.
- These are errors (in the conversion log, `ERROR:`), and the default is not converted:
  - a malformed coded term (`::` but not `T::code[::text]`);
  - a local code that is not a value code of the archetype;
  - a local code not in the value set;
  - a value not allowed by its constraint.

  The template is still written.

**Karolinska:** 27 of the 74 OET defaults are converted, and none is malformed. The rest are lost with their inclusions (archetypes not found) or rules (paths not found), which the log warns about already.

**Test:** `OetDefaultsTest`, on a temporary repository: the Karolinska `translation_requirements` archetype and five OETs.
