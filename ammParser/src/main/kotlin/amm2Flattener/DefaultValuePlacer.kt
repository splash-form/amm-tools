package org.splashform.amm2Flattener

import org.splashform.aom2.model.archetype.Archetype
import org.splashform.aom2.model.constraint.CAttribute
import org.splashform.aom2.model.constraint.CComplexObject
import org.splashform.aom2.model.constraint.CDefaultValue
import org.splashform.aom2.model.constraint.CObject

/**
 * Places the default values pinned at paths below objects ([CDefaultValue.path]) in a flat
 * archetype: a default pinned at the path of a (complex) object of the archetype, or of an
 * attribute with a single object, is put on that object, replacing any it has. Those whose paths
 * lead to nothing the archetype constrains are left where they are, to be reported by the
 * validation of the flat form ([org.splashform.amm2Validator.AmmPhase3Validator]); as are those at
 * an attribute with several objects, which are checked there.
 */
object DefaultValuePlacer {

    fun place(flat: Archetype) {
        complexObjects(flat.definition).forEach { cco ->
            cco.defaultValues.values.filter { it -> it.path.isNotEmpty() }.forEach { dv ->
                targetObject(flat, pinnedPath(cco, dv))?.let { target ->
                    cco.defaultValues.remove(dv.path)
                    target.putDefaultValue(dv.placedAt())
                }
            }
        }
    }

    /** The full path in the archetype of [dv], pinned below [cco]. */
    fun pinnedPath(cco: CComplexObject, dv: CDefaultValue): String =
        if (cco.path == PATH_SEPARATOR) dv.path else cco.path.removeSuffix(PATH_SEPARATOR) + dv.path

    /** The attribute of [flat] at [path], if [path] is that of an attribute. */
    fun attributeAt(flat: Archetype, path: String): CAttribute? =
        if (flat.hasAttributePath(path)) flat.attributeAtPath(path) else null

    /** The complex object at [path] in [flat]: that of an object path, or the only object of an attribute path; null if none. */
    private fun targetObject(flat: Archetype, path: String): CComplexObject? = when {
        flat.hasObjectPath(path) -> flat.objectAtPath(path) as? CComplexObject
        else -> attributeAt(flat, path)?.children?.singleOrNull() as? CComplexObject
    }

    /** The complex objects of the tree of [root], parents before children. */
    fun complexObjects(root: CObject): List<CComplexObject> = buildList {
        fun walk(co: CObject) {
            if (co is CComplexObject) {
                add(co)
                co.attributes.forEach { attr -> attr.children.forEach { it -> walk(it) } }
            }
        }
        walk(root)
    }

    private const val PATH_SEPARATOR: String = "/"
}
