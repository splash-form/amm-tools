package org.splashform.aom2.common

/**
 * Message templates for archetype compilation errors and warnings, keyed by language, then by
 * error code (e.g. `VCARM`). Converted from the generated Eiffel `ADL_MESSAGES_DB` (itself built
 * from the `apps/resources/messages` text files); only the codes this toolchain can currently
 * raise are included.
 *
 * Templates use the Eiffel positional-argument convention `$1`, `$2`, ..., substituted by
 * [message]. The language table is the hook for future translation: add a `"de"`, `"fr"`, ...
 * entry keyed by the same codes, and set [currentLanguage].
 *
 * Codes not in the Eiffel original (none in the VXXX/WXXX openEHR specification series) are
 * marked as such where defined.
 */
object AdlMessages {

    // ---------------- Definitions ----------------

    const val DEFAULT_LANGUAGE: String = "en"

    // ---------------- Access ----------------

    /** Language in which [message] produces text; falls back to [DEFAULT_LANGUAGE] per code. */
    var currentLanguage: String = DEFAULT_LANGUAGE

    /** True if a template for [code] exists in [DEFAULT_LANGUAGE]. */
    fun hasMessage(code: String): Boolean = messages.getValue(DEFAULT_LANGUAGE).containsKey(code)

    /**
     * Message text for [code] in [currentLanguage], with `$1`..`$n` replaced by [args] in order,
     * followed by the code in brackets, e.g. `"... not among flat set of properties in reference model [VCARM]"`.
     */
    fun message(code: String, vararg args: Any?): String {
        val template = messages[currentLanguage]?.get(code)
            ?: messages.getValue(DEFAULT_LANGUAGE)[code]
            ?: return "(unknown message code $code; args = ${args.joinToString()}) [$code]"
        var result = template
        // substitute highest-numbered placeholders first, so that "$1" doesn't clobber "$10"
        for (i in args.indices.reversed()) {
            result = result.replace("$${i + 1}", args[i]?.toString() ?: "")
        }
        return "$result [$code]"
    }

    // ---------------- Implementation ----------------

