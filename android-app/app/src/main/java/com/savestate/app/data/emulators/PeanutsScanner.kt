package com.savestate.app.data.emulators

import com.savestate.app.data.model.DetectedGame

/**
 * Peanuts Native and Banana Native (Nintendo Switch 1 and 2), made from the same program:
 *
 *   saves/<title id>/               the save of the first user
 *         <title id>_device/        save of the console: only some games have it, all users share it
 *         <title id>_user_<uid>/    the save of another user
 *         <title id>.lock .work .new .re .restore .restore-set .old .pend1 .pend2, .<title id>.copying
 *
 * The user can choose another folder in place of "saves", with the same names in it. See SaveStore,
 * UserSaveDirs and SavesFolder in the source of Peanuts Native, and hle_fs.c for who writes what.
 *
 * As in the emulators themselves, a save is the one of the first user together with the one of the
 * console, or the one of another user alone: restoring that must not change what all the users share.
 */
object PeanutsScanner : SaveScanner {

    private const val DEVICE = "_device"

    val PARTS = SaveParts(
        endings = listOf("", DEVICE),
        unfinished = listOf(".pend1", ".pend2", ".restore-set"),
        // Made while a save is replaced (plat_android.c).
        notSaved = Regex("\\.dm-old-.+|\\.dm-keep|\\.DmCase")
    )

    private val SAVE = Regex("([0-9a-fA-F]{16})($DEVICE|_user_([0-9a-f]{32}))?")

    /** Of a prepared game, or a game itself: the folders of the games have the same names. */
    private val GAME_FILE = Regex("(pack|nsp-direct)\\.tsv|.+\\.(nsp|nsz|xci|xcz|nup)", RegexOption.IGNORE_CASE)

    private class Part(val folder: ScanFolder, val ending: String, val user: String) {
        val files = folder.countAllFiles()
    }

    /** [folder] is the one with all the saves. The folder of one game is refused: the others next to it are not in it. */
    override fun scan(folder: ScanFolder): List<DetectedGame> = folder.folders
        .mapNotNull { save -> SAVE.matchEntire(save.name)?.let { it.groupValues[1] to Triple(save, it.groupValues[2], it.groupValues[3]) } }
        .groupBy({ it.first }, { it.second })
        .filterValues { saves -> saves.none { (save) -> hasGame(save) } }
        .flatMap { (title, saves) ->
            savesOf(folder, title, saves.map { (save, ending, user) -> Part(save, ending, user) }.filter { it.files > 0 })
        }

    private fun savesOf(all: ScanFolder, title: String, parts: List<Part>): List<DetectedGame> {
        val name = GameNames.switch(title) ?: title
        val (others, first) = parts.partition { it.user.isNotEmpty() }
        val hasDevice = first.any { it.ending == DEVICE }
        val whose = when {
            hasDevice && first.size == 1 -> " (device save)"
            others.isEmpty() -> ""
            hasDevice -> " (first user and device save)"
            else -> " (first user)"
        }
        return listOfNotNull(first.takeIf { it.isNotEmpty() }?.let { save(all, title, name + whose, title, it) }) +
            others.map { save(all, title, "$name (user ${it.user.take(8)})", title + it.ending, listOf(it)) }
    }

    private fun save(all: ScanFolder, title: String, name: String, prefix: String, parts: List<Part>) = DetectedGame(
        gameId = title,
        gameName = name,
        savePath = all.address,
        parentPath = all.parent?.address ?: all.address,
        saveCount = parts.sumOf { it.files },
        lastModified = parts.maxOf { it.folder.asSave(title, name, it.files).lastModified },
        gameFilePrefix = prefix
    )

    private fun hasGame(folder: ScanFolder): Boolean = folder.files.any { GAME_FILE.matches(it.name) } ||
        listOf("pack", "direct").any { name -> folder.folder(name)?.files.orEmpty().any { GAME_FILE.matches(it.name) } } ||
        folder.below("base", "exefs") != null
}
