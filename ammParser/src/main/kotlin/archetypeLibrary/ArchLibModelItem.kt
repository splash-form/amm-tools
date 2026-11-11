package org.splashform.archetypeLibrary

/**
 * [ArchLibItem] with plain stored (rather than computed) [groupName]/[qualifiedName]/[name],
 * and a [parent] narrowed to this same type. Converted from the Eiffel `ARCH_LIB_MODEL_ITEM`.
 */
abstract class ArchLibModelItem(library: ArchetypeLibrary) : ArchLibItem(library) {

    final override var groupName: String = ""
        protected set

    final override var qualifiedName: String = ""
        protected set

    final override var name: String = ""
        protected set

    override val parent: ArchLibModelItem?
        get() = super.parent as ArchLibModelItem?

    /** True if there are any archetypes at or below this point. */
    override val hasArtefacts: Boolean
        get() = subtreeArtefactCounts.values.any { it -> it > 0 }
}
