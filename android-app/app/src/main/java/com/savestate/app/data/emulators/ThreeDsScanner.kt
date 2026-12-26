package com.savestate.app.data.emulators

import com.savestate.app.data.model.DetectedGame

/**
 * Citra and Azahar (Nintendo 3DS). In the folder that the user has chosen in the emulator:
 *
 *   sdmc/Nintendo 3DS/<32 hex>/<32 hex>/title/<type>/<id>/data/00000001/
 *   sdmc/Nintendo 3DS/<32 hex>/<32 hex>/extdata/<type>/<id>/
 *   states/<16 hex>.<slot>.cst, or <16 hex>.movie<16 hex>.<slot>.cst
 *
 * A folder of "title" can also have the installed game or update itself, in "content": only
 * the folders with "data" have a save.
 */
object ThreeDsScanner : SaveScanner {

    private val HEX32 = Regex("^[0-9a-fA-F]{32}$")
    private val HEX8 = Regex("^[0-9a-fA-F]{8}$")
    private val STATE = Regex("^([0-9A-Fa-f]{16})(\\.movie[0-9A-Fa-f]{16})?\\.\\d{2}\\.cst$", RegexOption.IGNORE_CASE)
    private const val RETAIL_GAME = "00040000"

    /** From the chosen folder to "title": sdmc, Nintendo 3DS and two folders with an id. */
    private const val MAX_LEVELS = 5

    val ENDINGS = listOf("(\\.movie[0-9a-f]{16})?\\.\\d{2}\\.cst")

    /** "0004000000033500.01.cst" -> "0004000000033500" */
    fun gameOfState(fileName: String): String? = STATE.matchEntire(fileName)?.groupValues?.get(1)

    override fun scan(folder: ScanFolder): List<DetectedGame> = when {
        folder.isNamed("title") -> titlesIn(folder)
        folder.isNamed("extdata") -> extraDataIn(folder)
        folder.name.startsWith("000400") && HEX8.matches(folder.name) -> titlesOf(folder)
        else -> (statesIn(folder) + lookBelow(folder, MAX_LEVELS)).ifEmpty { folder.asUnknownSave() }
    }

    private fun lookBelow(folder: ScanFolder, levels: Int): List<DetectedGame> = folder.folders.flatMap {
        when {
            it.isNamed("title") -> titlesIn(it)
            it.isNamed("extdata") -> extraDataIn(it)
            it.isNamed("states") -> statesIn(it)
            levels > 0 && (it.isNamed("sdmc", "Nintendo 3DS") || HEX32.matches(it.name)) -> lookBelow(it, levels - 1)
            else -> emptyList()
        }
    }

    private fun titlesIn(folder: ScanFolder) = folder.folders.filter { HEX8.matches(it.name) }.flatMap(::titlesOf)

    private fun titlesOf(type: ScanFolder): List<DetectedGame> = type.folders.mapNotNull { title ->
        val data = title.folder("data") ?: return@mapNotNull null
        val count = data.countAllFiles().takeIf { it > 0 } ?: return@mapNotNull null
        // The whole title, as always, unless this would also take the installed game.
        val save = if (title.folder("content") == null) title else data
        save.asSave("${type.name}${title.name}", nameOf(type.name + title.name), count)
    }

    private fun extraDataIn(folder: ScanFolder): List<DetectedGame> = folder.folders.flatMap { type ->
        type.folders.mapNotNull { data ->
            val count = data.countAllFiles()
            if (count == 0) null else data.asSave("${type.name}${data.name}", "3DS-${data.name.uppercase()} (ExtData)", count)
        }
    }

    private fun statesIn(folder: ScanFolder) = folder.filesByGame(::gameOfState).map { (game, files) ->
        folder.asSaveOf(game, files, game, "${nameOf(game)} (Save States)")
    }

    /** "0004000000033500" -> "3DS-00033500"; the first half is there only when it is not the usual one. */
    private fun nameOf(titleId: String) = "3DS-${titleId.uppercase().removePrefix(RETAIL_GAME)}"
}
