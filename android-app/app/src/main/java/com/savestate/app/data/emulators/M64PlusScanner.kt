package com.savestate.app.data.emulators

import com.savestate.app.data.model.DetectedGame

/**
 * M64Plus FZ (Nintendo 64). Each game has its own folder:
 *
 *   GameData/<name> <country> <MD5>/SramData/    .eep .sra .fla .mpk
 *                                  /SlotSaves/   .st0 ... .st9
 *                                  /AutoSaves/   <date and time>.sav
 *                                  /UserSaves/   states with a name chosen by the user
 *
 * The name of the folder is only the MD5 when the storage does not accept the long one. With
 * the option "flat game data" the files are directly in GameData, as in old versions, which
 * also had SlotSaves and AutoSaves next to it.
 *
 * The folder is one chosen by the user, or /data/data, which only root can open.
 */
object M64PlusScanner : SaveScanner {

    private val GAME_FOLDER = Regex("^(?:(.+) )?([0-9A-Fa-f]{32})$")
    private val COUNTRY = Regex("^(.+) \\(?([^ ()]{1,3})\\)?$")
    private val SAVE_FILE = Regex(
        "^(.+)\\.(sra|eep|fla|mpk|fzs|st\\d+|pj\\d*(\\.zip)?)$", RegexOption.IGNORE_CASE
    )

    /** Folder of a game -> what the user reads. */
    private val PARTS = listOf(
        "SramData" to "Saves",
        "SlotSaves" to "Save States",
        "AutoSaves" to "Auto Saves",
        "UserSaves" to "User Saves"
    )

    val ENDINGS = listOf("\\.pj\\d*\\.zip")

    /** "Zelda.sra", "Zelda.st3" -> "Zelda" */
    fun romBaseName(fileName: String): String? = SAVE_FILE.matchEntire(fileName)?.groupValues?.get(1)

    override fun scan(folder: ScanFolder): List<DetectedGame> {
        folder.folder("GameData")?.let { gameData ->
            return gamesIn(gameData) +
                listOf("SlotSaves", "AutoSaves").mapNotNull(folder::folder).flatMap { filesIn(it, " (${it.name})") }
        }
        if (isGame(folder)) return partsOf(folder)
        return gamesIn(folder).ifEmpty { folder.asUnknownSave() }
    }

    /** [gameData] can also be a folder with only files, as old versions made them. */
    private fun gamesIn(gameData: ScanFolder): List<DetectedGame> =
        gameData.folders.filter(::isGame).flatMap(::partsOf) + filesIn(gameData, "")

    private fun filesIn(folder: ScanFolder, label: String) =
        folder.filesByGame(::romBaseName).map { (game, files) ->
            folder.asSaveOf(game, files, game, "$game$label")
        }

    private fun isGame(folder: ScanFolder) =
        GAME_FOLDER.matches(folder.name) || folder.folder("SramData") != null

    private fun partsOf(game: ScanFolder): List<DetectedGame> = PARTS.mapNotNull { (name, label) ->
        game.folder(name)?.takeIf { it.files.isNotEmpty() }?.asSave("${game.name}/$name", "${titleOf(game)} ($label)")
    }

    /** "SUPER MARIO 64 U 20B8..." -> "SUPER MARIO 64 (U)" */
    private fun titleOf(game: ScanFolder): String {
        val header = GAME_FOLDER.matchEntire(game.name)?.groupValues?.get(1)
        if (header.isNullOrEmpty()) {
            return game.folder("SramData")?.files?.firstNotNullOfOrNull { romBaseName(it.name) } ?: game.name
        }
        val (title, country) = COUNTRY.matchEntire(header)?.destructured ?: return header
        return "$title ($country)"
    }
}
