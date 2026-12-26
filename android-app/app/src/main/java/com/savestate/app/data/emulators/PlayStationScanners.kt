package com.savestate.app.data.emulators

import com.savestate.app.data.model.DetectedGame

/**
 * DuckStation (PlayStation):
 *
 *   memcards/shared_card_1.mcd            for all the games
 *   memcards/<serial or title>_1.mcd      for one game
 *   savestates/<serial>_1.sav, <serial>_resume.sav
 *   savestates/savestate_1.sav            "global" states, not tied to a game
 *
 * Names from the source of the desktop version; the one of the Android app is not public.
 */
object DuckStationScanner : SaveScanner {

    private val STATE = Regex("^(.+)_(\\d+|resume)\\.sav$")
    private val CARD = Regex("^(.+)_[1-8]\\.mcd$", RegexOption.IGNORE_CASE)
    private const val SHARED_CARDS = "shared_card"
    private const val GLOBAL_STATES = "savestate"

    // Only for DuckStation: in RetroArch "Mario_1.sav" is the game "Mario_1".
    val ENDINGS = listOf("_(\\d+|resume)\\.(sav|bak)", "_[1-8]\\.mcd")

    /** "SLUS-00594_1.sav" and "SLUS-00594_resume.sav" -> "SLUS-00594" */
    fun getStateGameId(fileName: String): String? = STATE.matchEntire(fileName)?.groupValues?.get(1)

    /** "Ridge Racer (USA)_1.mcd" -> "Ridge Racer (USA)" */
    fun gameOfCard(fileName: String): String? = when {
        !fileName.endsWith(".mcd", ignoreCase = true) -> null
        else -> CARD.matchEntire(fileName)?.groupValues?.get(1) ?: fileName.dropLast(4)
    }

    override fun scan(folder: ScanFolder): List<DetectedGame> {
        val cards = folder.folder("memcards")
        val states = folder.folder("savestates")
        if (cards != null || states != null) return cards?.let(::cardsIn).orEmpty() + states?.let(::statesIn).orEmpty()
        return (cardsIn(folder) + statesIn(folder)).ifEmpty { folder.asUnknownSave() }
    }

    private fun cardsIn(folder: ScanFolder) = folder.filesByGame(::gameOfCard).map { (game, files) ->
        val name = if (game == SHARED_CARDS) "Memory cards, $SHARED" else "$game (Memory Card)"
        folder.asSaveOf(game, files, game, name)
    }

    private fun statesIn(folder: ScanFolder) = folder.filesByGame(::getStateGameId).map { (game, files) ->
        val name = if (game == GLOBAL_STATES) "Global save states, $SHARED" else "$game (Save States)"
        folder.asSaveOf(game, files, game, name)
    }
}
