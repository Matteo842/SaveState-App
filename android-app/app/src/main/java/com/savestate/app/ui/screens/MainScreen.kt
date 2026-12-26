package com.savestate.app.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.savestate.app.controller.FocusMove
import com.savestate.app.data.model.GameProfile
import com.savestate.app.ui.components.*
import com.savestate.app.ui.theme.*

/**
 * Main screen of SaveState Android app
 * Mirrors the desktop application layout:
 * - Top bar with title and icons
 * - Profiles section with scrollable list
 * - Actions section (Backup, Restore, Manage Backups)
 * - General section (New Profile, Settings)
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
    appVersion: String,
    modifier: Modifier = Modifier,
    /** Shown instead of "No profiles yet" while the profiles cannot be read */
    emptyMessage: String? = null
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBackground)
            .onFocusChanged { gamepad.controlsFocused.value = it.hasFocus }
            .safeDrawingPadding()
    ) {
        // Top app bar - matching desktop title bar
        SaveStateTopBar(
            appVersion = appVersion,
            isDarkTheme = isDarkTheme,
            onThemeToggle = onThemeToggle,
            onSettingsClick = onSettingsClick,
            onControllerClick = onControllerClick,
            compact = isLandscape
        )

        val contentPadding = if (isLandscape) 6.dp else 12.dp

        if (isLandscape) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
                    .padding(contentPadding)
            ) {
                val railExtraDense = maxHeight < 292.dp
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    ProfilesSection(
                        profiles = profiles,
                        selectedProfile = selectedProfile,
                        onProfileSelect = onProfileSelect,
                        onFavoriteToggle = onFavoriteToggle,
                        onDeleteProfile = onDeleteProfile,
                        onEditProfile = onEditProfile,
                        compact = true,
                        showSectionTitle = false,
                        showBackupFooter = false,
                        compactTable = true,
                        controllerMode = controllerMode,
                        controlsFocused = controlsFocused,
                        starFocus = starFocus,
                        emptyMessage = emptyMessage,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    ProfileDetailPanel(
                        profile = selectedProfile,
                        onEditProfile = onEditProfile,
                        editFocus = editFocus,
                        modifier = Modifier
                            .weight(1.05f)
                            .fillMaxHeight(),
                        ultraCompact = railExtraDense
                    )
                    LandscapeUnifiedActionRail(
                        onBackupClick = onBackupClick,
                        onRestoreClick = onRestoreClick,
                        onManageBackupsClick = onManageBackupsClick,
                        onNewProfileClick = onNewProfileClick,
                        onSettingsClick = onSettingsClick,
                        hasProfileSelected = selectedProfile != null,
                        extraDense = railExtraDense,
                        controllerMode = controllerMode,
                        newProfileFocus = newProfileFocus,
                        modifier = Modifier.fillMaxHeight()
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
            ) {
                ProfilesSection(
                    profiles = profiles,
                    selectedProfile = selectedProfile,
                    onProfileSelect = onProfileSelect,
                    onFavoriteToggle = onFavoriteToggle,
                    onDeleteProfile = onDeleteProfile,
                    onEditProfile = onEditProfile,
                    controllerMode = controllerMode,
                    controlsFocused = controlsFocused,
                    starFocus = starFocus,
                    editFocus = editFocus,
                    emptyMessage = emptyMessage,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.height(12.dp))

                ActionsSection(
                    onBackupClick = onBackupClick,
                    onRestoreClick = onRestoreClick,
                    onManageBackupsClick = onManageBackupsClick,
                    hasProfileSelected = selectedProfile != null,
                    controllerMode = controllerMode
                )

                Spacer(modifier = Modifier.height(8.dp))

                GeneralSection(
                    onNewProfileClick = onNewProfileClick,
                    onSettingsClick = onSettingsClick,
                    controllerMode = controllerMode,
                    newProfileFocus = newProfileFocus
                )

                Spacer(modifier = Modifier.height(8.dp))
            }
        }

    }
}

