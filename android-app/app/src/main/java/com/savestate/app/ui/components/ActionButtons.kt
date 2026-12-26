package com.savestate.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savestate.app.data.SaveJobs
import com.savestate.app.ui.theme.*
import com.savestate.app.ui.tutorial.tutorialTarget

/**
 * Gamepad button badge (Xbox style: green A, red B, blue X, yellow Y)
 */
@Composable
fun GamepadBadge(
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    val bgColor = when (label.uppercase()) {
        "A" -> BadgeA
        "B" -> BadgeB
        "X" -> BadgeX
        "Y" -> BadgeY
        else -> BadgeDefault
    }
    Box(
        modifier = modifier
            .size(size)
            .background(bgColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = badgeText(bgColor),
            fontSize = (size.value * 0.56f).sp,
            fontWeight = FontWeight.Bold,
            lineHeight = (size.value * 0.56f).sp
        )
    }
}

/** White cannot be read on the yellow of Y. */
fun badgeText(badge: Color): Color = if (badge == BadgeY) Color(0xFF1E1E1E) else Color.White

/** What a button does, that decides its colors: the same everywhere, as on the desktop. */
enum class ButtonKind {
    NORMAL,
    /** Green: it confirms */
    SAVE,
    /** Red: it deletes */
    DANGER,
    BACKUP,
    RESTORE,
    MANAGE
}

/**
 * Every button of the app.
 *
 * @param gamepadBadge the button of the gamepad that does the same, shown in place of the icon
 * @param isBusy it is doing its work: a spinner in place of the icon
 */
@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    kind: ButtonKind = ButtonKind.NORMAL,
    enabled: Boolean = true,
    height: Dp = 44.dp,
    gamepadBadge: String? = null,
    isBusy: Boolean = false
) {
    val colors = LocalAppColors.current
    val isAction = kind == ButtonKind.BACKUP || kind == ButtonKind.RESTORE || kind == ButtonKind.MANAGE
    val container = when (kind) {
        ButtonKind.NORMAL -> colors.button
        ButtonKind.SAVE -> colors.save
        ButtonKind.DANGER -> colors.danger
        else -> colors.action
    }
    val border = when (kind) {
        ButtonKind.NORMAL -> colors.buttonBorder
        ButtonKind.SAVE -> colors.saveBorder
        ButtonKind.DANGER -> colors.dangerBorder
        else -> colors.actionBorder
    }
    val content = when (kind) {
        ButtonKind.NORMAL -> colors.textPrimary
        ButtonKind.SAVE, ButtonKind.DANGER -> colors.onAccent
        ButtonKind.BACKUP -> colors.backupText
        ButtonKind.RESTORE -> colors.restoreText
        ButtonKind.MANAGE -> colors.manageText
    }
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(height).focusRing(BoxShape),
        shape = BoxShape,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = if (isAction) colors.action else Color.Transparent,
            disabledContentColor = if (isBusy) content else colors.disabledText
        ),
        border = BorderStroke(1.dp, if (enabled) border else colors.disabledBorder),
        contentPadding = PaddingValues(horizontal = 8.dp)
    ) {
        val iconSize = if (height < 36.dp) 17.dp else 20.dp
        when {
            isBusy -> CircularProgressIndicator(
                modifier = Modifier.size(iconSize - 2.dp), color = content, strokeWidth = 2.dp
            )
            gamepadBadge != null -> GamepadBadge(label = gamepadBadge, size = iconSize)
            icon != null -> Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize))
        }
        if (isBusy || gamepadBadge != null || icon != null) Spacer(modifier = Modifier.width(6.dp))
        // With big text sizes the words get smaller until they fit, instead of ending with dots
        val configuration = LocalConfiguration.current
        var fontScale by remember(text, configuration) { mutableFloatStateOf(1f) }
        Text(
            text = text,
            fontSize = (if (height < 36.dp) 13.sp else 14.sp) * fontScale,
            fontWeight = if (kind == ButtonKind.NORMAL) FontWeight.Medium else FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (it.isLineEllipsized(0) && fontScale > 0.6f) fontScale -= 0.05f }
        )
    }
}

