package com.savestate.app.data.emulators

import com.savestate.app.data.model.DetectedGame

/**
 * RetroArch (many consoles). The files have the name of the ROM:
 *
 *   saves/[folder/][core/]<ROM>.srm, .sav, .rtc...
 *   states/[folder/][core/]<ROM>.state, .state1, .state.auto, .state.png...
 *
 * The folder with the name of the core is there by default; the one with the name of the
 * folder of the ROM is an option. A profile always keeps the main folder ("saves") and the
 * name of the ROM, so it still finds its files when the user changes these options.
 */
object RetroArchScanner : SaveScanner {

    // Extensions that are NOT save data (skip these when scanning the saves folder)
    private val IGNORED_EXTENSIONS = setOf(
        "cfg", "opt", "lpl", "png", "jpg", "jpeg", "bmp",
        "log", "txt", "xml", "json", "ini", "bak"
    )

    private val STATE = Regex("^(.+)\\.state(\\d+|\\.auto)?(\\.png)?$")

    /** Memory cards that some cores use for all the games. */
    private val SHARED_CARD = Regex(
        "^(vmu_save_[A-D][12]|Mcd00\\d|.*shared_card_\\d|pcsx-card\\d)$", RegexOption.IGNORE_CASE
    )

    /** "<folder of the ROM>/<core>". Deeper there are the own folders of some cores. */
    private const val MAX_LEVELS = 2

    /**
     * Extract the base ROM name from a file in the saves/ directory.
     * Accepts any file with an extension, excluding known non-save types.
     * Returns null if the file should be skipped.
     */
    fun getSaveBaseName(fileName: String): String? {
        val dotIndex = fileName.lastIndexOf('.')
        if (dotIndex <= 0) return null
        if (fileName.substring(dotIndex + 1).lowercase() in IGNORED_EXTENSIONS) return null
        return fileName.substring(0, dotIndex)
    }

    /** "Zelda.state1" -> "Zelda", null for files that are not save states. */
    fun getStateBaseName(fileName: String): String? = STATE.matchEntire(fileName)?.groupValues?.get(1)

    override fun scan(folder: ScanFolder): List<DetectedGame> {
        val saves = folder.folder("saves")
        val states = folder.folder("states")
        val inner = folder.folder("RetroArch")
        return when {
            saves != null || states != null || inner != null ->
                saves?.let(::savesIn).orEmpty() + states?.let(::statesIn).orEmpty() + inner?.let(::scan).orEmpty()
            folder.isNamed("states") -> statesIn(folder)
            else -> savesIn(folder)
        }
    }

    /** The user can also keep the states in the same folder, so they count too. */
    private fun savesIn(folder: ScanFolder): List<DetectedGame> =
        games(folder) { getStateBaseName(it) ?: getSaveBaseName(it) }.map { (game, files) ->
            val name = if (SHARED_CARD.matches(game)) "Memory card $game, $SHARED" else game
            folder.asSaveOf(game, files, game, name)
        }

    private fun statesIn(folder: ScanFolder): List<DetectedGame> =
        games(folder, ::getStateBaseName).map { (game, files) ->
            folder.asSaveOf(game, files, game, "$game (Save States)")
        }

    private fun games(folder: ScanFolder, gameOf: (String) -> String?): Map<String, List<ScanFile>> {
        val games = LinkedHashMap<String, MutableList<ScanFile>>()
        fun visit(current: ScanFolder, levels: Int) {
            current.filesByGame(gameOf).forEach { (game, files) -> games.getOrPut(game) { ArrayList() } += files }
            if (levels > 0) current.folders.forEach { visit(it, levels - 1) }
        }
        visit(folder, MAX_LEVELS)
        return games
    }
}
