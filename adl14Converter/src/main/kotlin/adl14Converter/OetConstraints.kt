package org.splashform.adl14Converter

import org.splashform.aom2.model.archetype.AuthoredArchetype
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CAttributeTuple
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CObject
import org.splashform.aom2.model.primitive.CBoolean
import org.splashform.aom2.model.primitive.CDuration
import org.splashform.aom2.model.primitive.CInteger
import org.splashform.aom2.model.primitive.CPrimitiveObject
import org.splashform.aom2.model.primitive.CReal
import org.splashform.aom2.model.primitive.CString
import org.splashform.aom2.model.primitive.CTerminologyCode
import org.splashform.aom2.model.primitive.ConstraintStatus
import org.splashform.aom2.model.primitive.ValueInterval
import org.splashform.aom2.model.terminology.Adl2TermCodeTools
import org.splashform.aom2.model.terminology.ArchetypeTerm
import org.splashform.aom2.model.terminology.ValueSet
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.terminology.TerminologyAccess
import java.math.BigDecimal

/**
 * Applies the value constraints of OET rules ([OetConstraint], name and event constraints) to the
 * flat form of an artefact being made ([child]), as ADL 2 constraints:
 *
 *  - texts (`includedValues`) constrain the `value` of a `DV_TEXT`, `preferred` if not
 *    `limitToList`; coded terms (`T::code::rubric`) become value codes bound to the codes (a
 *    value set if several), of a `DV_CODED_TEXT` (replacing a `DV_TEXT`); `excludedValues`
 *    redefine the value set of a `DV_CODED_TEXT` as a subset, with a specialised ac-code; a
 *    terminology query becomes a value set code bound to it;
 *  - data value types (`includedTypes`) keep only the value objects of those types;
 *  - quantities: magnitudes by unit become a `[magnitude, units]` tuple (with `precision`, if
 *    any); included or excluded units restrict the units;
 *  - counts and durations: the magnitude interval, the duration pattern;
 *  - events: the allowed type (`PointInTime`: `POINT_EVENT`);
 *  - name constraints: as text constraints, on the node's `name`;
 *  - defaults (see [applyDefault]).
 *
 * New codes are made by [codes]; [legacyCode] and [valueCode] give the ADL 1.4 code of an ADL 2
 * code, and the ADL 2 value code of an ADL 1.4 code, of the archetype. Problems go to [warn];
 * errors of the template (defaults malformed or not valid) to [error].
 */
