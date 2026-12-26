package com.savestate.app.data.emulators

import com.savestate.app.data.model.DetectedGame

/**
 * Dolphin (GameCube and Wii):
 *
 *   GC/<region>/Card A/<maker>-<game code>-<name>.gci   the default memory card: a folder with
 *                                                       the saves of all the games
 *   GC/MemoryCardA.<region>.raw                         the other kind: one file for all the games
 *   Wii/title/<type>/<id>/data/                         one folder for each game
 *   StateSaves/<game id>.s01, with .s01.dtm             lastState.sav is of no game
 *
 * The main folder is recognized by these names, because through the DocumentsProvider of
 * Dolphin its own name is the one of the app.
 */
object DolphinScanner : SaveScanner {

    private val REGIONS = arrayOf("USA", "EUR", "JAP", "JPN", "KOR", "DEV")

    private val GCI = Regex("^[A-Za-z0-9]{2}-([A-Za-z0-9]{4,6})-.+\\.gci$", RegexOption.IGNORE_CASE)
    private val STATE = Regex("^(.+)\\.s(\\d+)$")
    private val RAW_CARD = Regex("^(MemoryCard.*)\\.(raw|gcp)$", RegexOption.IGNORE_CASE)

    // 8-char hex directory (Wii title type or title ID)
    private val HEX8 = Regex("^[0-9a-fA-F]{8}$")

    /** "GMSE01.s01" -> "GMSE01" */
    fun getStateGameId(fileName: String): String? = STATE.matchEntire(fileName)?.groupValues?.get(1)

    /** "MemoryCardA.USA.raw" -> "MemoryCardA.USA" */
    fun rawCardName(fileName: String): String? = RAW_CARD.matchEntire(fileName)?.groupValues?.get(1)

    /** "524d4745" -> "RMGE" (Super Mario Galaxy US), null when it is not a text. */
    fun hexToGameCode(hex: String): String? {
        if (!HEX8.matches(hex)) return null
        val characters = hex.chunked(2).map { it.toInt(16).toChar() }
        return if (characters.all { it in ' '..'~' }) characters.joinToString("") else null
    }

    override fun scan(folder: ScanFolder): List<DetectedGame> {
        val gc = folder.folder("GC")
        val wii = folder.folder("Wii")
        val states = folder.folder("StateSaves")
        if (gc != null || wii != null || states != null) {
            return gc?.let(::gameCubeIn).orEmpty() + wii?.let(::wiiIn).orEmpty() + states?.let(::statesIn).orEmpty()
        }
        return (gameCubeIn(folder) + wiiIn(folder) + statesIn(folder)).ifEmpty { folder.asUnknownSave() }
    }

    // ── GameCube ────────────────────────────────────────────────────────

    /** [folder] is "GC", a region or a card. */
    private fun gameCubeIn(folder: ScanFolder): List<DetectedGame> =
        rawCardsIn(folder) + gciCardIn(folder) + folder.folders
            .filter { it.isNamed(*REGIONS) || it.name.startsWith("Card", ignoreCase = true) }
            .flatMap(::gameCubeIn)

    private fun rawCardsIn(folder: ScanFolder): List<DetectedGame> =
        folder.filesByGame(::rawCardName).map { (card, files) ->
            folder.asSaveOf(card, files, "GC_$card", "GameCube $card, $SHARED")
        }

    private fun gciCardIn(card: ScanFolder): List<DetectedGame> {
        val saves = card.files.filter { it.name.endsWith(".gci", ignoreCase = true) }
        if (saves.isEmpty()) return emptyList()
        val games = saves.mapNotNull { GCI.matchEntire(it.name)?.groupValues?.get(1) }.distinct()
        val summary = when {
            games.size > 3 -> "${games.take(3).joinToString(", ")} +${games.size - 3} more"
            games.isNotEmpty() -> games.joinToString(", ")
            else -> "saves"
        }
        val region = card.parent?.takeIf { it.isNamed(*REGIONS) }?.name?.uppercase()
        val place = listOfNotNull(region, card.name).joinToString(" ")
        val name = "GameCube $place ($summary)" + if (games.size > 1) ", $SHARED" else ""
        return listOf(card.asSave("GC_${place.replace(" ", "")}", name, saves.size))
    }

    // ── Wii ─────────────────────────────────────────────────────────────

    /** [folder] is "Wii", "title" or a type of titles ("00010000"). */
    private fun wiiIn(folder: ScanFolder): List<DetectedGame> {
        folder.folder("title")?.let { return wiiIn(it) }
        return folder.folders.filter { HEX8.matches(it.name) }.flatMap { child ->
            val data = child.folder("data")
            when {
                data != null -> wiiSave(folder, child, data)
                // Not deeper than type and id
                folder.parent == null || folder.isNamed("title") ->
                    child.folders.filter { HEX8.matches(it.name) }.flatMap { title ->
                        title.folder("data")?.let { wiiSave(child, title, it) }.orEmpty()
                    }
                else -> emptyList()
            }
        }
    }

    private fun wiiSave(type: ScanFolder, title: ScanFolder, data: ScanFolder): List<DetectedGame> {
        if (data.files.isEmpty()) return emptyList()
        val name = "Wii - ${hexToGameCode(title.name) ?: title.name}"
        return listOf(data.asSave("Wii_${type.name}_${title.name}", name))
    }

    // ── Save states ─────────────────────────────────────────────────────

    private fun statesIn(folder: ScanFolder): List<DetectedGame> =
        folder.filesByGame(::getStateGameId).map { (game, files) ->
            folder.asSaveOf(game, files, game, "$game (Save States)")
        }
}
