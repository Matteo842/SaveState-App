package com.savestate.app.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import com.savestate.app.controller.FocusMove
import com.savestate.app.data.SaveJobs
import com.savestate.app.data.model.GameProfile
import com.savestate.app.ui.components.*

/**
 * The main screen, with the boxes of the desktop: the profiles, Actions (Backup, Restore, Manage
 * Backups) and General (New Profile, Settings). In landscape the list has the details of the
 * selected profile and the buttons at its side.
 *
 * With the gamepad, up and down select a profile. Left and right go from the list to the
 * buttons around it, and B comes back.
 *
 * @param profiles in the order to show
 */
@Composable
fun MainScreen(
    profiles: List<GameProfile>,
    selectedProfile: GameProfile?,
    onProfileSelect: (String) -> Unit,
    onFavoriteToggle: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onEditProfile: (String) -> Unit,
    onBackupClick: () -> Unit,
    onRestoreClick: () -> Unit,
    onManageBackupsClick: () -> Unit,
    onNewProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onThemeToggle: () -> Unit,
    onControllerClick: () -> Unit,
    isDarkTheme: Boolean = true,
    modifier: Modifier = Modifier,
    /** Shown instead of "No profiles yet" while the profiles cannot be read */
    emptyMessage: String? = null,
    /** The backup or the restore that is being done now */
    running: SaveJobs.Kind? = null
) {

    val isLandscape =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val gamepad = LocalGamepad.current
    val controllerMode by gamepad.controllerMode.collectAsState()
    val controlsFocused by gamepad.controlsFocused.collectAsState()
    val starFocus = remember { FocusRequester() }
    val editFocus = remember { FocusRequester() }
    val newProfileFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val inputMode = LocalInputModeManager.current

    LaunchedEffect(gamepad) {
        gamepad.focusMoves.collect { move ->
            val target = when (move) {
                FocusMove.TO_LIST -> {
                    focusManager.clearFocus()
                    return@collect
                }
                FocusMove.LEFT_OF_LIST -> starFocus
                FocusMove.RIGHT_OF_LIST -> editFocus
            }
            // Without a selected profile those two buttons are not there.
            if (!inputMode.takeFocus(target)) inputMode.takeFocus(newProfileFocus)
        }
    }
    DisposableEffect(gamepad) {
        onDispose { gamepad.controlsFocused.value = false }
    }

    val now = rememberNow()
    val actions = MainActions(
        onBackup = onBackupClick,
        onRestore = onRestoreClick,
        onManageBackups = onManageBackupsClick,
        onNewProfile = onNewProfileClick,
        onSettings = onSettingsClick,
        hasProfileSelected = selectedProfile != null,
        running = running,
        controllerMode = controllerMode
    )

    @Composable
    fun Profiles(modifier: Modifier) = ProfilesBox(
        profiles = profiles,
        now = now,
        selectedProfile = selectedProfile,
        onProfileSelect = onProfileSelect,
        onFavoriteToggle = onFavoriteToggle,
        onDeleteProfile = onDeleteProfile,
        onEditProfile = onEditProfile,
        controllerMode = controllerMode,
        controlsFocused = controlsFocused,
        starFocus = starFocus,
        // In landscape the button to edit is in the detail panel
        editFocus = editFocus.takeIf { !isLandscape },
        emptyMessage = emptyMessage,
        modifier = modifier
    )

    AppScreen(
        modifier = modifier.onFocusChanged { gamepad.controlsFocused.value = it.hasFocus },
        topBar = {
            SaveStateTopBar(
                isDarkTheme = isDarkTheme,
                onThemeToggle = onThemeToggle,
                onSettingsClick = onSettingsClick,
                onControllerClick = onControllerClick,
                compact = isLandscape
            )
        }
    ) {
        if (isLandscape) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Profiles(Modifier.weight(1.15f).fillMaxHeight())
                ProfileDetailPanel(
                    profile = selectedProfile,
                    now = now,
                    onEditProfile = onEditProfile,
                    editFocus = editFocus,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                ActionRail(actions, newProfileFocus, Modifier.fillMaxHeight())
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Profiles(Modifier.weight(1f))
                ActionBoxes(actions, newProfileFocus)
            }
        }
    }
}

/** The "Profiles" box with the list. */
@Composable
private fun ProfilesBox(
    profiles: List<GameProfile>,
    now: Long,
    selectedProfile: GameProfile?,
    onProfileSelect: (String) -> Unit,
    onFavoriteToggle: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onEditProfile: (String) -> Unit,
    controllerMode: Boolean,
    /** The gamepad is on one of the buttons, and not on the list */
    controlsFocused: Boolean,
    starFocus: FocusRequester,
    editFocus: FocusRequester?,
    emptyMessage: String?,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    LaunchedEffect(selectedProfile?.id, controllerMode) {
        val index = profiles.indexOfFirst { it.id == selectedProfile?.id }
        // With the touch the list moves only to show a row that is not all in view, like a new profile
        val view = listState.layoutInfo
        val isInView = view.visibleItemsInfo.any {
            it.index == index && it.offset >= view.viewportStartOffset && it.offset + it.size <= view.viewportEndOffset
        }
        if (index != -1 && (controllerMode || !isInView)) listState.animateScrollToItem(index)
    }

    GroupBox(title = "Profiles", modifier = modifier, fill = true) {
        if (profiles.isEmpty()) {
            EmptyState(
                title = emptyMessage?.substringBefore('\n') ?: "No profiles yet",
                text = if (emptyMessage != null) emptyMessage.substringAfter('\n', "").ifEmpty { null }
                    else "Tap \"New Profile...\" and choose an emulator and a game.",
                modifier = Modifier.fillMaxSize()
            )
            return@GroupBox
        }
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize().listBox()) {
            items(profiles, key = { it.id }) { profile ->
                val isSelected = profile.id == selectedProfile?.id
                ProfileCard(
                    profile = profile,
                    now = now,
                    isSelected = isSelected,
                    onProfileClick = { onProfileSelect(profile.id) },
                    onFavoriteClick = { onFavoriteToggle(profile.id) },
                    onDeleteClick = { onDeleteProfile(profile.id) },
                    onEditClick = { onEditProfile(profile.id) },
                    isFirst = profile.id == profiles.first().id,
                    isFocusedByController = isSelected && controllerMode && !controlsFocused,
                    controllerMode = controllerMode,
                    starFocus = starFocus,
                    editFocus = editFocus
                )
            }
        }
    }
}