/** Backup, Restore, Manage, New Profile and Settings: what the buttons of the main screen need. */
class MainActions(
    val onBackup: () -> Unit,
    val onRestore: () -> Unit,
    val onManageBackups: () -> Unit,
    val onNewProfile: () -> Unit,
    val onSettings: () -> Unit,
    val hasProfileSelected: Boolean,
    /** The work that is being done now, null when there is none */
    val running: SaveJobs.Kind?,
    val controllerMode: Boolean
) {
    fun badge(label: String): String? = label.takeIf { controllerMode }
}

@Composable
private fun BackupButton(actions: MainActions, modifier: Modifier, height: Dp) = AppButton(
    text = "Backup",
    icon = LineIcons.Backup,
    kind = ButtonKind.BACKUP,
    onClick = actions.onBackup,
    enabled = actions.hasProfileSelected && actions.running == null,
    isBusy = actions.running == SaveJobs.Kind.BACKUP,
    gamepadBadge = actions.badge("A"),
    height = height,
    modifier = modifier.tutorialTarget("backup_btn")
)

@Composable
private fun RestoreButton(actions: MainActions, modifier: Modifier, height: Dp) = AppButton(
    text = "Restore",
    icon = LineIcons.Restore,
    kind = ButtonKind.RESTORE,
    onClick = actions.onRestore,
    enabled = actions.hasProfileSelected && actions.running == null,
    isBusy = actions.running == SaveJobs.Kind.RESTORE,
    gamepadBadge = actions.badge("X"),
    height = height,
    modifier = modifier.tutorialTarget("restore_btn")
)

@Composable
private fun ManageButton(actions: MainActions, text: String, modifier: Modifier, height: Dp) = AppButton(
    text = text,
    icon = LineIcons.ManageBackups,
    kind = ButtonKind.MANAGE,
    onClick = actions.onManageBackups,
    enabled = actions.hasProfileSelected,
    gamepadBadge = actions.badge("Y"),
    height = height,
    modifier = modifier.tutorialTarget("manage_btn")
)

@Composable
private fun NewProfileButton(actions: MainActions, focus: FocusRequester, modifier: Modifier, height: Dp) = AppButton(
    text = "New Profile...",
    icon = LineIcons.Add,
    onClick = actions.onNewProfile,
    gamepadBadge = actions.badge("St"),
    height = height,
    modifier = modifier.focusRequester(focus).tutorialTarget("new_profile_btn")
)

@Composable
private fun SettingsButton(actions: MainActions, modifier: Modifier, height: Dp) = AppButton(
    text = "Settings",
    icon = LineIcons.Settings,
    onClick = actions.onSettings,
    gamepadBadge = actions.badge("Bk"),
    height = height,
    modifier = modifier
)

/** The "Actions" and "General" boxes under the list, as on the desktop. */
@Composable
fun ActionBoxes(actions: MainActions, newProfileFocus: FocusRequester, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupBox(title = "Actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BackupButton(actions, Modifier.weight(1f), 48.dp)
                RestoreButton(actions, Modifier.weight(1f), 48.dp)
                ManageButton(actions, "Manage", Modifier.weight(1f), 48.dp)
            }
        }
        GroupBox(title = "General") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NewProfileButton(actions, newProfileFocus, Modifier.weight(1f), 44.dp)
                SettingsButton(actions, Modifier.weight(1f), 44.dp)
            }
        }
    }
}

/**
 * The same buttons in a column at the side, in landscape. It never scrolls: the buttons get lower
 * when there is little room.
 */
@Composable
fun ActionRail(actions: MainActions, newProfileFocus: FocusRequester, modifier: Modifier = Modifier) {
    GroupBox(
        title = "Actions",
        fill = true,
        modifier = modifier.width(172.dp),
        padding = PaddingValues(start = 8.dp, end = 8.dp, top = 14.dp, bottom = 8.dp)
    ) {
        BoxWithConstraints {
            // Five buttons, three gaps between them and one bigger in the middle
            val gap = if (maxHeight < 210.dp) 4.dp else 6.dp
            val height = ((maxHeight - gap * 5) / 5).coerceIn(28.dp, 44.dp)
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
                BackupButton(actions, Modifier.fillMaxWidth(), height)
                RestoreButton(actions, Modifier.fillMaxWidth(), height)
                ManageButton(actions, "Manage Backups", Modifier.fillMaxWidth(), height)
                Spacer(modifier = Modifier.weight(1f))
                NewProfileButton(actions, newProfileFocus, Modifier.fillMaxWidth(), height)
                SettingsButton(actions, Modifier.fillMaxWidth(), height)
            }
        }
    }
}
