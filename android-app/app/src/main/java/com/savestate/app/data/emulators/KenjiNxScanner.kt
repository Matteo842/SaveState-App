package com.savestate.app.data.emulators

import com.savestate.app.data.model.DetectedGame

/**
 * Kenji-NX (Nintendo Switch), made from Ryujinx:
 *
 *   bis/user/save/<16 hex, only a number>/0/            the saves
 *                                         1/            working copy of the saves
 *                                         ExtraData0    of which game, user and kind they are
 *                                         TITLEID.txt   id and name of the game, not always there
 *
 * ExtraData0 starts with a SaveDataAttribute (LibHac): id of the game (8 bytes), of the user (16),
 * of the save (8), type (1). When it is not valid, Kenji-NX repairs it each time it is opened.
 * It is the only thing used here to tell the game. TITLEID.txt is written into a folder that
 * is "most likely" the right one, so only the name is taken from it, when the id is the same.
 */
object KenjiNxScanner : SaveScanner, NumberedFolders {

    /** The rest is of the emulator, and has to stay as it is in its folder. */
    val SAVED_FILES = Regex("[01]/.+")

    private val HEX16 = Regex("^[0-9a-fA-F]{16}$")
    private const val OWNER_FILE = "ExtraData0"
    private const val NAME_FILE = "TITLEID.txt"

    /** Downloaded news, temporary files and cache. */
    private val NOT_SAVES = setOf(2, 4, 5, 6)

    override fun scan(folder: ScanFolder): List<DetectedGame> {
        val save = folder.below("bis", "user", "save") ?: folder.below("user", "save") ?: folder.folder("save") ?: folder
        val numbered = save.folders.filter { HEX16.matches(it.name) }.ifEmpty { listOf(save).filter { HEX16.matches(it.name) } }
        val games = numbered.mapNotNull { place -> save(place)?.let { place to it } }
        val sameName = games.groupingBy { it.second.gameName }.eachCount()
        // Of two users, or of a user and of the console.
        return games.map { (place, game) ->
            if (sameName.getValue(game.gameName) == 1) game else game.copy(gameName = "${game.gameName} (save ${number(place)})")
        }
    }

    private fun save(folder: ScanFolder): DetectedGame? {
        val count = folder.folder("0")?.countAllFiles()?.takeIf { it > 0 } ?: return null
        val owner = ownerOf(folder)
            ?: return folder.asSave(folder.name, "Unknown game, save ${number(folder)} (open Kenji-NX once, then search again)", count)
        if (owner.type in NOT_SAVES) return null
        return folder.asSave(owner.game, nameOf(folder, owner.game), count).copy(saveOwner = owner.toText())
    }

    override fun ownerOf(folder: ScanFolder): SaveOwner? {
        if (folder.files.none { it.name == OWNER_FILE }) return null
        val data = folder.read(OWNER_FILE).takeIf { it.size > 0x20 } ?: return null
        fun hex(bytes: List<Byte>) = bytes.joinToString("") { "%02X".format(it) }
        // The numbers have their last byte first.
        val game = hex(data.slice(0 until 8).reversed()).takeIf { id -> id.any { it != '0' } } ?: return null
        return SaveOwner(game, data[0x20].toInt(), hex(data.slice(8 until 24)))
    }

    private fun nameOf(folder: ScanFolder, game: String): String {
        val lines = if (folder.files.none { it.name == NAME_FILE }) emptyList()
            else folder.read(NAME_FILE).toString(Charsets.UTF_8).lines().map { it.trim() }
        val written = lines.getOrNull(1)?.takeIf { lines[0].equals(game, ignoreCase = true) && it.isNotEmpty() && it != "Unknown" }
        return written ?: GameNames.switch(game) ?: game
    }

    private fun number(folder: ScanFolder) = folder.name.trimStart('0').ifEmpty { "0" }
}
