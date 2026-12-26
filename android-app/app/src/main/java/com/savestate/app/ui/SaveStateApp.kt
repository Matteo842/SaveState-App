package com.savestate.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.savestate.app.BuildConfig
import com.savestate.app.data.SaveJobs
import com.savestate.app.security.LicenseGate
import com.savestate.app.security.LicenseStatus
import com.savestate.app.security.ui.LicenseBlockScreen
import com.savestate.app.security.ui.LicenseCheckSplash
import com.savestate.app.ui.components.LocalGamepad
import com.savestate.app.ui.dialogs.BackupFailedDialog
import com.savestate.app.ui.dialogs.ConfirmDialog
import com.savestate.app.ui.dialogs.ManageBackupsDialog
import com.savestate.app.ui.dialogs.Problem
import com.savestate.app.ui.dialogs.ProblemDialog
import com.savestate.app.ui.dialogs.RestoreBackupDialog
import com.savestate.app.ui.dialogs.SelectEmulatorDialog
import com.savestate.app.ui.dialogs.SelectGameDialog
import com.savestate.app.ui.main.MainDialog
import com.savestate.app.ui.main.MainUiState
import com.savestate.app.ui.main.MainViewModel
import com.savestate.app.ui.main.Screen
import com.savestate.app.ui.screens.ControllerSettingsScreen
import com.savestate.app.ui.screens.EditProfileScreen
import com.savestate.app.ui.screens.MainScreen
import com.savestate.app.ui.screens.SettingsScreen
import com.savestate.app.ui.theme.SaveStateTheme
import com.savestate.app.ui.tutorial.TutorialCallbacks
import com.savestate.app.ui.tutorial.TutorialOverlay
import com.savestate.app.ui.tutorial.TutorialScreen
import com.savestate.app.ui.tutorial.TutorialState

// App version from build.gradle.kts - single source of truth
private const val APP_VERSION = BuildConfig.VERSION_NAME

/** The whole app: theme, license gate, the open screen and the dialogs above it. */
@Composable
fun SaveStateApp(model: MainViewModel, onOpenPlayStore: () -> Unit, onRetryLicense: () -> Unit) {
    val storageState by model.storageState.collectAsState()
    val settings by model.settings.values.collectAsState()

    // Null for a moment at the first start after an update: nothing is drawn.
    val isDarkTheme = remember(settings, storageState) {
        model.settings.isDarkThemeEnabled(storageState)
    } ?: return

    LaunchedEffect(isDarkTheme, storageState.isLoaded) {
        if (storageState.isLoaded) model.settings.rememberTheme(isDarkTheme)
    }

    SaveStateTheme(darkTheme = isDarkTheme) {
        // Backed by a process-level cache: a rotation does not check again.
        val licenseStatus by LicenseGate.status.collectAsState()
        when (val status = licenseStatus) {
            null -> LicenseCheckSplash()
            is LicenseStatus.Blocked -> LicenseBlockScreen(
                reason = status.reason,
                message = status.message,
                onOpenPlayStore = onOpenPlayStore,
                onRetry = onRetryLicense
            )
            LicenseStatus.Ok -> CompositionLocalProvider(LocalGamepad provides model.gamepad) {
                AppContent(model, isDarkTheme)
            }
        }
    }
}

@Composable
private fun AppContent(model: MainViewModel, isDarkTheme: Boolean) {
    val state by model.state.collectAsState()

    LaunchedEffect(Unit) { model.onAppShown() }

    Box(modifier = Modifier.fillMaxSize()) {
        OpenScreen(model, state, isDarkTheme)
        // Always the last one, so that it is above the screen.
        Tutorial(model, state)
    }
    OpenDialogs(model, state)
}

@Composable
private fun OpenScreen(model: MainViewModel, state: MainUiState, isDarkTheme: Boolean) {
    // The screens with something to save have their own.
    BackHandler(enabled = state.screen != Screen.MAIN, onBack = model::closeScreen)

    when (state.screen) {
        Screen.MAIN -> Main(model, state, isDarkTheme)
        Screen.SETTINGS -> Settings(model, state)
        Screen.EDIT_PROFILE -> state.editingProfile?.let { profile ->
            EditProfileScreen(
                profile = profile,
                onSave = { name -> model.renameProfile(profile.id, name) },
                onClose = model::closeScreen,
                appVersion = APP_VERSION
            )
        }
        Screen.CONTROLLER_SETTINGS -> {
            val controllerConnected by model.gamepad.controllerConnected.collectAsState()
            ControllerSettingsScreen(
                initialMappings = remember { model.settings.getControllerMappings() },
                controllerConnected = controllerConnected,
                onSave = model::saveControllerMappings,
                onClose = model::closeScreen,
                appVersion = APP_VERSION
            )
        }
    }
}

@Composable
private fun Main(model: MainViewModel, state: MainUiState, isDarkTheme: Boolean) {
    val storageState by model.storageState.collectAsState()
    MainScreen(
        profiles = state.sortedProfiles,
        selectedProfile = state.selectedProfile,
        onProfileSelect = model::selectProfile,
        onFavoriteToggle = model::toggleFavorite,
        onDeleteProfile = model::askDeleteProfile,
        onEditProfile = model::editProfile,
        onBackupClick = model::backUp,
        onRestoreClick = model::openRestore,
        onManageBackupsClick = model::openManageBackups,
        onNewProfileClick = model::openNewProfile,
        onSettingsClick = { model.openScreen(Screen.SETTINGS) },
        onThemeToggle = { model.settings.setDarkThemeEnabled(!isDarkTheme) },
        onControllerClick = { model.openScreen(Screen.CONTROLLER_SETTINGS) },
        isDarkTheme = isDarkTheme,
        appVersion = APP_VERSION,
        emptyMessage = when {
            storageState.isLoaded -> null
            storageState.problem == null -> "Loading profiles..."
            else -> "The backup folder cannot be reached.\nYour profiles will come back with it."
        }
    )
}

