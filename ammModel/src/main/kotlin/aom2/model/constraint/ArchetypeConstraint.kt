package org.splashform.aom2.model.constraint

import org.splashform.aom2.visitor.CVisitor
import org.splashform.ammUtils.objectGraph.OgItem
import org.splashform.ammUtils.objectGraph.OgPath
import org.splashform.ammUtils.objectGraph.OgVisitable

/**
 * Abstract model of any archetype constraint. Each constraint node is backed by (has, not is, an
 * composition) a structural [representation] object from the object-graph library
 * ([org.splashform.ammUtils.objectGraph]) — an [OgItem] created lazily by [createDefaultRepresentation]
 * and cached. The constraint registers itself as that representation's content item, so object-graph
 * tree traversal (e.g. [org.splashform.ammUtils.objectGraph.OgIterator]) dispatches back into
 * [enterSubtree]/[exitSubtree] here.
 *
 * The Eiffel original redefines `enter_subtree`/`exit_subtree`'s `visitor` parameter covariantly
 * from `OG_VISITABLE`'s `ANY` down to `C_VISITOR` — not expressible as a Kotlin override (parameter
 * types can't be narrowed). Instead, the [OgVisitable] contract is satisfied by a final overload
 * taking `Any` that casts and forwards to the `CVisitor`-typed overload subclasses actually implement.
 */
abstract class ArchetypeConstraint protected constructor() : OgVisitable {

    private var parentBacking: ArchetypeConstraint? = null

    /**
     * Parent constraint, or null if this is a root node. Declared `open` so that [CObject] and
     * [CAttribute] can narrow it covariantly to [CAttribute]/[CComplexObject] respectively,
     * mirroring the Eiffel original's per-subclass covariant redefinition of this attribute's
     * type (not expressible as a Kotlin `var` override, since overriding a `var` requires an
     * exact type match — only a `val` getter can narrow covariantly).
     */
    open val parent: ArchetypeConstraint?
        get() = parentBacking

    internal fun setParent(node: ArchetypeConstraint) {
        parentBacking = node
    }

    /** Path to this object in the tree with respect to the root, in structured form. */
    val ogPath: OgPath
        get() = representation.path

    /**
     * Path to this object in the tree with respect to the root. Open so [CAttribute] can
     * account for its differential path, mirroring the Eiffel original's redefinition.
     */
    open val path: String
        get() = representation.path.asString()

    /** Path from this node to [node]. */
    fun pathToNode(node: CObject): String = representation.pathToNode(node.representation).asString()

    /** Parent of this node in a second-order (tuple) constraint, if any; set by [C2ndOrder.putMember]. */
    var socParent: C2ndOrder<*>? = null

    /**
     * Flag to indicate this node is in a specialised archetype and makes no structural changes
     * to the corresponding node in the flat parent, and therefore can be compressed. Note that
     * congruent node_id definition is allowed, since node ids are not lost in paths.
     */
    var isPathCompressible: Boolean = false

    /** True if this node is a terminal node. */
    val isLeaf: Boolean
        get() = representation.isLeaf

    /** True if this node is a top node. */
    val isRoot: Boolean
        get() = representation.isRoot

    /** True if node is prohibited, i.e. excluded. */
    abstract val isProhibited: Boolean

    val isSecondOrderConstrained: Boolean
        get() = socParent != null || (parent?.isSecondOrderConstrained == true)

    // -------- Source Control --------

    var specialisationStatus: SpecialisationStatus = SpecialisationStatus.UNDEFINED

    /** Mark every node from here down as having specialisation status [status]. */
    open fun setSubtreeSpecialisationStatus(status: SpecialisationStatus) {
        specialisationStatus = status
    }

    /** Deep version of setting [specialisationStatus] to [SpecialisationStatus.ADDED]. */
    fun deepSetSpecialisationStatusAdded() {
        setSubtreeSpecialisationStatus(SpecialisationStatus.ADDED)
    }

    /**
     * Status of this node taking into consideration the effective specialisation status of all
     * sub-nodes. Used to roll up nodes on visualisation, and to decide which subtree to remove
     * to convert an archetype to differential form.
     */
    var rolledUpSpecialisationStatus: SpecialisationStatus = SpecialisationStatus.UNDEFINED

    // -------- Duplication --------

    /**
     * A deep copy of this node and the whole subtree below it, as a root node, i.e. detached
     * from any parent. Equivalent of the Eiffel `safe_deep_twin`. The copy gets its own
     * [representation], built up by the normal structure-building calls; any second-order
     * (tuple) constraints within the subtree are rebuilt to refer to the copied nodes, but
     * [socParent] membership of this node itself in a tuple of its parent is not copied.
     */
    abstract fun deepCopy(): ArchetypeConstraint

    /**
     * Copy the state of this node defined at this level of the class hierarchy (not including
     * child nodes) to [target], a node just created by [deepCopy]. Subclasses that add state
     * extend this.
     */
    protected open fun copyStateTo(target: ArchetypeConstraint) {
        target.isPathCompressible = isPathCompressible
        target.specialisationStatus = specialisationStatus
        target.rolledUpSpecialisationStatus = rolledUpSpecialisationStatus
    }

    // -------- Representation --------

    private var representationCache: OgItem? = null

    val representation: OgItem
        get() {
            val cached = representationCache
            if (cached != null) return cached
            val created = createDefaultRepresentation()
            created.contentItem = this
            representationCache = created
            return created
        }

    /** Create a reasonable [representation] instance for this constraint kind. */
    protected abstract fun createDefaultRepresentation(): OgItem

    // -------- Visitor --------

    final override fun enterSubtree(visitor: Any, depth: Int) {
        require(depth >= 0) { "Depth_valid" }
        enterSubtree(visitor as CVisitor, depth)
    }

    final override fun exitSubtree(visitor: Any, depth: Int) {
        require(depth >= 0) { "Depth_valid" }
        exitSubtree(visitor as CVisitor, depth)
    }

    /** Perform an action at the start of the block for this node. */
    abstract fun enterSubtree(visitor: CVisitor, depth: Int)

    /** Perform an action at the end of the block for this node. */
    abstract fun exitSubtree(visitor: CVisitor, depth: Int)

    /**
     * Hash code based on [path]. Note: equality remains the default reference equality (matching
     * the Eiffel original, which redefines `hash_code` from `HASHABLE` but not `is_equal`).
     */
    override fun hashCode(): Int = path.hashCode()
}
