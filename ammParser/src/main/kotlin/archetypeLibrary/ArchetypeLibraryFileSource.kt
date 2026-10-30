package org.splashform.archetypeLibrary

import archetypeLibrary.ArchetypeEnv
import obsolete.ArchetypeMiniParser
import org.splashform.aom2.model.archetype.ArchetypeHrid
import org.splashform.grammarUtils.Logger
import java.io.File

/**
 * Access to a shredded file archetype library, usually a sub-directory of a repository, which may have multiple
 * libraries..
 *
 * Converted from the Eiffel `ARCHETYPE_FILE_SOURCE`.
 *
 * Not converted (see also [ArchetypeLibrarySource]'s class doc):
 *  - ADL 1.4 (`.adl`) file handling in the directory walk, and the one-time `.vN.adls` →
 *    `.vN.M.P.adls` filename migration — both legacy, out of scope.
 *  - The error-collection side of `put_archetype_from_file`/the directory walk (`errors.add_*`)
 *    — logged via [Logger] instead.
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

    override fun populate() {
        archPhysIdIndex.clear()
        resetItemTree()
        folderStack.clear()
        folderStack.add(itemTree) // root node in tree
        getShreddedArchetypesInFolder(fullPath)
    }

//    override fun putArchetypeFromFile(fullPath: String) {
//        lastAddedArchetype = null
//        val thumbnail = ArchetypeMiniParser.parse(fullPath)
//
//        if (thumbnail.hasErrors())
//            Logger.warn{"failed to parse archetype header in $fullPath; errors:\n${thumbnail.parseErrors}"}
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

    private fun getShreddedArchetypesInFolder(path: String) {
        val dir = File(path)
        if (!dir.exists()) return

        val folderNode = ArchLibFilesysItem(path)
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
                            Logger.error{"missing id file in archetype directory $dir"}
                        else {
                            val archId = ArchetypeHrid.makeFromString(idFile.readText().trim())
                            when {
                                !ArchetypeEnv.hasModelForArchetypeId(archId) ->
                                    Logger.warn{"no RM model loaded for archetype id '${archId.physicalId}' in ${versionDir.path}"}

                                archPhysIdIndex.containsKey(archId.physicalId) ->
                                    Logger.warn{"duplicate archetype id '$archId' at ${versionDir.path}"}

                                else -> {
                                    val ara = ArchLibAuthoredArchetype(versionDir.path, this, archId)
                                    archPhysIdIndex[archId.physicalId] = ara
                                    if (!ara.isSpecialised)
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
            getShreddedArchetypesInFolder(subDir.path)
        }

        folderStack.removeAt(folderStack.size - 1)
    }

}
