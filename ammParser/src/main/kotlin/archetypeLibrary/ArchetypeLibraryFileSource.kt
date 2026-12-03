package org.splashform.archetypeLibrary

import org.splashform.adl2Common.ArchetypeEnv
import obsolete.ArchetypeMiniParser
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.splashform.amm2Materializer.ArchetypeMaterializer
import org.splashform.amm2Materializer.MATERIALIZER_JSON
import org.splashform.aom2.common.AdlMessages
import org.splashform.aom2.common.AmmDefinitions
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.grammarUtils.Logger
import java.io.File

/**
 * Access to a shredded file archetype library: the shredded area (`adl2-shredded/`) of a library
 * (repository).
 *
 * Converted from the Eiffel `ARCHETYPE_FILE_SOURCE`.
 *
 * Not converted (see also [ArchetypeLibrarySource]'s class doc):
 *  - ADL 1.4 (`.adl`) file handling in the directory walk, and the one-time `.vN.adls` →
 *    `.vN.M.P.adls` filename migration — both legacy, out of scope.
 *  - The error-collection side of `put_archetype_from_file`/the directory walk (`errors.add_*`)
 *    — logged to the logger of the library ([ArchetypeLibrary.logger]) instead.
 */
class ArchetypeLibraryFileSource(dirName: String) : ArchetypeLibrarySource() {

    override val fullPath: String = dirName

    init {
        require(isValidDirectory(dirName))
    }

    override var text: String? = null
        private set

    override var textTimestamp: Long = 0
        private set

    override fun isValidPath(path: String): Boolean = File(path).isFile

    override fun isValidDirectory(path: String): Boolean = File(path).isDirectory

    override fun isValidDirectoryPart(path: String): Boolean {
        val parent = File(path).parent ?: return false
        return File(parent).isDirectory
    }

    override fun populate(library: ArchetypeLibrary) {
        archPhysIdIndex.clear()
        resetItemTree(library)
        folderStack.clear()
        folderStack.add(itemTree) // root node in tree
        getShreddedArchetypesInFolder(library, fullPath)
    }

//    override fun putArchetypeFromFile(fullPath: String) {
//        lastAddedArchetype = null
//        val thumbnail = ArchetypeMiniParser.parse(fullPath)
//
//        if (thumbnail.hasErrors())
//            library.logger.warn{"failed to parse archetype header in $fullPath; errors:\n${thumbnail.parseErrors}"}
//        else {
//            val physicalId = thumbnail.archetypeId.physicalId
//            when {
//                !ArchetypeEnv.hasModelForArchetypeId(thumbnail.archetypeId) ->
//                    Logger.warn { "no RM model loaded for archetype id '$physicalId' in $fullPath" }
//
//                archPhysIdIndex.containsKey(physicalId) ->
//                    Logger.trace { "archetype '$physicalId' already indexed" }
//
//                else -> {
//                    val ara = ArchLibAuthoredArchetype(fullPath, this, thumbnail.archetypeId)
//                    archPhysIdIndex[physicalId] = ara
//                    lastAddedArchetype = ara
//                }
//            }
//        }
//    }
//
//    override fun readTextFromFile(fullPath: String) {
//        text = File(fullPath).readText()
//        textTimestamp = File(fullPath).lastModified()
//    }
//
//    override fun saveTextToFile(fullPath: String, text: String) {
//        val file = File(fullPath)
//        file.writeText(text)
//        textTimestamp = file.lastModified()
//    }

    private val folderStack: MutableList<ArchLibItem> = mutableListOf()

