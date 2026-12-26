package com.savestate.app.data.model

import android.graphics.drawable.Drawable
import android.os.Build
import com.savestate.app.data.emulators.EmulatorEntry

/**
 * An emulator that is installed on the device.
 *
 * @property displayName name of the app, as the user sees it in the launcher
 * @property entry what is known about this emulator
 * @property providerAuthority address of its own DocumentsProvider, null when it has none
 */
data class EmulatorInfo(
    val packageName: String,
    val displayName: String,
    val icon: Drawable?,
    val entry: EmulatorEntry,
    val providerAuthority: String? = null
) {
    val emulatorType: Emulator get() = entry.type

    /** Folders to scan with root, Shizuku or a similar app. */
    val protectedFolders: List<String> = entry.protectedFoldersOf(packageName)

    /**
     * The user cannot pick the folder of the saves: without protected access there is no way in.
     * Up to Android 10 every folder can be picked.
     */
    val needsProtectedAccess: Boolean
        get() = entry.folderToPick == null && providerAuthority == null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
}

/**
 * Represents a detected game/save found in an emulator's save directory
 */
data class DetectedGame(
    val gameId: String,          // Unique ID (e.g., folder name like "ULUS10041")
    val gameName: String,        // Display name (e.g., "God of War: Chains of Olympus")
    val savePath: String,        // Full path to the save folder
    val parentPath: String? = null, // Path to parent folder (e.g., SAVEDATA) - for restore
    val saveCount: Int = 0,      // Number of save files found
    val lastModified: Long = 0,  // Last modification timestamp
    val gameFilePrefix: String? = null, // Base name for file-level backup filtering (RetroArch, Dolphin states)
    val saveOwner: String? = null // Goes into the profile (see GameProfile)
)
