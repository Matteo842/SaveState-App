package com.savestate.app.data.emulators

import com.savestate.app.data.SfoParser
import com.savestate.app.data.model.DetectedGame

/**
 * Lemuroid (many consoles). Names from its SavesManager.kt and StatesManager.kt:
 *
 *   saves/<ROM without extension>.srm
 *   states/<core>/<ROM file>.state, .slot1 ... .slot4, each one also with .metadata
 *
 * "state-previews" has only pictures, which Lemuroid makes again.
 */
object LemuroidScanner : SaveScanner {

    private val STATE = Regex("^(.+)\\.(state|slot\\d+)(\\.metadata)?$")

    val ENDINGS = listOf("\\.srm", "\\.(state|slot\\d+)(\\.metadata)?")

    /** "Zelda.srm" -> "Zelda" */
    fun gameOfSave(fileName: String): String? =
        if (fileName.endsWith(".srm")) fileName.dropLast(4).ifEmpty { null } else null

    /** "Zelda.sfc.slot1.metadata" -> "Zelda.sfc" */
    fun gameOfState(fileName: String): String? = STATE.matchEntire(fileName)?.groupValues?.get(1)

    override fun scan(folder: ScanFolder): List<DetectedGame> {
        val saves = folder.folder("saves")
        val states = folder.folder("states")
        return when {
            saves != null || states != null -> saves?.let(::savesIn).orEmpty() + states?.let(::statesIn).orEmpty()
            else -> savesIn(folder) + statesIn(folder)
        }
    }

    private fun savesIn(folder: ScanFolder) = folder.filesByGame(::gameOfSave).map { (game, files) ->
        folder.asSaveOf(game, files, game, game)
    }

    /** [folder] is "states" or the folder of a core. */
    private fun statesIn(folder: ScanFolder): List<DetectedGame> = (folder.folders + folder).flatMap { core ->
        core.filesByGame(::gameOfState).map { (game, files) ->
            core.asSaveOf(game, files, game, "${game.substringBeforeLast('.')} (Save States, ${core.name})")
        }
    }
}

/**
 * Pizza Boy (Game Boy, Game Boy Advance): <name of the app>/save/<ROM>.sav.
 *
 * The app is not open source: this comes from the guides of other apps that read its saves.
 * Where it keeps the save states is not known, so they are not looked for.
 */
object PizzaBoyScanner : SaveScanner {

    private val SAVE_FOLDERS = arrayOf("save", "saves")

    val ENDINGS = listOf("\\.sav")

    /** "Zelda.sav" -> "Zelda" */
    fun gameOfSave(fileName: String): String? =
        if (fileName.endsWith(".sav", ignoreCase = true)) fileName.dropLast(4).ifEmpty { null } else null

    override fun scan(folder: ScanFolder): List<DetectedGame> {
        val places = listOf(folder) + folder.folders.flatMap { if (it.isNamed(*SAVE_FOLDERS)) listOf(it) else it.folders }
            .filter { it.isNamed(*SAVE_FOLDERS) }
        return places.flatMap { place ->
            place.filesByGame(::gameOfSave).map { (game, files) -> place.asSaveOf(game, files, game, game) }
        }
    }
}

/**
 * Vita3K (PS Vita): ux0/user/<user>/savedata/<title id>/, in its own folder "vita" or in one
 * chosen by the user. It has no save states.
 */
object Vita3kScanner : SaveScanner {

    private val TITLE_ID = Regex("^[A-Z]{4}\\d{5}$")

    override fun scan(folder: ScanFolder): List<DetectedGame> {
        val ux0 = folder.folder("ux0") ?: folder.below("vita", "ux0") ?: folder
        val user = ux0.folder("user") ?: ux0
        val saveFolders = (user.folders + user).mapNotNull { it.folder("savedata") }.ifEmpty {
            if (user.isNamed("savedata") || user.folders.any { TITLE_ID.matches(it.name) }) listOf(user) else emptyList()
        }
        val severalUsers = saveFolders.size > 1
        return saveFolders.flatMap { saves ->
            saves.folders.mapNotNull { save ->
                val count = save.countAllFiles().takeIf { it > 0 } ?: return@mapNotNull null
                val title = titleIn(ux0.below("app", save.name)) ?: titleIn(save) ?: save.name
                save.asSave(save.name, if (severalUsers) "$title (user ${saves.parent?.name})" else title, count)
            }
        }
    }

    private fun titleIn(game: ScanFolder?): String? {
        val system = game?.folder("sce_sys") ?: return null
        val sfo = system.files.firstOrNull { it.name.equals("param.sfo", ignoreCase = true) } ?: return null
        return SfoParser.parseFromBytes(system.read(sfo.name))?.ifBlank { null }
    }
}