    /**
     * Create descriptors for the overlays of [template], found in its shredded `overlays/`
     * directory, and add them to the index. An overlay whose id is already in the index (e.g.
     * as an overlay of another template) is an error, and is not added.
     */
    private fun putOverlays(library: ArchetypeLibrary, template: ArchLibTemplate) {
        template.materializer.overlayDirs().forEach { overlayDir ->
            val ovlId = ArchetypeHrid.makeFromString(File(overlayDir, ArchetypeMaterializer.ID_FILE).readText().trim())
            val existing = archPhysIdIndex[ovlId.physicalId]
            when {
                !ArchetypeEnv.hasModelForArchetypeId(ovlId) ->
                    library.logger.warn{"no RM model loaded for template overlay id '${ovlId.physicalId}' in ${overlayDir.path}"}

                existing != null ->
                    library.logger.error{AdlMessages.message("duplicate_template_overlay_id_err_msg", ovlId.physicalId, template.id.physicalId,
                        (existing as? ArchLibTemplateOverlay)?.template?.id?.physicalId ?: "Unknown owning template")}

                else -> {
                    val ovl = ArchLibTemplateOverlay(library, overlayDir.path, ovlId, template)
                    template.addOverlay(ovl)
                    archPhysIdIndex[ovlId.physicalId] = ovl
                }
            }
        }
    }

    /** The artefact type in the `metadata.json` of the shredded artefact in [versionDir]; null if it can't be read. */
    private fun readArtefactType(versionDir: File): String? =
        runCatching {
            MATERIALIZER_JSON.parseToJsonElement(File(versionDir, ArchetypeMaterializer.METADATA_FILE).readText())
                .jsonObject[ARTEFACT_TYPE_KEY]?.jsonPrimitive?.content
        }.getOrNull()

    private fun getShreddedArchetypesInFolder(library: ArchetypeLibrary, path: String) {
        val dir = File(path)
        if (!dir.exists()) return

        val folderNode = ArchLibFilesysItem(library, path)
        folderStack.last().putChild(folderNode)
        folderStack.add(folderNode)

        val entries = dir.listFiles()?.filter { it -> it.isDirectory }?.sortedBy { it -> it.name } ?: emptyList()
        val subDirs = mutableListOf<File>()

        entries.forEach { dir ->
            val fn = dir.name
            when  {
                // Avoid the usual culprits: hidden files, directories starting with a dot.
                fn.startsWith(".") -> {}

                // It's an archetype directory; it will have at least one child of form vN
                ArchetypeHrid.isValidOpenRef(fn) -> {
                    dir.listFiles()?.filter { it -> it.isDirectory }?.forEach {versionDir ->
                        // read full id from a file called 'id' in the version directory
                        val idFile = File(versionDir, "id")
                        if (!idFile.exists())
                            library.logger.error{"missing id file in archetype directory $dir"}
                        else {
                            val archId = ArchetypeHrid.makeFromString(idFile.readText().trim())
                            when {
                                !ArchetypeEnv.hasModelForArchetypeId(archId) ->
                                    library.logger.warn{"no RM model loaded for archetype id '${archId.physicalId}' in ${versionDir.path}"}

                                archPhysIdIndex.containsKey(archId.physicalId) ->
                                    library.logger.warn{"duplicate archetype id '$archId' at ${versionDir.path}"}

                                else -> {
                                    val ara = if (readArtefactType(versionDir) == AmmDefinitions.ARTEFACT_TYPE_TEMPLATE)
                                        ArchLibTemplate(library, versionDir.path, archId).also { it -> putOverlays(library, it) }
                                    else
                                        ArchLibAuthoredArchetype(library, versionDir.path, archId)

                                    archPhysIdIndex[archId.physicalId] = ara
                                    // every artefact in the tree of its folders, specialised ones (e.g. all
                                    // templates) too (they are also under their parents in the semantic tree)
                                    folderNode.putChild(ara)
                                }
                            }
                        }
                    }
                }

                // should be a directory named after an RM class (e.g. "CLUSTER")
                else -> subDirs.add(dir)
            }
        }

        subDirs.forEach {subDir ->
            getShreddedArchetypesInFolder(library, subDir.path)
        }

        folderStack.removeAt(folderStack.size - 1)
    }

    companion object {
        private const val ARTEFACT_TYPE_KEY: String = "artefact_type"
    }
}
