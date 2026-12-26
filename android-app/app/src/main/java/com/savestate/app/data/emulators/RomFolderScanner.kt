package com.savestate.app.data.emulators

import com.savestate.app.data.model.DetectedGame

/**
 * For the emulators that write their saves next to the ROMs, each with the name of the game file
 * without its extension: "Zelda.nds" has "Zelda.sav". The user can choose another folder in all
 * of them, but the one that is scanned can always be full of ROMs, which are never part of a
 * save. This is why the entries of these emulators use only [endings], never the common ones.
 *
 * @param saves what follows the name of the game in the name of a save, as regular expressions
 * @param states the same for the save states
 * @param roms extensions of the games of this emulator
 * @param sharedSaves names, in small letters, of the saves that are not of one game
 */
class RomFolderScanner(
    saves: List<String>,
    states: List<String>,
    private val roms: Set<String>,
    private val sharedSaves: Set<String> = emptySet()
) : SaveScanner {

    val endings = saves + states

    private val save = nameWith(saves)
    private val state = nameWith(states)
    private val otherRoms = ALL_ROMS - roms

    /** "Zelda.sav" -> "Zelda", null for a ROM and all the other files */
    fun gameOf(fileName: String): String? = (save.matchEntire(fileName) ?: state.matchEntire(fileName))?.groupValues?.get(1)

    override fun scan(folder: ScanFolder): List<DetectedGame> {
        val games = folder.withFoldersBelow(LEVELS).flatMap { place -> gamesIn(place).map { place to it } }
        val sameName = games.groupingBy { it.second.gameName }.eachCount()
        return games.map { (place, game) ->
            if (sameName.getValue(game.gameName) == 1) game else game.copy(gameName = "${game.gameName} (${place.name})")
        }
    }

    private fun gamesIn(place: ScanFolder): List<DetectedGame> {
        val extensions = place.files.groupBy({ it.name.substringBeforeLast('.').lowercase() }, { it.name.substringAfterLast('.').lowercase() })
        return place.filesByGame(::gameOf)
            .filterKeys { !isOfAnotherConsole(extensions[it.lowercase()].orEmpty()) }
            .map { (game, files) -> place.asSaveOf(game, files, game, nameOf(game, files, place)) }
    }

    private fun nameOf(game: String, files: List<ScanFile>, place: ScanFolder): String = when {
        game.lowercase() in sharedSaves -> "$game, $SHARED"
        // The other autosave slots of the .emu series: <ROM>/saves/<slot>/auto.sav
        game == "auto" && place.parent?.isNamed("saves") == true && place.parent.parent != null ->
            "${place.parent.parent.name} (slot ${place.name})"
        files.any { save.matches(it.name) } -> game
        else -> "$game (Save States)"
    }

    /**
     * Many emulators write "<ROM>.sav": next to "Zelda.gba" it is not a save of a DS game.
     * What is in an archive is not known, so there the save is shown.
     */
    private fun isOfAnotherConsole(extensions: List<String>) =
        extensions.any { it in otherRoms } && extensions.none { it in roms || it in ARCHIVES }

    private fun ScanFolder.withFoldersBelow(levels: Int): List<ScanFolder> =
        listOf(this) + if (levels == 0) emptyList() else folders.flatMap { it.withFoldersBelow(levels - 1) }

    companion object {
        /** The ROMs can be sorted into folders, and the slots of the .emu series are three levels down. */
        private const val LEVELS = 4

        val DS = setOf("nds", "dsi", "ids")
        val GBA = setOf("gba")
        val GB = setOf("gb", "gbc", "dmg")
        val NES = setOf("nes", "unf", "unif", "fds")
        val SNES = setOf("sfc", "smc", "swc", "fig", "mgd")
        val MD = setOf("md", "smd", "gen", "sms")
        val PCE = setOf("pce", "sgx")
        val WS = setOf("ws", "wsc")
        val NGP = setOf("ngp", "ngc", "npc", "ngpc")
        val LYNX = setOf("lnx", "lyx")
        val ATARI_2600 = setOf("a26")
        val MSX = setOf("mx1", "mx2", "col")
        val C64 = setOf("d64", "d71", "d81", "g64", "t64", "prg", "crt")
        private val N64 = setOf("n64", "z64", "v64")

        /** Without .bin, .rom, .cue, .chd and others that more than one console uses. */
        private val ALL_ROMS = DS + GBA + GB + NES + SNES + MD + PCE + WS + NGP + LYNX + ATARI_2600 + MSX + C64 + N64 + "gg"
        private val ARCHIVES = setOf("zip", "7z", "rar")

        /** The shortest name before one of the [endings]: "Zelda.fds.sav" is of "Zelda". */
        private fun nameWith(endings: List<String>) =
            Regex(if (endings.isEmpty()) "(?!)" else "^(.+?)(?:${endings.joinToString("|")})$", RegexOption.IGNORE_CASE)
    }
}
