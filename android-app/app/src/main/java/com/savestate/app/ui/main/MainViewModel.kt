package com.savestate.app.ui.main

import android.app.Application
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.savestate.app.controller.GamepadAction
import com.savestate.app.controller.GamepadManager
import com.savestate.app.controller.KeyPlace
import com.savestate.app.data.AppParts
import com.savestate.app.data.AppStorage
import com.savestate.app.data.BackupInfo
import com.savestate.app.data.SaveJobs
import com.savestate.app.data.StorageTexts
import com.savestate.app.data.displayPathOf
import com.savestate.app.data.model.DetectedGame
import com.savestate.app.data.model.EmulatorInfo
import com.savestate.app.data.model.GameProfile
import com.savestate.app.security.LicenseGate
import com.savestate.app.security.LicenseStatus
import com.savestate.app.ui.dialogs.Problem
import com.savestate.app.ui.tutorial.TutorialState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID

/** Something that only the activity can do. */
sealed interface MainRequest {
    /** @property start where the picker should open, null when there is no good place */
    data class PickSaveFolder(val start: Uri?) : MainRequest
    data object PickBackupFolder : MainRequest
}

/**
 * The state of the screen and what the user can do with it. It survives a rotation; the backups
 * and the restores survive also the end of the screen, because [SaveJobs] runs them.
 *
 * When Android stops the process, [saved] keeps the open screen, the selected profile and the
 * emulator of the dialog that asks for a folder: the folder picker is another app, and with
 * little memory SaveState can be stopped while the user is there.
 */