/**
 * Profiles section with table header and scrollable list
 * Matches desktop "Profiles" group box styling
 */
@Composable
fun ProfilesSection(
    profiles: List<GameProfile>,
    selectedProfile: GameProfile?,
    onProfileSelect: (String) -> Unit,
    onFavoriteToggle: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onEditProfile: (String) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    /** Landscape: hide red "Profiles" label to free vertical space for the list */
    showSectionTitle: Boolean = true,
    /** When false, backup summary lives in the detail panel (landscape master-detail) */
    showBackupFooter: Boolean = true,
    /** Tighter table header / rows (landscape list) */
    compactTable: Boolean = false,
    controllerMode: Boolean = false,
    /** The gamepad is on one of the buttons, and not on the list */
    controlsFocused: Boolean = false,
    starFocus: FocusRequester = remember { FocusRequester() },
    /** Null in landscape: the button to edit is in the detail panel */
    editFocus: FocusRequester? = null,
    emptyMessage: String? = null
) {
    val listState = rememberLazyListState()

    LaunchedEffect(selectedProfile?.id, controllerMode) {
        val index = profiles.indexOfFirst { it.id == selectedProfile?.id }
        if (controllerMode && index != -1) listState.animateScrollToItem(index)
    }

    Column(modifier = modifier.fillMaxWidth().fillMaxHeight()) {
        if (showSectionTitle) {
            SectionHeader(title = "Profiles", compact = compact)
        }

        // Profile list container with border (like desktop group box)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(4.dp)),
            color = DarkSurfaceVariant,
            shape = RoundedCornerShape(4.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, SaveStateRed.copy(alpha = 0.3f))
        ) {
            Column {
                // Table header
                ProfileTableHeader(compact = compactTable)
                
                // Divider
                HorizontalDivider(
                    color = DarkSurface,
                    thickness = 1.dp
                )
                
                // Profiles list
                if (profiles.isEmpty()) {
                    // Empty state
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f)
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = emptyMessage ?: "No profiles yet.\nTap \"New Profile...\" to add your first game.",
                            color = TextMuted,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        itemsIndexed(profiles) { index, profile ->
                            ProfileCard(
                                profile = profile,
                                isSelected = profile.id == selectedProfile?.id,
                                isAlternateRow = index % 2 == 1,
                                onProfileClick = { onProfileSelect(profile.id) },
                                onFavoriteClick = { onFavoriteToggle(profile.id) },
                                onDeleteClick = { onDeleteProfile(profile.id) },
                                onEditClick = { onEditProfile(profile.id) },
                                isFirst = index == 0,
                                compact = compactTable,
                                isFocusedByController = profile.id == selectedProfile?.id &&
                                    controllerMode && !controlsFocused,
                                controllerMode = controllerMode,
                                starFocus = starFocus,
                                editFocus = editFocus
                            )
                        }
                    }
                }


                if (showBackupFooter) {
                    // Backup Info Footer
                    HorizontalDivider(
                        color = DarkSurface,
                        thickness = 1.dp
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (compact) 40.dp else 50.dp)
                            .background(DarkSurfaceVariant)
                            .padding(horizontal = if (compact) 10.dp else 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        val footerStyle =
                            if (compact) MaterialTheme.typography.bodySmall
                            else MaterialTheme.typography.bodyMedium
                        if (selectedProfile != null) {
                            if (selectedProfile.backupCount > 0 && selectedProfile.lastBackup != null) {
                                Text(
                                    text = "Backups: ${selectedProfile.backupCount} | Last: ${selectedProfile.lastBackup}",
                                    style = footerStyle,
                                    color = TextSecondary,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            } else {
                                Text(
                                    text = "No backups available",
                                    style = footerStyle,
                                    color = TextMuted,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        } else {
                            Text(
                                text = "Select a profile to view details",
                                style = footerStyle,
                                color = TextMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
