package org.splashform.archetypeIkm

import org.splashform.bmmModel.metaModel.metaClass.BmmClass
import org.splashform.bmmModel.metaModel.model.BmmModel
import org.splashform.bmmOntology.RmOntologyIris

/**
 * The IRIs, in the IKM ontology of the BMM model [model] (with [rmIris]), of the RM types and
 * attributes that the constraints of archetypes are on: an RM type is that of the class of a type
 * name (e.g. `DV_INTERVAL` for `DV_INTERVAL<DV_QUANTITY>`); an RM attribute is under the class
 * that declares it, the class of the constraint or the nearest ancestor of it that has the
 * property (e.g. `AUTHORED_RESOURCE/translations` for `COMPOSITION`), as published.
 */
class RmLinks(model: BmmModel, rmIris: RmOntologyIris) {

    val model: BmmModel = model

    val rmIris: RmOntologyIris = rmIris

    /** IRI of the RM type of the type [rmTypeName], or null if the model has no class of it. */
    fun rmTypeIri(rmTypeName: String): String? = rmClass(rmTypeName)?.let { it -> rmIris.rmTypeIri(it.name) }

    /**
     * IRI of the RM attribute [attributeName] of the type [rmTypeName] (under the class declaring
     * it), or null if the model has no class of the type, or no such property in it.
     */
    fun rmAttributeIri(rmTypeName: String, attributeName: String): String? =
        rmClass(rmTypeName)?.let { it -> declaringClass(it, attributeName) }?.let { it -> rmIris.rmAttributeIri(it.name, attributeName) }

    // ---- Implementation ----

    /** Declaring class of each property, by class and property name. */
    private val declaringClasses: MutableMap<Pair<String, String>, BmmClass?> = mutableMapOf()

    private fun rmClass(typeName: String): BmmClass? =
        when {
            typeName.isEmpty() || !model.hasClassDefinition(typeName) -> null
            else -> model.classDefinition(typeName)
        }

    /**
     * The class declaring the property [name] of [bmmClass]: [bmmClass] if it has it itself, else
     * the first ancestor that does, breadth first (in the order of the inheritance parents).
     */
    private fun declaringClass(bmmClass: BmmClass, name: String): BmmClass? =
        declaringClasses.getOrPut(bmmClass.name to name) {
            val queue = ArrayDeque(listOf(bmmClass))
            val visited = mutableSetOf<String>()
            var result: BmmClass? = null
            while (result == null && queue.isNotEmpty()) {
                val current = queue.removeFirst()
                when {
                    !visited.add(current.name) -> {}
                    current.properties().containsKey(name) -> result = current
                    else -> current.inheritanceParents.values.forEach { it -> rmClass(it.typeBaseName)?.let { parent -> queue.addLast(parent) } }
                }
            }
            result
        }
}
