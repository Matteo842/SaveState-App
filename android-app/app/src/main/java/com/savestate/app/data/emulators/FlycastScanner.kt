package com.savestate.app.data.emulators

import com.savestate.app.data.model.DetectedGame

/**
 * Flycast (Dreamcast, Naomi, Atomiswave). Everything is in "data":
 *
 *   vmu_save_A1.bin ... vmu_save_D2.bin       memory cards for all the games
 *   <game id>_vmu_save_A1.bin                 memory card of one game, when the option is on
 *   <ROM file>.nvmem, .eeprom, .card...       arcade games: <ROM file> has its extension
 *   <ROM>.state, <ROM>_1.state ... _99.state  save states: <ROM> is without extension
 *
 * dc_nvmem.bin and the BIOS files are of the console. Names from core/oslib/oslib.cpp and
 * core/hw/naomi of Flycast.
 */
object FlycastScanner : SaveScanner {

    private const val CARDS = "vmu_save"
    private const val ARCADE_ENDING =
        "(-main|-jp|-us|-exp)?\\.(nvmem2?|eeprom)|(-p\\d)?\\.card|(-p\\d)?\\.rfid\\d+|-hopper\\.bin"

    private val SHARED_CARD = Regex("^vmu_save_[A-D][12]\\.bin$", RegexOption.IGNORE_CASE)
    private val GAME_CARD = Regex("^(.+)_vmu_save_[A-D][12]\\.bin$", RegexOption.IGNORE_CASE)
    private val ARCADE = Regex("^(.+\\.[^.]+?)($ARCADE_ENDING)$", RegexOption.IGNORE_CASE)
    private val STATE = Regex("^(.+?)(_\\d{1,2})?\\.state$", RegexOption.IGNORE_CASE)

    /** All of them: nothing else in "data" is a save, and there can be a BIOS with the name of a game. */
    val ENDINGS = listOf("_[A-D][12]\\.bin", "_vmu_save_[A-D][12]\\.bin", ARCADE_ENDING, "(_\\d{1,2})?\\.state")

    /** What the names of the files of one save have in common, null for files that are not saves. */
    fun ownerOf(fileName: String): String? = when {
        SHARED_CARD.matches(fileName) -> CARDS
        else -> listOf(GAME_CARD, ARCADE, STATE).firstNotNullOfOrNull { it.matchEntire(fileName)?.groupValues?.get(1) }
    }

    override fun scan(folder: ScanFolder): List<DetectedGame> {
        val data = folder.folder("data") ?: folder
        val (states, saves) = data.files.map { it.name }.partition { it.endsWith(".state", ignoreCase = true) }
        return found(data, saves, "Save") + found(data, states, "Save States")
    }

    private fun found(data: ScanFolder, names: List<String>, label: String): List<DetectedGame> {
        val wanted = names.toSet()
        return data.filesByGame { name -> if (name in wanted) ownerOf(name) else null }.map { (owner, files) ->
            data.asSaveOf(owner, files, owner, if (owner == CARDS) "Memory cards, $SHARED" else "$owner ($label)")
        }
    }
}