    private val messages: Map<String, Map<String, String>> = mapOf(
        DEFAULT_LANGUAGE to mapOf(
            // ---- compiler-level ----
            "compile_e1" to "specialisation parent $1 failed to validate",
            "compile_e2" to "component artifact $1 failed to validate",
            "validate_e3" to "archetype id in descriptor $1 does not match id at top of file $2",
            "compile_exception" to "EXCEPTION in build of archetype $1; details = $2",
            "compiler_unexpected_error" to "Location: $1",
            "VINH" to "Inheritance loop detected: supplier $1 inherits current archetype",

            // ---- materialisation (not in Eiffel original) ----
            "materialise_e1" to "failed to read shredded file $1: $2",
            "materialise_e2" to "syntax error in $1: $2",
            "materialise_e3" to "no reference model found for archetype id $1",

            // ---- metadata, language, description ----
            "VARAV" to "invalid adl_version $1; must be a valid 3-part numeric version identifier",
            "VARRV" to "invalid rm_release $1; must be a valid 3-part numeric version identifier",
            "VOLT" to "original language $1 not defined in terminology",
            "VOTM" to "translations for $1 defined in the description / translations section but missing in the term_definition section",
            // not in Eiffel original: shredded form keeps description details per language file
            "VRANP1" to "annotation in language $1 has invalid archetype path $2",
            "VRANP2" to "annotation in language $1 has invalid reference model path $2",
            "VDLM" to "description details missing for language(s) $1 declared in language section",
            // not in Eiffel original: descriptive texts
            "VTTE" to "term $1 has empty text in language $2",
            "VDTE" to "$1 is empty in language $2 in non-draft version $3",
            "WDTE" to "$1 is empty in language $2",

            // ---- phase 1: basics ----
            "VARDT" to "archetype id type $1 does not match type $2 in definition section",
            "VARCN" to "invalid root object node_id (concept code) $1; should follow regex pattern $2",
            "STCNT" to "Syntax error: terminology not specified",
            "VACSD" to "specialisation depth of concept code $1 not consistent with specialisation depth of parent archetype $2",
            "VACSDtop" to "specialisation depth of concept code $1 not consistent with specialisation depth 0 of archetype",
            "VALC" to "specialised archetype languages ($1) invalid - should be same as or a subset of those in flat parent ($2)",

            // ---- phase 1: structure, slots, suppliers ----
            "VDIFV" to "differential path $1 not allowed in non-specialised archetype",
            "VDIFP1" to "differential path $1 should have corresponding node in flat parent at $2 but doesn't",
            "VDIFP2" to "differential path $1 not legal with respect to RM",
            "VDIFP3" to "differential path $1 does not exist at specialisation level of flat parent",
            "VDSEV1" to "'exclude' constraint of slot of RM type $1 at path $2 invalid; exclude must be either empty or not match 'any' when 'include' matches 'any'",
            "VDSEV2" to "'exclude' constraint of slot of RM type $1 at path $2 invalid; exclude must be either empty or match 'any' when 'include' matches non-'any'",
            "VARXRA" to "external reference at $1 specifies archetype $2 that doesn't exist in current repository",
            "VARXTV" to "external reference at $1 has RM type $2 that does not conform to RM type $3 of slot or attribute in flat parent",

            // ---- phase 1: terminology ----
            "VATCV" to "Invalid id-code $1 found in terminology definitions; code format must follow regex $2",
            "VTSD" to "code $1 in terminology has different specialisation level than archetype",
            "VTLC" to "code $1 in terminology not present in language $2",
            "VTPIOV" to "template $1 overlay $2 has no valid parent and can't be added to library",
            "VTPL" to "template $1 filler $2 does not contain language $3 and cannot be included.",
            "duplicate_template_overlay_id_err_msg" to "Template overlay id $1 in template $2 already exists in template $3",
            "VATID" to "node id-code $1 at path $2 not defined in flat terminology",
            "VATCD" to "code $1 specialisation depth greater than that of archetype $2",
            "VATDF" to "value code $1 referenced in definition at path $2 not defined in flat terminology",
            "VACDF" to "value-set id code $1 referenced in definition at path $2 not defined in terminology",
            "VATDA" to "assumed value code $1 not included in value set $2 of constraint at path $3",
            "VTVSID" to "value set identifier code $1 referenced in value-sets section not defined in terminology",
            "VTVSMD" to "value set member code $1 referenced in value-sets section not defined in flat terminology",
            "VTVSUQ" to "value set member code $1 not unique in value set with id $2",
            "VTTBK" to "term binding key $1 must either be valid term code or valid path in flat archetype",
            "VETDF" to "External code $1 not found in terminology $2",
            "WETDF" to "External term $1 not verified; terminology $2 unavailable",
            "WOUC" to "code $1 in terminology not used in archetype definition",

            // ---- phase 2: reference model ----
            "VUNP" to "C_COMPLEX_OBJECT_PROXY path $1 not found in archetype",
            "VRRLPRM" to "Path $1 matched by archetype but tail extension $2 not found in RM for type $3",
            "VRRLPAR" to "Path $1 in rule not matched by any path in archetype",
            "VCORM" to "type name '$1' at object node at $2 not known in reference model",
            "VCORMT" to "type '$1' of object node at $2 not does not conform to type '$3' of $4.$5 in reference model",
            "VCORMENV" to "type '$1' of object node at $2 conformance to enumeration type $3 of $4.$5 in reference model possible, but value $6 not in enumeration",
            "VCORMEN" to "type '$1' of object node at $2 does not conform to enumeration type $3 of $4.$5",
            "VCORMENU" to "type '$1' of object node at $2 and enumeration type $3 of $4.$5 not supported",
            "ICORMTS" to "type '$1' of object node at $2 not does not conform to type $3 of $4.$5 in reference model but substitution allowed",
            "VCARM" to "attribute name '$1' in object node at $2 (type=$3) not among flat set of properties in reference model",
            "WCAEX" to "attribute '$1' in object node at $2 existence $3 same as in reference model",
            "VCAEX" to "attribute '$1' in object node at $2 existence $3 does not conform to existence $4 in reference model",
            "VCACA" to "attribute '$1' in object node at $2 cardinality $3 does not conform to cardinality $4 in reference model",
            "WCACA" to "attribute '$1' in object node at $2 cardinality $3 same as in reference model",
            "VCAMm" to "container attribute at path $1 with cardinality $2 does not conform to attribute in reference model, which is single-valued",
            "VCAMs" to "single-valued attribute at path $1 cardinality does not conform to cardinality $2 of container attribute in reference model",
            "WCARMC" to "attribute name '$1' in object node at $2 (type=$3) is a computed property in reference model",
            "VCATU" to "cADL object duplicate attribute '$1'",
            "VCSTR" to "unknown constraint strength '$1' (one of preferred, extensible, example)",
            // not in Eiffel original (whose parser fails on a precondition instead)
            "VTPLC" to "tuple constraint $1 on object node $2: tuple $3 has $4 value(s), but the tuple has $5 attribute(s)",
            // default values (_default = (json) {...}): JSON
            "VDFJF" to "default value: unknown format '$1' (only json is supported)",
            "VDFJK" to "default value: key \"$1\" repeated in a JSON object",
            "VDFJL" to "default value: $1 is not valid JSON ($2)",
            // default values: reference model
            "VDFDU" to "object node $1: two default values at path '$2'",
            "VDFPA" to "object node $1: default value path $2 is not a path of the archetype (a default value is only allowed for what the archetype constrains)",
            "VDFTO" to "default value of object node $1 at $2: type $3 is not that of an object of the attribute ($4)",
            "VDFTU" to "default value of object node $1 at $2: type '$3' unknown in reference model",
            "VDFTC" to "default value of object node $1 at $2: type '$3' does not conform to type $4",
            "VDFAB" to "default value of object node $1 at $2: type $3 is abstract, so the value needs a \"_type\"",
            "VDFAN" to "default value of object node $1 at $2: '$3' is not a property of type $4 in reference model",
            "VDFMA" to "default value of object node $1 at $2: mandatory property '$3' of type $4 missing",
            "VDFNU" to "default value of object node $1 at $2: null for mandatory property",
            "VDFVT" to "default value of object node $1 at $2: $3 expected for type $4, not $5",

            // ---- phase 2: specialisation ----
            "VSAM1" to "attribute at path $1 is single-valued but is defined as multiply-valued in flat parent",
            "VSAM2" to "attribute at path $1 is multiply-valued but is defined as single-valued in flat parent",
            "VSANCE" to "attribute at path $1 existence $2 does not conform to parent $3 existence $4",
            "VSANCC" to "attribute at path $1 cardinality $2 does not conform to parent $3 cardinality $4",
            "VARXS" to "slot filler at $1 specifies archetype id $2 that does not conform to flat parent slot constraint",
            "VARXR" to "slot filler at $1 specifies archetype $2 that matches slot but doesn't exist in current repository, or has non-existent ancestor",
            "VARXID" to "node id $1 of slot filler at $2 must be specialisation of corresponding ARCHETYPE slot node id $3 in flat parent",
            "VDSSID" to "slot node with node id $1 at $2 redefining slot node (id = $3) must have identical node id",
            "VARXAV" to "external reference at $1 specifies archetype $2 that is not a descendant of archetype $3 mentioned in matching parent node",
            "VSUNT" to "node at path $1 AOM type $2 does not conform to node at parent path $3 AOM type $4",
            "VSONT" to "$1 object node at path $2 (AOM type $3) does not conform to $4 node at parent path $5 (AOM type $6)",
            "VSONCT" to "object node at path $1 (RM type $2) does not conform to node at parent path $3 RM type $4",
            "VSONCO" to "object node at path $1 occurrences $2 does not conform to node at parent path $3 occurrences $4",
            "VSONI" to "$1 object node at path $2 node identifier does not conform to $3 node at parent path $4",
            "VPOV" to "$1 object node at path $2 leaf value redefinition $3 does not conform to $4 in $5 node at parent path $6",
            "VUNK" to "$1 object node at path $2 does not conform to $3 node at parent path $4 (unknown reason)",
            "VSONCOm" to "object node at path $1 in specialisation group whose collective occurrences $2 does not conform to node at parent path $3 occurrences $4",
            "VSSM" to "node at path $1 has order marker referring to non-existent sibling node $2",
            "VTPNC" to "$1 object node at path $2 tuple constraint $3 does not conform to counterpart at path $4 in parent",
            "VTPIN" to "$1 object node at path $2 has tuple constraint $3 that includes non-tuple constrained attribute '$4' in parent at path $5",
            "VSONPT" to "object node at path $1 prohibited occurrences (i.e. {0}) not allowed on a node with AOM type $2 that redefines node in the flat parent of different AOM type $3",
            "VSONPI" to "object node at path $1 with prohibited occurrences (i.e. {0}) must have identical id-code $2 to node being redefined",
            "VSONIN" to "object node identifier $1 (RM type $2) at path $3 should have corresponding node in flat parent at $4 but doesn't",
            "VSONPO" to "object node at path $1 prohibited occurrences (i.e. {0}) not allowed on a node that does not redefine a node in the flat parent",

            // ---- comparator, ADL 1.4 mode (not in Eiffel original) ----
            "compare_e1" to "object node $1 of the flat parent is not in the child, nor redefined there (removed after the child was forked from the parent)",
            "compare_e2" to "attribute $1 of the flat parent is not in the child (removed after the child was forked from the parent)",
            "compare_e3" to "language(s) $1 of the child not in the parent $2 (translations added to the child only)",

            // ---- phase 3 (flat) validation ----
            "VACMCO" to "for multiply-valued attribute '$1', minimum object count $2 must be less than cardinality upper limit $3 (it must be possible for at least one instance of one optional child object and one instance of every mandatory child object to contained in cardinality)",
            "WACMCL" to "for multiply-valued attribute '$1' sum of occurrences lower bounds $2 must be less than cardinality upper limit $3"
        )
    )
}