package com.savestate.app.data

import com.savestate.app.data.emulators.Emulators

/**
 * The one rule that says which files of a save folder belong to a profile.
 * Size check, backup and restore all use it, so they always agree.
 *
 * - Without [gamePrefix] the whole folder belongs to the profile (PPSSPP, Eden...), except for
 *   the emulators that keep files of their own in it (Kenji-NX).
 * - With [gamePrefix] many games share the folder, and only the files of that game
 *   belong to the profile: the prefix must be followed by the ending of a save file.
 *   Accepting anything after "prefix." is not enough: "Super Mario Bros" would also
 *   take "Super Mario Bros. 3.srm". The endings are in the entry of each emulator.
 * - With [gamePrefix] and an emulator that keeps a save in more folders (Peanuts Native), the
 *   prefix is the name of the first folder, and everything in [folderNames] belongs to the profile.
 */
class SaveSelection(private val gamePrefix: String?, private val emulator: String) {

    private val entry = Emulators.named(emulator)

    private val parts = entry?.parts.takeIf { gamePrefix != null }

    /** The folders of this save, null when it is not made of whole folders next to each other. */
    val folderNames: List<String>? = parts?.endings?.map { "$gamePrefix$it" }

    /** RetroArch can sort the saves into one subfolder per core; the others do not. */
    val searchesSubfolders: Boolean = gamePrefix == null || parts != null || entry?.sortsInSubfolders == true

    /**
     * True when the emulator has not finished replacing this save.
     * @param files names of the files that are directly in the save folder
     */
    fun isUnfinished(files: Collection<String>): Boolean = parts != null && folderNames.orEmpty().any { folder ->
        parts.unfinished.any { ending -> files.any { it.equals(folder + ending, ignoreCase = true) } }
    }

    /** @param path path below the save folder, with "/" between the parts */
    fun includes(path: String): Boolean {
        if (gamePrefix == null) return entry?.savedFiles?.matches(path) ?: true

        if (parts != null) {
            return '/' in path && path.substringBefore('/') in folderNames.orEmpty() &&
                !parts.notSaved.matches(path.substringAfterLast('/'))
        }

        val folders = path.split('/').dropLast(1)
        if (folders.isNotEmpty() && !searchesSubfolders) return false
        if (folders.any { it.startsWith(".") }) return false

        val fileName = path.substringAfterLast('/')
        if (!fileName.startsWith(gamePrefix)) return false
        val ending = fileName.removePrefix(gamePrefix)
        return (entry?.endingPatterns ?: commonPatterns).any { it.matches(ending) }
    }

    companion object {
        /** Right for most emulators; they can add their own ones, or use only those. */
        val COMMON_ENDINGS = listOf(
            // One extension: .srm .sav .rtc .state .state1 .s01 .dsv .ds0 .sra .st0 .cst
            "\\.[^.\\s]+",
            // RetroArch: .state.auto .state.png .state1.png .state.auto.png
            "\\.state\\d*(\\.auto)?(\\.png)?",
            // RetroArch (PlayStation cores), second memory card: .1.mcr
            "\\.\\d\\.mcr",
            // NetherSX2: .01.p2s .resume.p2s .01.p2s.backup
            "\\.(\\d{2}|resume)\\.p2s(\\.backup)?",
            // Dolphin, input recording kept next to a save state: .s01.dtm
            "\\.s\\d{2}\\.dtm",
            // Copies that emulators keep next to a save: .fzs.bak .srm.bak
            "\\.(srm|sav|fzs|p2s)\\.(bak|backup)"
        )

        private val commonPatterns = COMMON_ENDINGS.map { Regex(it, RegexOption.IGNORE_CASE) }
    }
}