class MainViewModel(
    private val app: Application,
    private val saved: SavedStateHandle
) : AndroidViewModel(app) {

    private val parts = AppParts.get(app)
    private val storage = parts.storage
    private val jobs = parts.jobs

    val settings get() = parts.settings
    val storageState: StateFlow<AppStorage.State> get() = storage.state
    val accessStatus get() = parts.protectedAccess.serviceStatus
    val gamepad = GamepadManager(app, ::onGamepadAction)

    private val _state = MutableStateFlow(
        MainUiState(
            profiles = storage.profiles.value,
            selectedProfileId = saved[SELECTED_PROFILE],
            openScreen = saved.get<String>(SCREEN)?.let(Screen::valueOf) ?: Screen.MAIN,
            editingProfileId = saved[EDITING_PROFILE]
        )
    )
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private val _requests = Channel<MainRequest>(Channel.BUFFERED)
    val requests: Flow<MainRequest> = _requests.receiveAsFlow()

    private var scanJob: Job? = null
    private var turnOnJob: Job? = null
    private var closedStorageProblem: String? = null
    private var isStarted = false

    /** Opens again the dialog that was asking for a folder when the process was stopped. */
    private val reopening: Job? = saved.get<String>(EMULATOR)?.let { packageName ->
        viewModelScope.launch {
            findEmulators().find { it.packageName == packageName }?.let(::selectEmulator)
        }
    }

    init {
        // The profiles and the settings are read in the background, only the first time.
        storage.sync()
        viewModelScope.launch { storage.profiles.collect { change { copy(profiles = it) } } }
        viewModelScope.launch { storage.notice.collect { change { copy(notice = it) } } }
        viewModelScope.launch { storage.state.collectLatest(::onStorageState) }
        viewModelScope.launch { jobs.state.collect(::onJobState) }
        viewModelScope.launch {
            settings.values.collect { gamepad.updateMappings(settings.getControllerMappings()) }
        }
        viewModelScope.launch { refreshBackupFolder() }
    }

    override fun onCleared() = gamepad.close()

    private fun change(transform: MainUiState.() -> MainUiState) {
        _state.update(transform)
        val now = _state.value
        saved[SELECTED_PROFILE] = now.selectedProfileId
        saved[SCREEN] = now.openScreen.name
        saved[EDITING_PROFILE] = now.editingProfileId
        if (reopening?.isActive != true) {
            saved[EMULATOR] = (now.dialog as? MainDialog.SelectGame)?.emulator?.packageName
        }
    }

    private fun toast(text: String, length: Int = Toast.LENGTH_SHORT) =
        Toast.makeText(app, text, length).show()

    /** To call when the user is let in. Does something only the first time. */
    fun onAppShown() {
        if (isStarted) return
        isStarted = true
        // The tutorial first: it takes the user to Settings by itself.
        if (!parts.tutorial.hasCompletedTutorial()) {
            if (!TutorialState.isActive) TutorialState.start(parts.tutorial.getLastStep())
            return
        }
        viewModelScope.launch {
            if (withContext(Dispatchers.IO) { parts.config.isConfigured() }) return@launch
            toast("Please select a backup folder in Settings", Toast.LENGTH_LONG)
            delay(500)
            change { copy(openScreen = Screen.SETTINGS) }
        }
    }

    fun rememberTutorialStep(step: Int) = parts.tutorial.setLastStep(step)

    fun finishTutorial() {
        parts.tutorial.setCompleted()
        TutorialState.finish()
    }

    // ── Gamepad ─────────────────────────────────────────────────────────

    /** Where the keys of the main window go now. The windows of the dialogs have their own. */
    fun placeOfKeys(): KeyPlace {
        val now = _state.value
        return when {
            LicenseGate.status.value != LicenseStatus.Ok -> KeyPlace.SCREEN
            now.hasDialog -> KeyPlace.COVERED
            !now.isListOnTop || TutorialState.isActive -> KeyPlace.SCREEN
            gamepad.controlsFocused.value -> KeyPlace.CONTROLS
            else -> KeyPlace.LIST
        }
    }

    private fun onGamepadAction(action: GamepadAction) {
        when (action) {
            GamepadAction.BACKUP -> backUp()
            GamepadAction.RESTORE -> openRestore()
            GamepadAction.MANAGE_BACKUPS -> openManageBackups()
            GamepadAction.DELETE -> _state.value.selectedProfileId?.let(::askDeleteProfile)
            GamepadAction.NEW_PROFILE -> openNewProfile()
            GamepadAction.SETTINGS -> openScreen(Screen.SETTINGS)
            GamepadAction.NAV_UP, GamepadAction.NAV_DOWN, GamepadAction.PAGE_UP, GamepadAction.PAGE_DOWN ->
                _state.value.profileAfter(action)?.let(::selectProfile)
            GamepadAction.NONE -> Unit
        }
    }

    // ── Screens and messages ────────────────────────────────────────────

    fun openScreen(screen: Screen) = change { copy(openScreen = screen) }

    fun closeScreen() = change { copy(openScreen = Screen.MAIN, editingProfileId = null) }

    fun closeDialog() {
        if (_state.value.dialog is MainDialog.SelectGame) scanJob?.cancel()
        change { copy(dialog = null) }
    }

    fun closeProblem() = change { copy(problem = null) }

    fun closeNotice() = storage.noticeSeen()

    fun closeStorageProblem() {
        closedStorageProblem = _state.value.storageProblem
        change { copy(storageProblem = null) }
    }

    fun closeFailedJob() = jobs.resultSeen()

    /** The problem of the backup folder is shown once, and again when it changes. */
    private suspend fun onStorageState(now: AppStorage.State) {
        if (now.problem == null) closedStorageProblem = null
        change { copy(storageProblem = now.problem?.takeIf { it != closedStorageProblem }) }
        // While the folder cannot be reached, look every few seconds if it is back.
        while (now.problem != null) {
            delay(5000)
            storage.sync()
        }
    }

    // ── Profiles ────────────────────────────────────────────────────────

    fun selectProfile(id: String) = change { copy(selectedProfileId = id) }

    fun toggleFavorite(id: String) = updateProfile(id) { it.copy(isFavorite = !it.isFavorite) }

    private fun updateProfile(id: String, transform: (GameProfile) -> GameProfile) =
        storage.updateProfiles { list -> list.map { if (it.id == id) transform(it) else it } }

    fun editProfile(id: String) =
        change { copy(openScreen = Screen.EDIT_PROFILE, editingProfileId = id) }

    fun renameProfile(id: String, name: String) {
        updateProfile(id) { it.copy(name = name) }
        closeScreen()
        toast("Profile updated")
    }

    fun askDeleteProfile(id: String) {
        val profile = _state.value.profiles.find { it.id == id } ?: return
        change { copy(dialog = MainDialog.DeleteProfile(profile)) }
    }

    fun deleteProfile(profile: GameProfile) {
        val before = _state.value
        // With the gamepad the selection is the place in the list: it goes to the next profile.
        val index = before.sortedProfiles.indexOfFirst { it.id == profile.id }
        val others = before.sortedProfiles.filter { it.id != profile.id }
        val next = others.getOrNull(index.coerceIn(0, others.lastIndex.coerceAtLeast(0)))
            ?.takeIf { gamepad.controllerMode.value }
        storage.updateProfiles { list -> list.filter { it.id != profile.id } }
        change {
            copy(
                dialog = null,
                selectedProfileId = if (selectedProfileId == profile.id) next?.id else selectedProfileId
            )
        }
        toast("Profile \"${profile.name}\" deleted")
    }

    // ── Backup and restore ──────────────────────────────────────────────

    private fun selectedProfileOrTell(): GameProfile? = _state.value.selectedProfile.also {
        if (it == null) toast("Please select a profile first")
    }

    private fun startJob(kind: SaveJobs.Kind, profile: GameProfile, work: suspend () -> SaveJobs.Outcome): Boolean {
        val running = jobs.state.value.running
        if (jobs.start(kind, profile.id, work)) return true
        toast(
            when (running) {
                SaveJobs.Kind.RESTORE -> "Restore already in progress..."
                SaveJobs.Kind.DELETE_BACKUP -> "A backup is being deleted. Try again in a moment."
                else -> "Backup already in progress..."
            }
        )
        return false
    }

    fun backUp() {
        val profile = selectedProfileOrTell() ?: return
        // Only the process-wide parts are used in a job: it can go on without this screen.
        val parts = parts
        val started = startJob(SaveJobs.Kind.BACKUP, profile) {
            val result = parts.backups.performBackup(
                profile = profile,
                maxBackups = parts.settings.getMaxBackups(),
                maxSourceSizeMB = parts.settings.getMaxSourceSizeMB(),
                compressionLevel = parts.settings.getCompressionLevel()
            )
            if (result.success) updateBackupStats(parts, profile)
            SaveJobs.Outcome(result.success, result.message)
        }
        if (started) toast("Starting backup for ${profile.name}...")
    }

    fun restore(profile: GameProfile, backup: BackupInfo) {
        val parts = parts
        startJob(SaveJobs.Kind.RESTORE, profile) {
            val result = parts.backups.performRestore(profile, backup)
            // A restore that stopped halfway can leave the previous saves as a new backup.
            if (!result.success) updateBackupStats(parts, profile)
            SaveJobs.Outcome(result.success, result.message)
        }
    }

    fun deleteBackup(profile: GameProfile, backup: BackupInfo) {
        val parts = parts
        startJob(SaveJobs.Kind.DELETE_BACKUP, profile) {
            val deleted = parts.backups.deleteBackup(backup)
            if (deleted) updateBackupStats(parts, profile)
            SaveJobs.Outcome(deleted, if (deleted) "Backup deleted" else "Failed to delete backup")
        }
    }

    fun openRestore() = openBackups { profile, backups -> MainDialog.Restore(profile, backups) }

    fun openManageBackups() = openBackups { profile, backups -> MainDialog.ManageBackups(profile, backups) }

    private fun openBackups(dialog: (GameProfile, List<BackupInfo>) -> MainDialog) {
        val profile = selectedProfileOrTell() ?: return
        viewModelScope.launch {
            val backups = parts.backups.listBackups(profile, storage.profiles.value)
            // The user may have selected another profile or opened something in the meantime.
            val now = _state.value
            if (now.isListOnTop && now.selectedProfileId == profile.id) {
                change { copy(dialog = dialog(profile, backups)) }
            }
        }
    }

    /** Shows how a job ended. A failure stays in [MainUiState.failedJob] until the user closes it. */
    private fun onJobState(now: SaveJobs.State) {
        val result = now.result
        change { copy(jobs = now) }
        if (result?.kind == SaveJobs.Kind.RESTORE && !result.outcome.success) refreshBackupsOf(result.profileId)
        if (result == null || !result.outcome.success && result.kind != SaveJobs.Kind.DELETE_BACKUP) return
        toast(result.outcome.message)
        when (val dialog = _state.value.dialog) {
            is MainDialog.Restore -> if (result.kind == SaveJobs.Kind.RESTORE) closeDialog()
            is MainDialog.ManageBackups -> refreshBackupsOf(dialog.profile.id)
            else -> Unit
        }
        jobs.resultSeen()
    }

    private fun refreshBackupsOf(profileId: String) = viewModelScope.launch {
        val profile = _state.value.profiles.find { it.id == profileId } ?: return@launch
        val backups = parts.backups.listBackups(profile, storage.profiles.value)
        change { withBackups(profileId, backups) }
    }

    // ── New profile ─────────────────────────────────────────────────────

    private suspend fun findEmulators() = withContext(Dispatchers.IO) { parts.emulators.detectInstalledEmulators() }

    fun openNewProfile() {
        if (!storage.state.value.isLoaded) {
            // The list on the screen is not the real one: show the reason again.
            closedStorageProblem = null
            change { copy(storageProblem = storage.state.value.problem) }
            return
        }
        change { copy(dialog = MainDialog.SelectEmulator()) }
        viewModelScope.launch {
            val found = findEmulators()
            Log.d(TAG, "Detected ${found.size} emulators: ${found.map { it.displayName }}")
            change { if (dialog is MainDialog.SelectEmulator) copy(dialog = MainDialog.SelectEmulator(found)) else this }
        }
    }

    fun canScanProtected(emulator: EmulatorInfo) =
        settings.isRootModeEnabled() && emulator.protectedFolders.isNotEmpty()

    /**
     * Shows the games of an emulator, or asks for the folder where they are. The folder picked the
     * last time is scanned without asking.
     */
    fun selectEmulator(emulator: EmulatorInfo) {
        scanJob?.cancel()
        change { copy(dialog = MainDialog.SelectGame(emulator)) }
        // The own provider of the emulator is better: it can also create files.
        if (canScanProtected(emulator) && emulator.providerAuthority == null && !emulator.entry.asksForFolder) {
            scan(emulator, isProtected = true) {
                val found = protectedGames(emulator)
                // Nothing there: the user may have chosen another folder in the emulator.
                if (found.games.isNotEmpty()) found
                else rememberedGames(emulator).let { if (it.isEmpty()) found else GameScan(games = it) }
            }
        } else if (parts.saveFolders.folderOf(emulator.packageName) != null) {
            // Without games the dialog asks for the folder, as the first time.
            scan(emulator, isProtected = false) { GameScan(games = rememberedGames(emulator)) }
        }
    }

    private fun rememberedGames(emulator: EmulatorInfo): List<DetectedGame> =
        parts.saveFolders.gamesOf(emulator.packageName) { parts.saveFinder.scanPicked(emulator, Uri.parse(it)) }

    /** Protected folders are scanned without asking: Android does not let the user pick them. */
    fun scanProtected(emulator: EmulatorInfo) = scan(emulator, isProtected = true) { protectedGames(emulator) }

    private fun protectedGames(emulator: EmulatorInfo): GameScan = try {
        GameScan(games = parts.saveFinder.scanProtected(emulator))
    } catch (e: Exception) {
        Log.e(TAG, "Protected scan failed: ${e.message}", e)
        GameScan(problem = e.message ?: "The save folders could not be read.")
    }

    private fun scanPicked(emulator: EmulatorInfo, folder: Uri) = scan(emulator, isProtected = false) {
        try {
            val games = parts.saveFinder.scanPicked(emulator, folder)
            Log.d(TAG, "SAF scan complete. Found ${games.size} saves")
            // Only a good one: a wrong folder must not take the place of the one that works.
            if (games.isNotEmpty()) parts.saveFolders.remember(emulator.packageName, folder.toString())
            GameScan(
                games = games,
                problem = if (games.isNotEmpty()) null
                    else "No saves of ${emulator.displayName} were found in the folder that you selected."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error scanning SAF folder: ${e.message}", e)
            GameScan(problem = "This folder could not be read: ${e.message}")
        }
    }

    private fun scan(emulator: EmulatorInfo, isProtected: Boolean, work: () -> GameScan) {
        fun show(scan: GameScan) = change {
            val open = dialog as? MainDialog.SelectGame
            if (open?.emulator?.packageName != emulator.packageName) this
            else copy(dialog = open.copy(scan = scan.copy(isProtected = isProtected)))
        }
        scanJob?.cancel()
        show(GameScan(isRunning = true))
        // When it is cancelled, the result does not get here.
        scanJob = viewModelScope.launch { show(withContext(Dispatchers.IO) { work() }) }
    }

    fun browseForSaves(emulator: EmulatorInfo) {
        viewModelScope.launch {
            val start = withContext(Dispatchers.IO) { parts.saveFinder.startOfPicker(emulator) }
            _requests.send(MainRequest.PickSaveFolder(start))
        }
    }

    fun onSaveFolderPicked(folder: Uri) {
        parts.config.takePersistentPermission(folder)
        viewModelScope.launch {
            waitForLicense()
            reopening?.join()
            (_state.value.dialog as? MainDialog.SelectGame)?.let { scanPicked(it.emulator, folder) }
        }
    }

    fun selectGame(emulator: EmulatorInfo, game: DetectedGame) {
        val newProfile = GameProfile(
            id = UUID.randomUUID().toString(),
            name = game.gameName,
            emulator = emulator.emulatorType.displayName,
            savePath = game.savePath,
            parentPath = game.parentPath,
            gameFilePrefix = game.gameFilePrefix,
            // The scans of protected folders give plain paths, the picked folders give
            // content:// addresses. The setting is not enough: a folder can be picked by hand
            // also when protected folders are turned on.
            requiresRoot = !game.savePath.startsWith("content://"),
            saveOwner = game.saveOwner
        )
        val existing = _state.value.profiles.find { it.savesTheSameAs(newProfile) }
        if (existing == null) storage.updateProfiles { it + newProfile }
        change { copy(dialog = null, selectedProfileId = (existing ?: newProfile).id) }
    }

    // ── Settings ────────────────────────────────────────────────────────

    fun saveControllerMappings(mappings: Map<Int, GamepadAction>) {
        settings.setControllerMappings(mappings)
        closeScreen()
        toast("Controller settings saved")
    }

    fun setProtectedAccess(enabled: Boolean) {
        turnOnJob?.cancel()
        if (!enabled) {
            settings.setRootModeEnabled(false)
            return
        }
        turnOnJob = viewModelScope.launch {
            val result = parts.protectedAccess.turnOn()
            if (result.success) {
                settings.setRootModeEnabled(true)
                toast(result.message)
            } else {
                change { copy(problem = Problem("Protected Folders", result.message)) }
            }
        }
    }

    fun refreshAccess() = parts.protectedAccess.refresh()

    fun accessAppIntent() = parts.protectedAccess.openAppIntent()

    private suspend fun refreshBackupFolder() {
        val (path, info) = withContext(Dispatchers.IO) {
            settings.getBackupPath() to settings.getBackupDirectoryInfo()
        }
        change { copy(backupPath = path, backupInfo = info) }
    }

    fun browseBackupFolder() {
        _requests.trySend(MainRequest.PickBackupFolder)
    }

    fun onNoFolderPicker() = change {
        copy(problem = Problem("No Folder Picker", "This device has no app that can select a folder."))
    }

    fun onBackupFolderPicked(folder: Uri) {
        parts.config.takePersistentPermission(folder)
        viewModelScope.launch {
            waitForLicense()
            tryFolderChange("SaveState cannot use the folder that you selected, so nothing was changed. Try another folder.") {
                val path = displayPathOf(folder)
                val result = storage.changeFolder(parts.config.dataFolder(folder)) {
                    parts.config.saveBaseUri(folder, path)
                }
                toast(
                    if (result.profilesFound > 0) "Loaded ${result.profilesFound} existing profile(s)!"
                    else "Backup folder configured successfully!"
                )
                result.warning?.let { change { copy(problem = Problem("Backup Folder Changed", it)) } }
            }
        }
    }

    fun resetBackupFolder() {
        viewModelScope.launch {
            tryFolderChange("The configuration cannot be reset, so nothing was changed.") {
                // The profiles in memory go with the user to the next folder.
                val profilesAreHere = storage.leaveFolder { parts.config.clearConfig() }
                if (!profilesAreHere) {
                    change { copy(problem = Problem("Backup Folder", StorageTexts.OLD_FOLDER_NOT_READ)) }
                }
                toast("Configuration reset. Please select a new backup folder.", Toast.LENGTH_LONG)
            }
        }
    }

    private suspend fun tryFolderChange(failure: String, work: suspend () -> Unit) {
        try {
            work()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Backup folder not changed: ${e.message}", e)
            change { copy(problem = Problem("Folder Not Changed", "$failure\n\nDetails: ${e.message}")) }
        }
        refreshBackupFolder()
    }

    /** After a stop of the process a picked folder can arrive before the license is checked. */
    private suspend fun waitForLicense() {
        LicenseGate.status.first { it == LicenseStatus.Ok }
    }

    private companion object {
        const val TAG = "SaveState"
        const val SELECTED_PROFILE = "selected_profile"
        const val SCREEN = "screen"
        const val EDITING_PROFILE = "editing_profile"
        const val EMULATOR = "emulator"

        suspend fun updateBackupStats(parts: AppParts, profile: GameProfile) {
            val (count, last) = parts.backups.getBackupStats(profile, parts.storage.profiles.value)
            val date = last?.let { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(it) }
            parts.storage.updateProfiles { list ->
                list.map { if (it.id == profile.id) it.copy(backupCount = count, lastBackup = date) else it }
            }
        }
    }
}
