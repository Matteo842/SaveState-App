package com.savestate.app.data.emulators

import com.savestate.app.data.model.DetectedGame

/**
 * Eden, yuzu and Citron (Nintendo Switch). They have two ways to store a save, see
 * src/core/file_sys/savedata_factory.cpp of Eden:
 *
 *   new:  nand/user/save/account/<32 hex>/<title id, last two digits 00>/0/
 *         nand/user/save/device/<title id, last two digits 00>/0/
 *   old:  nand/user/save/<16 hex>/<32 hex>/<title id>/
 *
 * When a game has both, the emulator uses the new one. So the old one is not listed: its
 * backup would be of a dead copy, and restoring it would change nothing in the game.
 */
object SwitchScanner : SaveScanner {

    private val HEX16 = Regex("^[0-9a-fA-F]{16}$")
    private val HEX32 = Regex("^[0-9a-fA-F]{32}$")

    override fun scan(folder: ScanFolder): List<DetectedGame> {
        val save = folder.below("nand", "user", "save")
            ?: folder.below("user", "save")
            ?: folder.folder("save")
            ?: folder
        return titlesIn(save).ifEmpty { if (HEX16.matches(folder.name)) listOf(save(folder)) else emptyList() }
    }

    /** [folder] is "save", or a folder below it. */
    private fun titlesIn(folder: ScanFolder): List<DetectedGame> {
        if (folder.isNamed("device") || HEX32.matches(folder.name)) return titles(folder).map(::save)
        if (folder.isNamed("account") || HEX16.matches(folder.name)) return accounts(folder).flatMap(::titles).map(::save)

        val new = listOfNotNull(folder.folder("account")).flatMap(::accounts).plus(listOfNotNull(folder.folder("device")))
            .flatMap(::titles)
        val inNewPlace = new.mapTo(HashSet()) { maskTitleId(it.name) }
        val old = folder.folders.filter { HEX16.matches(it.name) }.flatMap(::accounts).flatMap(::titles)
            .filter { maskTitleId(it.name) !in inNewPlace }
        return (new + old).map(::save)
    }

    private fun accounts(folder: ScanFolder) = folder.folders.filter { HEX32.matches(it.name) }

    private fun titles(folder: ScanFolder) = folder.folders.filter { HEX16.matches(it.name) }

    /** As Eden does for the new place: 0100A94014A4C00E -> 0100A94014A4C000 */
    private fun maskTitleId(titleId: String) = titleId.uppercase().dropLast(2) + "00"

    private fun save(title: ScanFolder) =
        title.asSave(title.name, GameNames.switch(title.name) ?: title.name, title.countAllFiles())
}