class OetConstraints(
    child: AuthoredArchetype,
    codes: Adl14Codes,
    rmModel: BmmModel,
    language: String,
    terminologyIds: Adl14TerminologyIds,
    terminologyAccess: TerminologyAccess?,
    legacyCode: (String) -> String?,
    valueCode: (String) -> String,
    warn: (String) -> Unit,
    error: (String) -> Unit
) {

    companion object {
        /** The RM types of the OET data value type names. */
        val DATA_VALUE_TYPES: Map<String, String> = mapOf(
            "Text" to "DV_TEXT", "Coded_text" to "DV_CODED_TEXT", "Quantity" to "DV_QUANTITY", "Count" to "DV_COUNT",
            "Date_Time" to "DV_DATE_TIME", "Date" to "DV_DATE", "Time" to "DV_TIME", "Duration" to "DV_DURATION",
            "Boolean" to "DV_BOOLEAN", "Proportion" to "DV_PROPORTION", "Identifier" to "DV_IDENTIFIER", "URI" to "DV_URI",
            "MultiMedia" to "DV_MULTIMEDIA", "Parsable" to "DV_PARSABLE", "Ordinal" to "DV_ORDINAL", "Scale" to "DV_SCALE",
            "Interval" to "DV_INTERVAL"
        )
        private val EVENT_TYPES: Map<String, String> = mapOf("PointInTime" to "POINT_EVENT", "Interval" to "INTERVAL_EVENT")
        private const val LOCAL_TERMINOLOGY: String = "local"
        private val TERMINOLOGY_ID: Regex = Regex("[A-Za-z][A-Za-z0-9_-]*")
    }

    private val child: AuthoredArchetype = child
    private val codes: Adl14Codes = codes
    private val rmModel: BmmModel = rmModel
    private val language: String = language
    private val terminologyIds: Adl14TerminologyIds = terminologyIds
    private val terminologyAccess: TerminologyAccess? = terminologyAccess
    private val legacyCode: (String) -> String? = legacyCode
    private val valueCode: (String) -> String = valueCode
    private val warn: (String) -> Unit = warn
    private val error: (String) -> Unit = error

    /** Attributes added to hold constraints (see [valueAttribute]), removed again if left empty. */
    private val addedAttributes: MutableList<CAttribute> = mutableListOf()

    /** Apply the constraints of [rule] to [node], the node at its path; none on a prohibited node. */
    fun apply(rule: OetRule, node: CObject) {
        if (node.occurrences?.let { it -> !it.upperUnbounded && it.upper == 0 } == true || node.isProhibited)
            return
        applyConstraints(rule, node)
        rule.default?.let { it -> applyDefault(it, node, rule.path) }
        addedAttributes.filter { it -> !it.hasChildren }.forEach { attr -> attr.parent?.removeAttribute(attr) }
        addedAttributes.clear()
    }

    private fun applyConstraints(rule: OetRule, node: CObject) {
        rule.constraint?.let { constraint ->
            val attr = valueAttribute(node, "value") ?: return@let warn("${rule.path}: no value to constrain")
            when (constraint) {
                is OetConstraint.Text -> text(constraint, attr, node, rule.path)
                is OetConstraint.Multiple -> types(constraint, attr, rule.path)
                is OetConstraint.Quantity -> quantity(constraint, attr, rule.path)
                is OetConstraint.Count -> count(constraint, attr, rule.path)
                is OetConstraint.Duration -> duration(constraint, attr, rule.path)
            }
        }
        rule.nameConstraint?.let { constraint ->
            val attr = valueAttribute(node, "name") ?: return@let warn("${rule.path}: no name to constrain")
            text(constraint, attr, node, rule.path)
        }
        rule.allowedEventType?.let { type ->
            val rmType = EVENT_TYPES[type] ?: return@let warn("${rule.path}: event type $type not converted")
            if (node.rmTypeName == "EVENT" || node.rmTypeName == rmType) node.rmTypeName = rmType
            else warn("${rule.path}: event type $type not allowed on ${node.rmTypeName}")
        }
    }

    // ---- Defaults ----

    /**
     * The default value [default] of the rule at [path], on [node] (an element, or a data value
     * object): on the primitive constraint of the attribute it gives (`; = value`), if there is one
     * that allows it; else as the default value of the data value object (`.default matches {...}`):
     *  - `true`, `false`: of the `value` of a `DV_BOOLEAN`;
     *  - a local code (`local::at0061::Past`): of the `defining_code` of a `DV_CODED_TEXT`, a code
     *    of its value set;
     *  - a code of another terminology (`SNOMEDCT::303533002::Hip joint implant`, also with `|`
     *    separators): a `DV_CODED_TEXT` with that text and code (replacing a `DV_TEXT`, as for
     *    coded values);
     *  - a text: the code of the term of that text in the value set of a `DV_CODED_TEXT`, if any;
     *    else of the `value` of a `DV_TEXT`.
     * One that fits no data value object of the node is not converted, with a warning. One that is
     * malformed (a coded term `T::code::text` not well formed, a local code not a value code of
     * the archetype), or not allowed by the constraint it is the default of, is not converted,
     * with an error.
     */
    private fun applyDefault(default: String, node: CObject, path: String) {
        val text = default.trim()
        if (text.isEmpty()) return
        val attr = valueAttribute(node, "value") ?: return warn("$path: default \"$text\" on no value; not converted")
        val coded = codedTerm(text)
        when {
            coded == null && "::" in text -> error("$path: default \"$text\" is not a well-formed coded term (terminology::code::text); not converted")
            text == "true" || text == "false" -> booleanDefault(text == "true", attr, path)
            coded != null && coded.first == LOCAL_TERMINOLOGY -> localCodeDefault(coded.second, attr, path, text)
            coded != null -> externalCodeDefault(coded, attr, path)
            else -> textDefault(text, attr, path)
        }
    }

    /** The terminology id, code and text of a coded term `T::code::text` (or `T | code | text |`); null if not one. */
    private fun codedTerm(text: String): Triple<String, String, String>? {
        val separator = when {
            "::" in text -> "::"
            "|" in text -> "|"
            else -> return null
        }
        val parts = text.split(separator).map { it -> it.trim() }.filter { it -> it.isNotEmpty() }
        if (parts.size < 2 || !TERMINOLOGY_ID.matches(parts[0]) || parts[1].any { it -> it.isWhitespace() }) return null
        return Triple(parts[0], parts[1], parts.drop(2).joinToString(" ").ifEmpty { parts[1] })
    }

    private fun booleanDefault(value: Boolean, attr: CAttribute, path: String) {
        val dvBoolean = attr.children.firstOrNull { it -> it.rmTypeName == "DV_BOOLEAN" } as? CComplexObject
            ?: return warn("$path: default $value on no DV_BOOLEAN; not converted")
        val constraint = primitive(dvBoolean, "value") as? CBoolean
        when {
            constraint == null -> setDefaultObject(dvBoolean, "value" to CBoolean().also { it -> it.allowedValues.add(value) })
            constraint.validValue(value) -> constraint.setDefaultValue(value)
            else -> error("$path: default $value not allowed by ${constraint.asString()}; not converted")
        }
    }

    /** The default of the local code [legacy] (an ADL 1.4 code). */
    private fun localCodeDefault(legacy: String, attr: CAttribute, path: String, text: String) {
        val code = valueCode(legacy)
        if (child.terminology.termDefinitions.values.none { terms -> code in terms })
            return error("$path: default \"$text\": no value code $legacy in the archetype; not converted")
        val coded = attr.children.firstOrNull { it -> it.rmTypeName == "DV_CODED_TEXT" } as? CComplexObject
            ?: return warn("$path: default \"$text\" on no DV_CODED_TEXT; not converted")
        val termCode = primitive(coded, "defining_code") as? CTerminologyCode
        when {
            // as a term code, not a CODE_PHRASE, so that its code is converted and restored with the others
            termCode == null -> setDefaultObject(coded, "defining_code" to CTerminologyCode().also { it -> it.constraint = code })
            termCode.constraint == code || child.terminology.valueSets[termCode.constraint]?.members?.contains(code) == true ->
                termCode.defaultValue = code
            else -> error("$path: default \"$text\" not in the value set ${termCode.constraint}; not converted")
        }
    }

    private fun externalCodeDefault(coded: Triple<String, String, String>, attr: CAttribute, path: String) {
        val (terminologyId, code, rubric) = coded
        val dvCoded = codedText(attr)
            ?: return warn("$path: default \"$terminologyId::$code::$rubric\" on no DV_CODED_TEXT; not converted")
        setDefaultObject(dvCoded, "value" to CString().also { it -> it.addString(rubric) },
            "defining_code" to codePhrase(terminologyIds.adl2Id(terminologyId), code))
    }

    private fun textDefault(text: String, attr: CAttribute, path: String) {
        // the code of a term of that text in the value set of a coded text
        attr.children.filterIsInstance<CComplexObject>().filter { it -> it.rmTypeName == "DV_CODED_TEXT" }.forEach { coded ->
            val termCode = primitive(coded, "defining_code") as? CTerminologyCode ?: return@forEach
            val members = child.terminology.valueSets[termCode.constraint]?.members ?: listOf(termCode.constraint)
            members.firstOrNull { it -> child.terminology.termDefinitions[language]?.get(it)?.text?.trim().equals(text, ignoreCase = true) }?.let { it ->
                termCode.defaultValue = it
                return
            }
        }
        val dvText = attr.children.firstOrNull { it -> it.rmTypeName == "DV_TEXT" } as? CComplexObject
            ?: valueObject(attr, "DV_TEXT")
            ?: return warn("$path: default \"$text\" on no DV_TEXT; not converted")
        val constraint = primitive(dvText, "value") as? CString
        when {
            constraint == null -> setDefaultObject(dvText, "value" to CString().also { it -> it.addString(text) })
            constraint.validValue(text) -> constraint.setDefaultValue(text)
            else -> error("$path: default \"$text\" not allowed by ${constraint.asString()}; not converted")
        }
    }

    /** The primitive constraint of the attribute [name] of [obj], if it has one (and only one). */
    private fun primitive(obj: CComplexObject, name: String): CPrimitiveObject? =
        obj.attributes.firstOrNull { it -> it.rmAttributeName == name && !it.hasDifferentialPath }?.children?.singleOrNull() as? CPrimitiveObject

    /** A default `CODE_PHRASE` of [code] in the terminology [terminologyId]. */
    private fun codePhrase(terminologyId: String, code: String): CComplexObject =
        defaultObject("CODE_PHRASE",
            "terminology_id" to defaultObject("TERMINOLOGY_ID", "value" to CString().also { it -> it.addString(terminologyId) }),
            "code_string" to CString().also { it -> it.addString(code) })

    /** Set the default value of [obj] (`.default matches {...}`) to the [values] of its attributes, replacing any. */
    private fun setDefaultObject(obj: CComplexObject, vararg values: Pair<String, CObject>) {
        obj.defaultObject = defaultObject(obj.rmTypeName, *values)
    }

    private fun defaultObject(rmTypeName: String, vararg values: Pair<String, CObject>): CComplexObject =
        CComplexObject(rmTypeName, Adl2TermCodeTools.PRIMITIVE_NODE_ID).also { obj ->
            values.forEach { (name, value) -> obj.putAttribute(CAttribute.makeSingle(name).also { it -> it.putChild(value) }) }
        }

    // ---- Targets ----

    /**
     * The attribute holding the data values constrained by a rule on [node]: its attribute [name]
     * (e.g. an `ELEMENT`'s `value`), added if the archetype doesn't constrain it; or, for a data
     * value node itself (a rule on `.../value[at0005]`), the attribute it is in.
     */
    private fun valueAttribute(node: CObject, name: String): CAttribute? {
        if (node.rmTypeName.startsWith("DV_") && name == "value") return node.parent
        val obj = node as? CComplexObject ?: return null
        obj.attributes.firstOrNull { it -> it.rmAttributeName == name && !it.hasDifferentialPath }?.let { it -> return it }
        if (!rmModel.hasTypeClassDefinition(obj.rmTypeName) || !rmModel.hasFlatProperty(obj.rmTypeName, name)) return null
        return CAttribute.makeSingle(name).also { it ->
            obj.putAttribute(it)
            addedAttributes.add(it)
        }
    }

    /** The child of [attr] of [rmType], else a new one (with a new node id) if [attr] has no children. */
    private fun valueObject(attr: CAttribute, rmType: String): CComplexObject? =
        attr.children.firstOrNull { it -> it.rmTypeName == rmType } as? CComplexObject
            ?: if (attr.children.isEmpty()) CComplexObject(rmType, codes.newNodeId()).also { it -> attr.putChild(it) } else null

    /** Set the attribute [name] of [obj] to the single [constraint], replacing any. */
    private fun setAttribute(obj: CComplexObject, name: String, constraint: CPrimitiveObject, status: ConstraintStatus? = null) {
        removeFromTuples(obj, name)
        obj.attributes.firstOrNull { it -> it.rmAttributeName == name && !it.hasDifferentialPath }?.let { it -> obj.removeAttribute(it) }
        obj.putAttribute(CAttribute.makeSingle(name).also { it ->
            it.putChild(constraint)
            it.constraintStatus = status
        })
    }

    // ---- Texts ----

    private fun text(constraint: OetConstraint.Text, attr: CAttribute, owner: CObject, path: String) {
        val (coded, texts) = constraint.includedValues.partition { it -> it.contains("::") }
        if (texts.isNotEmpty()) {
            val dvText = valueObject(attr, "DV_TEXT") ?: return warn("$path: texts on no DV_TEXT")
            setAttribute(dvText, "value", CString().also { s -> texts.forEach { it -> s.addString(it) } },
                if (constraint.limitToList) null else ConstraintStatus.PREFERRED)
        }
        if (coded.isNotEmpty()) {
            val valueCodes = coded.mapNotNull { it -> externalCode(it) }
            val code = if (valueCodes.size == 1) valueCodes[0] else newValueSet(valueCodes, owner)
            setDefiningCode(attr, code, path)
        }
        constraint.termQuery?.let { (terminologyId, queryName) ->
            val ac = codes.newValueSetCode()
            putTerm(ac, "$queryName ($terminologyId)")
            child.terminology.termBindings.getOrPut(terminologyIds.adl2Id(terminologyId)) { linkedMapOf() }[ac] = "terminology:$terminologyId?subset=$queryName"
            setDefiningCode(attr, ac, path)
        }
        if (constraint.excludedValues.isNotEmpty())
            exclude(constraint.excludedValues, attr, path)
    }

    /** The defining code of the `DV_CODED_TEXT` in [attr] set to [code]; a `DV_TEXT` there is replaced by a `DV_CODED_TEXT`. */
    private fun setDefiningCode(attr: CAttribute, code: String, path: String) {
        val coded = codedText(attr) ?: return warn("$path: coded values on no DV_CODED_TEXT")
        setAttribute(coded, "defining_code", CTerminologyCode().also { it -> it.constraint = code })
    }

    /** The `DV_CODED_TEXT` in [attr]; else one replacing (specialising) a `DV_TEXT` there; else a new one, if [attr] has no children. */
    private fun codedText(attr: CAttribute): CComplexObject? =
        attr.children.firstOrNull { it -> it.rmTypeName == "DV_CODED_TEXT" } as? CComplexObject
            ?: attr.children.firstOrNull { it -> it.rmTypeName == "DV_TEXT" }?.let { dvText ->
                val id = legacyCode(dvText.nodeId)?.let { it -> codes.newSpecialisedNodeId(it) } ?: codes.newNodeId()
                CComplexObject("DV_CODED_TEXT", id).also { it -> attr.putChildRight(it, dvText); attr.removeChild(dvText) }
            }
            ?: valueObject(attr, "DV_CODED_TEXT")

    /** The value set of the `DV_CODED_TEXT` in [attr] without the codes [excluded] (`local::atN`), as a specialised value set. */
    private fun exclude(excluded: List<String>, attr: CAttribute, path: String) {
        val coded = attr.children.firstOrNull { it -> it.rmTypeName == "DV_CODED_TEXT" } as? CComplexObject
            ?: return warn("$path: excluded values on no DV_CODED_TEXT")
        val termCode = coded.attributes.firstOrNull { it -> it.rmAttributeName == "defining_code" }?.children?.firstOrNull() as? CTerminologyCode
            ?: return warn("$path: excluded values on no defining code")
        val valueSet = child.terminology.valueSets[termCode.constraint] ?: return warn("$path: excluded values on no value set (${termCode.constraint})")
        val excludedCodes = excluded.map { it -> valueCode(it.substringAfter("::").substringBefore("::")) }.toSet()
        val members = valueSet.members.filter { it -> it !in excludedCodes }
        if (members.size == valueSet.members.size) return
        if (members.isEmpty()) return warn("$path: all values of ${valueSet.id} excluded; not converted")
        val legacy = legacyCode(valueSet.id) ?: return warn("$path: no ADL 1.4 code for ${valueSet.id}")
        val newId = codes.newSpecialisedValueSetCode(legacy)
        child.terminology.valueSets[newId] = ValueSet(newId, members)
        child.terminology.termDefinitions.values.forEach { terms -> terms[valueSet.id]?.let { it -> terms[newId] = it.copyWithCode(newId) } }
        termCode.constraint = newId
    }

    /** A new value code bound to the coded term [value] (`T::code::rubric`), with the rubric as its term. */
    private fun externalCode(value: String): String? {
        val parts = value.split("::")
        if (parts.size < 2) return null
        val terminologyId = parts[0].trim()
        val code = parts[1].trim()
        val rubric = parts.drop(2).joinToString("::").trim().ifEmpty { code }
        val adl2Id = terminologyIds.adl2Id(terminologyId)
        val uri = terminologyAccess?.codeUri(terminologyId, code) ?: "http://${terminologyId.lowercase()}.org/id/$code"
        child.terminology.termBindings[adl2Id]?.entries?.firstOrNull { it -> it.value == uri }?.let { it -> return it.key }
        val valueCode = codes.newValueCode()
        putTerm(valueCode, rubric)
        child.terminology.termBindings.getOrPut(adl2Id) { linkedMapOf() }[valueCode] = uri
        return valueCode
    }

    /** A new value set of [members], with a term from that of [owner]. */
    private fun newValueSet(members: List<String>, owner: CObject): String {
        val ac = codes.newValueSetCode()
        child.terminology.valueSets[ac] = ValueSet(ac, members.distinct())
        val ownerTerm = child.terminology.termDefinitions[language]?.get(owner.nodeId)?.text ?: owner.rmTypeName
        putTerm(ac, "$ownerTerm (values)")
        return ac
    }

    private fun putTerm(code: String, text: String) {
        child.terminology.termDefinitions.getOrPut(language) { linkedMapOf() }[code] = ArchetypeTerm.makeAll(code, text, text)
    }

    // ---- Types ----

    private fun types(constraint: OetConstraint.Multiple, attr: CAttribute, path: String) {
        val allowed = constraint.includedTypes.mapNotNull { it -> DATA_VALUE_TYPES[it] ?: null.also { _ -> warn("$path: data value type $it not known") } }
        if (attr.children.isEmpty()) return warn("$path: types ${constraint.includedTypes} on an unconstrained value; not converted")
        val kept = attr.children.filter { it -> allowed.any { type -> it.rmTypeName == type || it.rmTypeName.startsWith("$type<") } }
        if (kept.isEmpty()) return warn("$path: none of the types ${constraint.includedTypes} in the archetype; not converted")
        attr.children.filter { it -> it !in kept }.forEach { it -> attr.removeChild(it) }
    }

    // ---- Quantities ----

    private fun quantity(constraint: OetConstraint.Quantity, attr: CAttribute, path: String) {
        val dvQuantity = valueObject(attr, "DV_QUANTITY") ?: return warn("$path: quantity constraint on no DV_QUANTITY")
        if (constraint.unitMagnitudes.isNotEmpty()) {
            val withPrecision = constraint.unitMagnitudes.any { it -> it.precision != null }
            val rows = constraint.unitMagnitudes.map { um ->
                listOfNotNull(CReal().also { it -> it.addInterval(realInterval(um.range)) },
                    CString().also { it -> it.addString(um.unit) },
                    if (withPrecision) CInteger().also { it -> um.precision?.let { p -> it.addValue(p) } } else null)
            }
            setQuantityRows(dvQuantity, if (withPrecision) listOf("magnitude", "units", "precision") else listOf("magnitude", "units"), rows)
        }
        if (constraint.includedUnits.isNotEmpty() || constraint.excludedUnits.isNotEmpty()) {
            val keep = { unit: String ->
                (constraint.includedUnits.isEmpty() || unit in constraint.includedUnits) && unit !in constraint.excludedUnits
            }
            val tuple = dvQuantity.attributeTuples.firstOrNull { it -> it.members.any { m -> m.rmAttributeName == "units" } }
            if (tuple != null) {
                val unitsIndex = tuple.members.indexOfFirst { it -> it.rmAttributeName == "units" }
                val names = tuple.members.map { it -> it.rmAttributeName }
                val rows = tuple.tuples.map { row -> row.members.toList() }
                    .filter { row -> (row[unitsIndex] as? CString)?.values?.any { u -> keep(u) } != false }
                if (rows.isEmpty()) return warn("$path: no units left; not converted")
                setQuantityRows(dvQuantity, names, rows.map { row -> row.map { it -> it.deepCopy() as CPrimitiveObject } })
            } else {
                val current = (dvQuantity.attributes.firstOrNull { it -> it.rmAttributeName == "units" }?.children?.firstOrNull() as? CString)?.values
                val units = (current?.filter { it -> keep(it) } ?: constraint.includedUnits.filter { it -> keep(it) })
                if (units.isEmpty()) return warn("$path: no units left; not converted")
                setAttribute(dvQuantity, "units", CString().also { s -> units.forEach { it -> s.addString(it) } })
            }
        }
    }

    /** The quantity constraints of [obj]: the attributes [names] with [rows] of values, a tuple if several rows. */
    private fun setQuantityRows(obj: CComplexObject, names: List<String>, rows: List<List<CPrimitiveObject>>) {
        names.forEach { name -> removeFromTuples(obj, name) }
        obj.attributes.filter { it -> it.rmAttributeName in names && !it.hasDifferentialPath }.forEach { it -> obj.removeAttribute(it) }
        if (rows.size == 1) {
            names.forEachIndexed { i, name -> obj.putAttribute(CAttribute.makeSingle(name).also { it -> it.putChild(rows[0][i]) }) }
            return
        }
        val tuple = CAttributeTuple()
        names.forEach { name -> tuple.putMember(CAttribute.makeSingle(name)) }
        rows.forEach { row ->
            tuple.addTuple()
            val primitiveTuple = tuple.tuples.last()
            row.forEachIndexed { i, cpo ->
                tuple.member(i).putChild(cpo)
                primitiveTuple.putMember(cpo)
            }
        }
        tuple.members.forEach { it -> obj.putAttribute(it) }
        obj.putAttributeTuple(tuple)
    }

    /** Remove the tuples of [obj] with the attribute [name], with their attributes. */
    private fun removeFromTuples(obj: CComplexObject, name: String) {
        obj.attributeTuples.filter { it -> it.members.any { m -> m.rmAttributeName == name } }.forEach { tuple ->
            tuple.members.forEach { it -> if (obj.attributes.contains(it)) obj.removeAttribute(it) }
            obj.attributeTuples.remove(tuple)
        }
    }

    // ---- Counts and durations ----

    private fun count(constraint: OetConstraint.Count, attr: CAttribute, path: String) {
        val range = constraint.range ?: return
        val dvCount = valueObject(attr, "DV_COUNT") ?: return warn("$path: count constraint on no DV_COUNT")
        val interval = ValueInterval(range.min?.toDoubleOrNull()?.toInt(), range.max?.toDoubleOrNull()?.toInt(), range.includesMin, range.includesMax)
        if (interval.lower == null && interval.upper == null) return
        setAttribute(dvCount, "magnitude", CInteger().also { it -> it.addInterval(interval) })
    }

    private fun duration(constraint: OetConstraint.Duration, attr: CAttribute, path: String) {
        val dvDuration = valueObject(attr, "DV_DURATION") ?: return warn("$path: duration constraint on no DV_DURATION")
        val range = constraint.range
        val interval = if (range != null && (range.min != null || range.max != null))
            "|" + (if (range.min != null) (if (range.includesMin) "" else ">") + range.min else "") + ".." +
                (if (range.max != null) (if (range.includesMax) "" else "<") + range.max else "") + "|"
        else null
        val pattern = constraint.pattern?.takeIf { it -> it.isNotEmpty() }
        val text = when {
            pattern != null && interval != null && interval.contains("..") && range?.min != null && range.max != null -> "$pattern/$interval"
            pattern != null -> pattern
            interval != null && range?.min != null && range.max != null -> interval
            else -> return warn("$path: duration constraint with an open range not converted")
        }
        setAttribute(dvDuration, "value", CDuration().also { it -> it.setPattern(text) })
    }

    private fun realInterval(range: OetRange): ValueInterval<BigDecimal> =
        ValueInterval(range.min?.let { it -> BigDecimal(it) }, range.max?.let { it -> BigDecimal(it) }, range.includesMin, range.includesMax)
}
