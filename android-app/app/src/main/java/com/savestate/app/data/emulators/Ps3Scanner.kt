package com.savestate.app.data.emulators

import com.savestate.app.data.SfoParser
import com.savestate.app.data.model.DetectedGame

/**
 * aPS3e and ARMSX3 (PlayStation 3), two copies of RPCS3 with the same folders:
 *
 *   config/dev_hdd0/home/<user>/savedata/<save>/   one save, always with a PARAM.SFO: RPCS3 does
 *                                                  not show a folder without it. A game can have
 *                                                  more than one: BLUS30443-SAVE00, BLUS30443-SYS
 *
 * <user> is a number of 8 digits. Next to savedata there are the trophies (trophy) and the
 * licences of the games (exdata), which are not saves. Not here also config/savestates: a save
 * state can be read only by the version that made it, and is as large as the memory of a PS3.
 */
object Ps3Scanner : SaveScanner {

    private val USER = Regex("^\\d{8}$")
    private val GAME_FOLDER = Regex("^([A-Z]{4}\\d{5})[-_ ]*(.*)$")
    private val SPACES = Regex("\\s+")

    private class Save(val folder: ScanFolder, val title: String, val user: String?) {
        val gameId = GAME_FOLDER.matchEntire(folder.name)?.groupValues?.get(1) ?: folder.name
        val ending = GAME_FOLDER.matchEntire(folder.name)?.groupValues?.get(2).orEmpty()
    }

    override fun scan(folder: ScanFolder): List<DetectedGame> {
        val saves = saveFolders(folder).flatMap { savedata ->
            savedata.folders.mapNotNull { save -> titleOf(save)?.let { Save(save, it, savedata.parent?.name) } }
        }
        val severalUsers = saves.distinctBy { it.user }.size > 1
        return saves.groupBy { it.user to it.title }.values.flatMap { sameTitle ->
            sameTitle.map { save ->
                val name = save.title + if (sameTitle.size > 1) " (${whichOne(save, sameTitle)})" else ""
                save.folder.asSave(
                    save.folder.name, if (severalUsers) "$name (user ${save.user})" else name, save.folder.countAllFiles()
                )
            }
        }
    }

    /** The savedata folders of all the users, for each folder that the user can have picked. */
    private fun saveFolders(folder: ScanFolder): List<ScanFolder> {
        val config = folder.folder("config") ?: folder
        val drive = config.folder("dev_hdd0") ?: config
        val home = drive.folder("home") ?: drive
        // In capital letters it is the folder of a PSP.
        if (home.name == "savedata") return listOf(home)
        return (home.folders + home).filter { USER.matches(it.name) }.mapNotNull { it.folder("savedata") }
    }

    /** The name of the game of a save, null when the folder is not a save. */
    private fun titleOf(save: ScanFolder): String? {
        val sfo = save.files.firstOrNull { it.name.equals("PARAM.SFO", ignoreCase = true) } ?: return null
        // Some games write their name on two lines.
        return SfoParser.parseFromBytes(save.read(sfo.name))?.replace(SPACES, " ")?.trim()?.ifEmpty { null }
            ?: GAME_FOLDER.matchEntire(save.name)?.groupValues?.get(1) ?: save.name
    }

    /** "SAVE00", or the whole name of the folder when two games (two regions) have the same title. */
    private fun whichOne(save: Save, sameTitle: List<Save>): String =
        save.ending.takeIf { it.isNotEmpty() && sameTitle.all { other -> other.gameId == save.gameId } } ?: save.folder.name
}
