package org.splashform.archetypeLibrary

import archetypeLibrary.ArchetypeEnv
import org.splashform.aom2.model.archetype.AmmDefinitions
import org.splashform.grammarUtils.Logger
import java.io.File

/**
 * Directory representation of a file-system archetype repository. Converted from the Eiffel
 * `ARCHETYPE_FILE_SOURCE`.
 *
 * [dirName] null constructs an empty, "adhoc" source (the Eiffel original's separate
 * `make_adhoc` creation routine) — the two Eiffel creation routines collapse to one Kotlin
 * constructor since they're disambiguated by the presence of the argument.
 *
 * Not converted (see also [ArchetypeLibrarySource]'s class doc):
 *  - ADL 1.4 (`.adl`) file handling in the directory walk, and the one-time `.vN.adls` →
 *    `.vN.M.P.adls` filename migration — both legacy, out of scope.
 *  - The error-collection side of `put_archetype_from_file`/the directory walk (`errors.add_*`)
 *    — logged via [Logger] instead.
 */
class ArchetypeFileSource(dirName: String? = null) : ArchetypeLibrarySource() {

    override val fullPath: String = dirName ?: ""

    init {
        if (dirName != null) {
            require(isValidDirectory(dirName))
        }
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
        folderStack.add(itemTree)
        getArchetypesInFolder(fullPath)
    }

    override fun putArchetypeFromFile(fullPath: String) {
        lastAddedArchetype = null
        val thumbnail = ArchetypeMiniParser.parse(fullPath)

        if (thumbnail.hasErrors())
            Logger.warn{"failed to parse archetype header in $fullPath; errors:\n${thumbnail.parseErrors}"}
        else {
            val physicalId = thumbnail.archetypeId.physicalId
            when {
                !ArchetypeEnv.hasModelForArchetypeId(thumbnail.archetypeId) ->
                    Logger.warn { "no RM model loaded for archetype id '$physicalId' in $fullPath" }

                archPhysIdIndex.containsKey(physicalId) ->
                    Logger.trace { "archetype '$physicalId' already indexed" }

                else -> {
                    val ara = ArchLibAuthoredArchetype(fullPath, this, thumbnail)
                    archPhysIdIndex[physicalId] = ara
                    lastAddedArchetype = ara
                }
            }
        }
    }

    override fun readTextFromFile(fullPath: String) {
        text = File(fullPath).readText()
        textTimestamp = File(fullPath).lastModified()
    }

    override fun saveTextToFile(fullPath: String, text: String) {
        val file = File(fullPath)
        file.writeText(text)
        textTimestamp = file.lastModified()
    }

    private val folderStack: MutableList<ArchLibItem> = mutableListOf()

    private fun getArchetypesInFolder(path: String) {
        val dir = File(path)
        if (!dir.exists()) return

        val folderNode = ArchLibFilesysItem(path)
        folderStack.last().putChild(folderNode)
        folderStack.add(folderNode)

        val entries = dir.listFiles()?.sortedBy { it -> it.name } ?: emptyList()
        val subDirs = mutableListOf<File>()

        entries.forEach { entry ->
            val fn = entry.name

            when  {
                fn.startsWith(".") -> {}
                entry.isDirectory -> {subDirs.add(entry)}
                !fn.endsWith(AmmDefinitions.FILE_EXTENSION_ARCHETYPE_SOURCE, ignoreCase = true) -> {}
                else -> {
                    val archFullPath = entry.path
                    val thumbnail = ArchetypeMiniParser.parse(archFullPath)
                    if (thumbnail.hasErrors())
                        Logger.warn{"failed to parse archetype header in $fullPath; errors:\n${thumbnail.parseErrors}"}
                    else {
                        val archId = thumbnail.archetypeId.physicalId
                        when {
                            !ArchetypeEnv.hasModelForArchetypeId(thumbnail.archetypeId) ->
                                Logger.warn{"no RM model loaded for archetype id '${thumbnail.archetypeId.physicalId}' in $archFullPath"}

                            archPhysIdIndex.containsKey(archId) ->
                                Logger.warn{"duplicate archetype id '$archId' at $archFullPath"}

                            else -> {
                                val ara = ArchLibAuthoredArchetype(archFullPath, this, thumbnail)
                                archPhysIdIndex[archId] = ara
                                if (!ara.isSpecialised)
                                    folderNode.putChild(ara)
                            }
                        }
                    }
                }
            }
        }

        subDirs.forEach {subDir ->
            getArchetypesInFolder(subDir.path)
        }

        folderStack.removeAt(folderStack.size - 1)
    }

}
