package com.savestate.app.data.emulators

import com.savestate.app.data.model.DetectedGame

/**
 * DraStic (Nintendo DS):
 *
 *   backup/<ROM>.dsv                              the save of the game
 *   savestates/<ROM>_<slot>.dss, <ROM>.ds<slot>   save states
 *
 * The two folders give two separate entries: a profile has one folder, and one that joins
 * them would leave out the files of the other.
 */
object DraSticScanner : SaveScanner {

    private val SAVE = Regex("^(.+)\\.(dsv|dss|dst|ds\\d)$", RegexOption.IGNORE_CASE)
    private val NUMBERED_STATE = Regex("^(.+)_\\d+\\.dss$", RegexOption.IGNORE_CASE)

    val ENDINGS = listOf("_\\d+\\.dss")

    /** "Zelda.dsv", "Zelda.ds2" -> "Zelda" */
    fun romBaseName(fileName: String): String? = SAVE.matchEntire(fileName)?.groupValues?.get(1)

    /** "Zelda_0.dss", "Zelda.ds2" -> "Zelda" */
    fun gameOfState(fileName: String): String? =
        NUMBERED_STATE.matchEntire(fileName)?.groupValues?.get(1) ?: romBaseName(fileName)

    override fun scan(folder: ScanFolder): List<DetectedGame> {
        val saves = folder.folder("backup")
        val states = folder.folder("savestates")
        return when {
            saves != null || states != null -> saves?.let(::savesIn).orEmpty() + states?.let(::statesIn).orEmpty()
            folder.isNamed("backup") -> savesIn(folder)
            folder.isNamed("savestates") -> statesIn(folder)
            else -> folder.filesByGame(::gameOfState)
                .map { (game, files) -> folder.asSaveOf(game, files, game, game) }
                .ifEmpty { folder.asUnknownSave() }
        }
    }

    private fun savesIn(folder: ScanFolder) = folder.filesByGame(::romBaseName).map { (game, files) ->
        folder.asSaveOf(game, files, game, game)
    }

    private fun statesIn(folder: ScanFolder) = folder.filesByGame(::gameOfState).map { (game, files) ->
        folder.asSaveOf(game, files, game, "$game (Save States)")
    }
}
