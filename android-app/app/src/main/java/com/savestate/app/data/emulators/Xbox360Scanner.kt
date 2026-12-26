package com.savestate.app.data.emulators

import com.savestate.app.data.model.DetectedGame
import java.nio.ByteBuffer

/**
 * XenDroid, Xendroid+ and aX360e (Xbox 360), copies of Xenia Canary:
 *
 *   content/<profile>/<game>/00000001/<save>/                    the saves
 *                            Headers/00000001/<save>.header      the name of a save: without it
 *                                                                aX360e does not know the save
 *   content/<profile>/FFFE07D1/00010000/<profile>/FFFE07D1.gpd   the games played by a profile
 *   mu/Content/<profile>/...                                     the same on a memory unit, only
 *                                                                in Xendroid+
 *
 * <profile> is a number of 16 hex digits, all 0 for what is of no profile, and <game> one of 8.
 * The other folders of a game are not saves: updates, additional content, whole games. Not here
 * also savestates of Xendroid+: a save state is a copy of the memory of the console.
 */
object Xbox360Scanner : SaveScanner {

    val SAVED_FILES = Regex("(Headers/)?00000001/.+")

    private const val SAVES = "00000001"
    private const val DASHBOARD = "FFFE07D1"
    private const val NO_PROFILE = "0000000000000000"
    private val PROFILE = Regex("^[0-9A-Fa-f]{16}$")
    private val GAME = Regex("^(?!FFFE)[0-9A-Fa-f]{8}$", RegexOption.IGNORE_CASE)

    private class Save(val game: ScanFolder, val profile: String, val onMemoryUnit: Boolean) {
        val folder = game.folder(SAVES)
        val count = folder?.countAllFiles() ?: 0
    }

    override fun scan(folder: ScanFolder): List<DetectedGame> {
        val profiles = profilesIn(folder.folder("content") ?: folder)
        val saves = savesOf(profiles, false) + savesOf(folder.below("mu", "Content")?.let(::profilesIn).orEmpty(), true)
        if (saves.isEmpty()) return emptyList()

        val names = HashMap<String, String>()
        profiles.forEach { names += gamesPlayedBy(it) }
        val severalProfiles = saves.map { it.profile }.filter { it != NO_PROFILE }.distinct().size > 1
        return saves.map { save ->
            val id = save.game.name.uppercase()
            val notes = listOfNotNull(
                "no profile".takeIf { save.profile == NO_PROFILE },
                "profile ${save.profile}".takeIf { severalProfiles && save.profile != NO_PROFILE },
                "memory unit".takeIf { save.onMemoryUnit }
            )
            val name = (names[id] ?: id) + if (notes.isEmpty()) "" else notes.joinToString(prefix = " (", postfix = ")")
            // The profile keeps the folder of the game, which also has the headers.
            save.folder!!.asSave(id, name, save.count)
                .copy(savePath = save.game.address, parentPath = save.game.parent?.address ?: save.game.address)
        }
    }

    private fun profilesIn(content: ScanFolder): List<ScanFolder> =
        (content.folders + content).filter { PROFILE.matches(it.name) }

    private fun savesOf(profiles: List<ScanFolder>, onMemoryUnit: Boolean): List<Save> = profiles.flatMap { profile ->
        profile.folders.filter { GAME.matches(it.name) }
            .map { Save(it, profile.name.uppercase(), onMemoryUnit) }.filter { it.count > 0 }
    }

    /** Names of the games by their id. */
    private fun gamesPlayedBy(profile: ScanFolder): Map<String, String> {
        val account = profile.below(DASHBOARD, "00010000", profile.name) ?: return emptyMap()
        val file = account.files.firstOrNull { it.name.equals("$DASHBOARD.gpd", ignoreCase = true) } ?: return emptyMap()
        // The names are not needed to make a backup.
        return runCatching { titles(ByteBuffer.wrap(account.read(file.name))) }.getOrDefault(emptyMap())
    }

    /**
     * An XDBF file (xdbf_io.h and gpd_info.h of Xenia): 24 bytes, the table of the entries (18
     * bytes each), the table of the free places (8 bytes each), the entries. An entry of
     * section 4 is a game: its id, other numbers up to 0x28, its name in UTF-16.
     */
    private fun titles(file: ByteBuffer): Map<String, String> {
        if (file.getInt(0) != 0x58444246) return emptyMap() // "XDBF"
        val entries = file.getInt(8)
        val start = 24 + entries * 18 + file.getInt(16) * 8
        val titles = HashMap<String, String>()
        for (at in (0 until file.getInt(12)).map { 24 + it * 18 }) {
            if (file.getShort(at).toInt() != 4) continue
            val entry = start + file.getInt(at + 10)
            val size = file.getInt(at + 14)
            if (size <= 0x28) continue
            val name = String(file.array(), entry + 0x28, size - 0x28, Charsets.UTF_16BE).substringBefore('\u0000').trim()
            if (name.isNotEmpty()) titles["%08X".format(file.getInt(entry))] = name
        }
        return titles
    }
}
