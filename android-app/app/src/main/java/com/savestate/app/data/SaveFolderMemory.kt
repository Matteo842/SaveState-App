package com.savestate.app.data

import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import com.savestate.app.data.model.DetectedGame

/**
 * The last save folder that the user picked for each emulator, so that the next profile does not
 * ask for it again.
 *
 * It is kept inside the app and not with the settings: these are in the backup folder, which more
 * devices can share, and the address of a picked folder is good only on the device where it was
 * picked. Android can also copy it to a new phone with the data of the app: there
 * [isAllowed] says no, and the user is asked as the first time.
 *
 * @param isAllowed tells whether the app still has the permission for a folder
 */
class SaveFolderMemory(
    private val prefs: SharedPreferences,
    private val isAllowed: (folder: String) -> Boolean
) {
    /** @param packageName and not the type: PPSSPP and PPSSPP Gold can have different folders */
    fun remember(packageName: String, folder: String) = prefs.edit { putString(packageName, folder) }

    /** The folder to scan without asking, null when the user has to pick one. */
    fun folderOf(packageName: String): String? = prefs.getString(packageName, null)?.takeIf(isAllowed)

    /**
     * The games in the remembered folder. Empty means that the user has to be asked: there is no
     * folder, it has no games any more, or it cannot be opened. It stays remembered also then,
     * because it can come back: it may be on an SD card that is not in the phone now.
     */
    fun gamesOf(packageName: String, scan: (folder: String) -> List<DetectedGame>): List<DetectedGame> {
        val folder = folderOf(packageName) ?: return emptyList()
        return try {
            scan(folder)
        } catch (e: Exception) {
            Log.w("SaveFolderMemory", "The remembered folder cannot be scanned: ${e.message}")
            emptyList()
        }
    }

    companion object {
        const val PREFS_NAME = "save_folders"
    }
}