@Composable
private fun Settings(model: MainViewModel, state: MainUiState) {
    val context = LocalContext.current
    val values by model.settings.values.collectAsState()
    val accessStatus by model.accessStatus.collectAsState()
    SettingsScreen(
        currentBackupPath = state.backupPath,
        backupInfo = state.backupInfo,
        maxBackupsPerProfile = remember(values) { model.settings.getMaxBackups() },
        onMaxBackupsChange = model.settings::setMaxBackups,
        maxSourceSizeMB = remember(values) { model.settings.getMaxSourceSizeMB() },
        onMaxSourceSizeChange = model.settings::setMaxSourceSizeMB,
        compressionLevel = remember(values) { model.settings.getCompressionLevel() },
        onCompressionLevelChange = model.settings::setCompressionLevel,
        isProtectedAccessEnabled = remember(values) { model.settings.isRootModeEnabled() },
        accessServiceStatus = accessStatus,
        onProtectedAccessChange = model::setProtectedAccess,
        onOpenAccessApp = { model.accessAppIntent()?.let(context::startActivity) },
        onBackClick = model::closeScreen,
        onBrowseBackupPath = model::browseBackupFolder,
        onResetToDefault = model::resetBackupFolder,
        appVersion = APP_VERSION
    )
}

/** First-launch tutorial. */
@Composable
private fun Tutorial(model: MainViewModel, state: MainUiState) {
    // A process that is stopped during the tour goes on from the same step.
    LaunchedEffect(TutorialState.currentStepIndex, TutorialState.isActive) {
        if (TutorialState.isActive) model.rememberTutorialStep(TutorialState.currentStepIndex)
    }
    TutorialOverlay(
        currentScreen = if (state.screen == Screen.SETTINGS) TutorialScreen.SETTINGS else TutorialScreen.MAIN,
        hasProfiles = state.profiles.isNotEmpty(),
        callbacks = remember(model) {
            TutorialCallbacks(
                openSettings = { model.openScreen(Screen.SETTINGS) },
                closeSettings = model::closeScreen,
                finish = model::finishTutorial
            )
        }
    )
}

@Composable
private fun OpenDialogs(model: MainViewModel, state: MainUiState) {
    when (val dialog = state.dialog) {
        null -> Unit
        is MainDialog.SelectEmulator -> SelectEmulatorDialog(
            installedEmulators = dialog.emulators.orEmpty(),
            isLoading = dialog.emulators == null,
            isProtectedAccessEnabled = model.settings.isRootModeEnabled(),
            onEmulatorSelected = model::selectEmulator,
            onDismiss = model::closeDialog
        )
        is MainDialog.SelectGame -> SelectGameDialog(
            emulator = dialog.emulator,
            scan = dialog.scan,
            onScanProtected = if (!model.canScanProtected(dialog.emulator)) null
                else { { model.scanProtected(dialog.emulator) } },
            onGameSelected = { model.selectGame(dialog.emulator, it) },
            onBrowseFolder = { model.browseForSaves(dialog.emulator) },
            onDismiss = model::closeDialog
        )
        is MainDialog.Restore -> RestoreBackupDialog(
            profileName = dialog.profile.name,
            backups = dialog.backups,
            isRestoring = state.jobs.running == SaveJobs.Kind.RESTORE,
            isCovered = state.failedJob != null,
            onRestore = { model.restore(dialog.profile, it) },
            onDismiss = model::closeDialog
        )
        is MainDialog.ManageBackups -> ManageBackupsDialog(
            profileName = dialog.profile.name,
            backups = dialog.backups,
            onDelete = { model.deleteBackup(dialog.profile, it) },
            onDismiss = model::closeDialog
        )
        is MainDialog.DeleteProfile -> ConfirmDialog(
            title = "Delete Profile",
            message = "Are you sure you want to delete the profile \"${dialog.profile.name}\"? This action cannot be undone.",
            confirmText = "Delete",
            onConfirm = { model.deleteProfile(dialog.profile) },
            onDismiss = model::closeDialog
        )
    }

    state.failedJob?.let { failed ->
        val message = failed.outcome.message
        if (failed.kind == SaveJobs.Kind.RESTORE) {
            ProblemDialog(Problem("Restore Failed", message), onDismiss = model::closeFailedJob)
        } else {
            BackupFailedDialog(
                profile = state.profiles.find { it.id == failed.profileId },
                message = message,
                onDismiss = model::closeFailedJob
            )
        }
    }
    state.problem?.let { ProblemDialog(it, onDismiss = model::closeProblem) }
    state.notice?.let {
        ProblemDialog(Problem("Profiles and Settings", it), onDismiss = model::closeNotice)
    }
    state.storageProblem?.let {
        ProblemDialog(Problem("Backup Folder", it), onDismiss = model::closeStorageProblem)
    }
}
