package com.savestate.app.data.emulators

import com.savestate.app.data.BackupProblem

/**
 * What a save folder that is only a number contains.
 *
 * @property game id of the game
 * @property type kind of save: of one user, of the console...
 * @property user id of the user of the emulator
 */
data class SaveOwner(val game: String, val type: Int, val user: String) {

    /** As it is written in a profile and in a backup. */
    fun toText(): String = "$game-$type-$user"

    companion object {
        fun fromText(text: String?): SaveOwner? {
            val parts = text?.split('-')?.takeIf { it.size == 3 } ?: return null
            return SaveOwner(parts[0], parts[1].toIntOrNull() ?: return null, parts[2])
        }
    }
}

/**
 * For the scanners of emulators that give a number to each save folder, in the order in which
 * the games are started. After the emulator is installed again, the same number can be of
 * another game. So before a backup and a restore the folder has to say of which game it is:
 * a number alone could put the saves of a game into another one.
 */
interface NumberedFolders {

    /** null when the folder does not say it. */
    fun ownerOf(folder: ScanFolder): SaveOwner?

    /**
     * The folder that has the saves of [owner] now.
     *
     * @param known the one where they were when the profile was made, null when it is missing
     * @param all every numbered folder of the emulator
     */
    fun findFolder(owner: SaveOwner?, known: ScanFolder?, all: () -> List<ScanFolder>): ScanFolder {
        if (owner == null) throw BackupProblem(
            "This profile does not say of which game its folder is, so nothing was done.\n" +
                "Open the emulator once, then search the saves again and add the game as a new profile."
        )
        if (known != null && ownerOf(known) == owner) return known
        return all().filter { ownerOf(it) == owner }.singleOrNull() ?: throw BackupProblem(
            "The save folder of this game was not found, so nothing was done.\n" +
                "The emulator numbers its folders again after a new installation. Start the game there once, close the " +
                "emulator and try again. If it still does not work, search the saves again and add the game as a new profile."
        )
    }

    /** Stops the restore of a backup of another game. The user can be another one. */
    fun checkBackup(backup: SaveOwner?, profile: SaveOwner?) {
        if (backup != null && backup.game == profile?.game && backup.type == profile.type) return
        throw BackupProblem(
            "This backup is not of the game of this profile, so it was not restored. Your current saves were not changed."
        )
    }
}
