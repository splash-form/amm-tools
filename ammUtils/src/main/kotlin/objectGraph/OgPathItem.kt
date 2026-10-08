package org.splashform.ammUtils.objectGraph

/**
 * Object graph path segment, consisting of an attribute name and an object id, which is
 * either empty, as in the case of single attributes, or some identifier, needed to discriminate
 * among objects in a container referenced by the attribute.
 *
 * Replaces the Eiffel `OG_PATH_ITEM`'s four differently-named creation procedures
 * (`make`, `make_with_object_id`, `make_feature_call`, `make_from_other`) with a single
 * constructor using default/named arguments, plus a copy constructor.
 */
class OgPathItem(
    attrName: String,
    objectId: String = "",
    isFeatureCall: Boolean = false
) {
    companion object {
        const val FEATURE_CALL_ARG_DELIMITERS = "()"
        const val PREDICATE_LEFT_DELIM = '['
        const val PREDICATE_RIGHT_DELIM = ']'
    }

    /** A copy of [other] (deep, since fields are themselves value-like strings/booleans). */
    constructor(other: OgPathItem) : this(other.attrName, other.objectId, other.isFeatureCall)

    /** Name of the attribute of this path segment. */
    var attrName: String = attrName
        private set

    /** Id of the object of this path segment, for attributes with cardinality > 1. */
    var objectId: String = objectId
        private set

    var isFeatureCall: Boolean = isFeatureCall
        private set

    init {
        require(attrName.isNotEmpty()) { "Attr_name_valid" }
        check(!(isAddressable && isFeatureCall)) { "Validity" }
    }

    /** True if the object in this segment is identified. */
    val isAddressable: Boolean
        get() = objectId.isNotEmpty()

    /** True if this path segment is compressed, i.e. its attrName contains a path separator. */
    val isCompressed: Boolean
        get() = attrName.contains(OgDefinitions.SEGMENT_SEPARATOR)

    fun clearObjectId() {
        objectId = ""
    }

    fun setObjectId(anObjectId: String) {
        objectId = anObjectId
    }

    /**
     * Set attrName to a path ending in an attribute rather than the usual single attribute
     * name. Used only by [OgPath] for differential path processing.
     */
    internal fun setCompressedAttr(path: String) {
        require(path.isNotEmpty()) { "Path_valid" }
        attrName = path
    }

    fun asString(): String = buildString {
        append(attrName)
        if (isAddressable) {
            append(PREDICATE_LEFT_DELIM).append(objectId).append(PREDICATE_RIGHT_DELIM)
        } else if (isFeatureCall) {
            append(FEATURE_CALL_ARG_DELIMITERS)
        }
    }

    override fun equals(other: Any?): Boolean {
        if (other !is OgPathItem) return false
        return attrName == other.attrName && objectId == other.objectId && isFeatureCall == other.isFeatureCall
    }

    override fun hashCode(): Int {
        var result = attrName.hashCode()
        result = 31 * result + objectId.hashCode()
        result = 31 * result + isFeatureCall.hashCode()
        return result
    }

    override fun toString(): String = asString()
}
