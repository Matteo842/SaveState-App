package com.savestate.app.ui.main

import com.savestate.app.controller.GamepadAction
import com.savestate.app.data.BackupDirectoryInfo
import com.savestate.app.data.BackupInfo
import com.savestate.app.data.SaveJobs
import com.savestate.app.data.model.DetectedGame
import com.savestate.app.data.model.EmulatorInfo
import com.savestate.app.data.model.GameProfile
import com.savestate.app.ui.dialogs.Problem

enum class Screen { MAIN, SETTINGS, EDIT_PROFILE, CONTROLLER_SETTINGS }

/** The dialogs of the main screen. Only one can be open. */
sealed interface MainDialog {

    /** @property emulators null while the app is looking for them */
    data class SelectEmulator(val emulators: List<EmulatorInfo>? = null) : MainDialog

    data class SelectGame(val emulator: EmulatorInfo, val scan: GameScan = GameScan()) : MainDialog

    data class Restore(val profile: GameProfile, val backups: List<BackupInfo>) : MainDialog

    data class ManageBackups(val profile: GameProfile, val backups: List<BackupInfo>) : MainDialog

    data class DeleteProfile(val profile: GameProfile) : MainDialog
}

/** @property problem why there are no games, for the user */
data class GameScan(
    val isRunning: Boolean = false,
    val isProtected: Boolean = false,
    val games: List<DetectedGame> = emptyList(),
    val problem: String? = null
)

/**
 * Everything that is on the screen now. It does not depend on the activity, so it survives a
 * rotation.
 *
 * @property openScreen what the user opened: use [screen], because the profile to edit can be missing.
 * @property problem something that went wrong, shown above all the rest.
 * @property notice what the app did by itself with the profiles and the settings.
 * @property storageProblem why the backup folder cannot be used, until the user closes the message.
 */
data class MainUiState(
    val profiles: List<GameProfile> = emptyList(),
    val selectedProfileId: String? = null,
    val openScreen: Screen = Screen.MAIN,
    val editingProfileId: String? = null,
    val dialog: MainDialog? = null,
    val problem: Problem? = null,
    val notice: String? = null,
    val storageProblem: String? = null,
    val jobs: SaveJobs.State = SaveJobs.State(),
    val backupPath: String = "",
    val backupInfo: BackupDirectoryInfo? = null
) {
    /** In the order of the list on the screen: favorites first. */
    val sortedProfiles: List<GameProfile> = profiles.sortedByDescending { it.isFavorite }

    val selectedProfile: GameProfile? get() = profiles.find { it.id == selectedProfileId }

    val editingProfile: GameProfile? get() = profiles.find { it.id == editingProfileId }

    val screen: Screen
        get() = if (openScreen == Screen.EDIT_PROFILE && editingProfile == null) Screen.MAIN else openScreen

    /** A backup or a restore that did not work, until the user closes the message. */
    val failedJob: SaveJobs.Result?
        get() = jobs.result?.takeIf { !it.outcome.success && it.kind != SaveJobs.Kind.DELETE_BACKUP }

    /** A dialog is open, on the main screen or on another one. */
    val hasDialog: Boolean
        get() = dialog != null || problem != null || notice != null || storageProblem != null || failedJob != null

    /** Only then the buttons of the gamepad can start a backup, a restore and the rest. */
    val isListOnTop: Boolean get() = screen == Screen.MAIN && !hasDialog

    /** Puts the backups of a profile in the open dialog, when it shows the ones of that profile. */
    fun withBackups(profileId: String, backups: List<BackupInfo>): MainUiState = when (dialog) {
        is MainDialog.Restore ->
            if (dialog.profile.id == profileId) copy(dialog = dialog.copy(backups = backups)) else this
        is MainDialog.ManageBackups ->
            if (dialog.profile.id == profileId) copy(dialog = dialog.copy(backups = backups)) else this
        else -> this
    }

    /** The profile to select when the gamepad moves in the list, null when the list is empty. */
    fun profileAfter(move: GamepadAction): String? {
        val current = sortedProfiles.indexOfFirst { it.id == selectedProfileId }
        val last = sortedProfiles.lastIndex
        val next = when (move) {
            GamepadAction.NAV_UP -> if (current <= 0) last else current - 1
            GamepadAction.PAGE_UP -> if (current <= 0) last else (current - PAGE).coerceAtLeast(0)
            GamepadAction.NAV_DOWN -> if (current == last) 0 else current + 1
            GamepadAction.PAGE_DOWN ->
                if (current == -1 || current == last) 0 else (current + PAGE).coerceAtMost(last)
            else -> current
        }
        return sortedProfiles.getOrNull(next)?.id
    }

    private companion object {
        const val PAGE = 5
    }
}
