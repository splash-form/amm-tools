package org.splashform.archetypeLibrary

import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.splashform.amm2Materializer.ArchetypeMaterializer
import org.splashform.amm2Materializer.MATERIALIZER_JSON
import org.splashform.aom2.common.AmmDefinitions
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.amm2Validator.AmmPostParseProcessor
import org.splashform.archetypeCompiler.CompilationState
import org.splashform.grammarUtils.Logger
import java.io.File

/**
 * Descriptor of an authored archetype in the archetype library.
 *
 * [path] is the path of the directory archetype_id/vN
 *
 * Converted from the Eiffel `ARCH_LIB_AUTHORED_ARCHETYPE`, keeping only the `make` creation
 * routine (read an archetype found on disk). `make_legacy` (ADL 1.4) and `make_new`/
 * `make_new_specialised` (authoring a brand new archetype — an editing workflow, not a read
 * path) are not converted, nor are the ADL 1.4 compile actions (`parse_legacy`) and the
 * file-management / serialisation / editing feature groups.
 */
open class ArchLibAuthoredArchetype(
    path: String,
    repository: ArchetypeLibrarySource,  // TODO: REMOVE
    id: ArchetypeHrid
    ) : ArchLibArchetype() {

    init {
        require(path.isNotEmpty())
        this.id = id
        this.sourcePath = path
        this.parentRef = readParentRef(path)
    }

    // a getter, so that subclass overrides are already in effect when [materializer] is created
    override val artefactType: String
        get() = AmmDefinitions.ARTEFACT_TYPE_ARCHETYPE

    val materializer: ArchetypeMaterializer = ArchetypeMaterializer(artefactType, path)

    // ---------------- Compilation ----------------

    override val hasSource: Boolean = true

    /**
     * Materialise the archetype from its shredded form into [differentialArchetype], then
     * perform post-parse processing on it. All errors go to [errors].
     */
    override fun parse() {
        require(compilationState == CompilationState.READY_TO_PARSE) { "Initial_state" }
        clearCache()
        val diffArch = materializer.materialize(errors)
        if (diffArch != null) {
            differentialArchetype = diffArch
            compilationState = CompilationState.PARSED

            // perform post-parse object structure finalisation
            AmmPostParseProcessor.execute(diffArch, refModel)
        } else
            compilationState = CompilationState.PARSE_FAILED
    }

    companion object {
        /**
         * Read the specialisation parent ref (`specialise`, usually a partial-version archetype
         * ref, resolved to an actual parent by [ArchetypeLibrary.populate]) from the
         * `metadata.json` of the shredded archetype at [path], without materialising the rest.
         * A missing or unreadable file is left for materialisation to report as a compile error.
         */
        internal fun readParentRef(path: String): String? =
            runCatching {
                val metadata = MATERIALIZER_JSON.parseToJsonElement(File(path, ArchetypeMaterializer.METADATA_FILE).readText()).jsonObject
                metadata[SPECIALISE_KEY]?.jsonPrimitive?.content
            }.onFailure { e ->
                Logger.debug { "could not read specialisation parent from metadata in $path: ${e.message}" }
            }.getOrNull()

        private const val SPECIALISE_KEY: String = "specialise"
    }
}
