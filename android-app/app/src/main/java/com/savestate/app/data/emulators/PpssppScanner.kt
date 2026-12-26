package com.savestate.app.data.emulators

import com.savestate.app.data.SfoParser
import com.savestate.app.data.model.DetectedGame

/**
 * PPSSPP (PSP). In the memory stick folder:
 *
 *   PSP/SAVEDATA/<disc id><ending>/   one save, always with a PARAM.SFO. A game can have more
 *                                     than one: ULUS10041DATA00, ULUS10041PROFILE00...
 *   PSP/PPSSPP_STATE/<disc id>_<version>_<slot>.ppst, with .jpg, .undo.ppst, .undo.jpg and
 *                                     .name.txt next to it. load_undo.ppst is of no game.
 *
 * Names from Core/SaveState.cpp of PPSSPP.
 */
object PpssppScanner : SaveScanner {

    /** "ULUS10041", "ULUS10041DATA00" */
    private val GAME_FOLDER = Regex("^[A-Z]{4}\\d{5}.*$")
    private val STATE = Regex("^(.+_[^_]+)_\\d+\\.ppst$")
    private const val DISC_ID_LENGTH = 9

    val ENDINGS = listOf("_\\d+\\.(undo\\.)?(ppst|jpg)", "_\\d+\\.name\\.txt")

    /** "ULUS10041_1.01_0.ppst" -> "ULUS10041_1.01" */
    fun gameOfState(fileName: String): String? = STATE.matchEntire(fileName)?.groupValues?.get(1)

    override fun scan(folder: ScanFolder): List<DetectedGame> {
        val psp = folder.folder("PSP") ?: folder
        val saves = psp.folder("SAVEDATA")
        val states = psp.folder("PPSSPP_STATE")
        if (saves == null && states == null) return savesIn(folder) + statesIn(folder)
        return saves?.let(::savesIn).orEmpty() + states?.let(::statesIn).orEmpty()
    }

    private fun savesIn(savedata: ScanFolder): List<DetectedGame> {
        val saves = savedata.folders.filter { GAME_FOLDER.matches(it.name) || sfoIn(it) != null }
        val savesPerGame = saves.groupingBy { discId(it.name) }.eachCount()
        return saves.map { save ->
            val discId = discId(save.name)
            val title = titleOf(save) ?: GameNames.psp(discId) ?: discId
            val ending = save.name.removePrefix(discId)
            val isOnlyOne = savesPerGame.getValue(discId) == 1 || ending.isEmpty()
            save.asSave(save.name, if (isOnlyOne) title else "$title ($ending)")
        }
    }

    private fun discId(folderName: String) =
        if (GAME_FOLDER.matches(folderName)) folderName.take(DISC_ID_LENGTH) else folderName

    private fun sfoIn(save: ScanFolder) = save.files.firstOrNull { it.name.equals("PARAM.SFO", ignoreCase = true) }

    private fun titleOf(save: ScanFolder): String? =
        sfoIn(save)?.let { SfoParser.parseFromBytes(save.read(it.name)) }?.ifBlank { null }

    private fun statesIn(folder: ScanFolder): List<DetectedGame> =
        folder.filesByGame(::gameOfState).map { (game, files) ->
            val name = GameNames.psp(game.take(DISC_ID_LENGTH)) ?: game
            folder.asSaveOf(game, files, game, "$name (Save States)")
        }
}
