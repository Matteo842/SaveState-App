package com.savestate.app.ui.screens

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savestate.app.controller.GamepadAction
import com.savestate.app.controller.GamepadRouter
import com.savestate.app.ui.components.AppButton
import com.savestate.app.ui.components.AppScreen
import com.savestate.app.ui.components.BackBar
import com.savestate.app.ui.components.BoxShape
import com.savestate.app.ui.components.ButtonKind
import com.savestate.app.ui.components.GamepadMenu
import com.savestate.app.ui.components.GroupBox
import com.savestate.app.ui.components.LineIcons
import com.savestate.app.ui.components.badgeText
import com.savestate.app.ui.components.focusRing
import com.savestate.app.ui.components.isShortScreen
import com.savestate.app.ui.components.startFocus
import com.savestate.app.ui.dialogs.askBeforeLosingChanges
import com.savestate.app.ui.theme.*

/** What each button of the gamepad does. The buttons at the bottom are always on the screen. */
@Composable
fun ControllerSettingsScreen(
    initialMappings: Map<Int, GamepadAction>,
    controllerConnected: Boolean,
    onSave: (Map<Int, GamepadAction>) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Current mapping state inside screen (starts with loaded mappings)
    var currentMappings by rememberSaveable(stateSaver = MappingsSaver) { mutableStateOf(initialMappings) }
    val goBack = askBeforeLosingChanges(hasChanges = currentMappings != initialMappings, onClose = onClose)

    AppScreen(
        modifier = modifier,
        topBar = {
            BackBar(title = "Controller", onBack = goBack) { ConnectionStatus(controllerConnected) }
        }
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            GroupBox(title = "Button Mapping") {
                Text(
                    text = "D-pad and left stick always move in the list and between the buttons.",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(start = 2.dp, bottom = 10.dp)
                )
                Column(modifier = Modifier.startFocus(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MAPPED_BUTTONS.forEach { button ->
                        MappingRow(
                            button = button,
                            currentAction = currentMappings[button.keyCode] ?: GamepadAction.NONE,
                            onActionSelected = { currentMappings = currentMappings + (button.keyCode to it) }
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = LocalAppColors.current.titleBarLine)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = if (isShortScreen()) 6.dp else 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppButton(
                text = "Defaults",
                icon = LineIcons.Refresh,
                onClick = { currentMappings = GamepadRouter.DEFAULT_MAPPINGS },
                modifier = Modifier.weight(1.15f)
            )
            AppButton(text = "Cancel", onClick = onClose, modifier = Modifier.weight(1f))
            AppButton(
                text = "Save",
                kind = ButtonKind.SAVE,
                onClick = { onSave(currentMappings) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ConnectionStatus(isConnected: Boolean) = Row(
    modifier = Modifier.padding(end = 12.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    // Without a controller nothing is wrong: no red here
    val color = if (isConnected) StatusSuccess else TextMuted
    Box(modifier = Modifier.size(8.dp).background(color, CircleShape))
    Spacer(modifier = Modifier.width(6.dp))
    Text(text = if (isConnected) "Connected" else "Not connected", color = color, fontSize = 13.sp)
}

@Composable
private fun MappingRow(
    button: MappedButton,
    currentAction: GamepadAction,
    onActionSelected: (GamepadAction) -> Unit
) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(
        modifier = Modifier.width(68.dp).height(30.dp).background(button.color, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(text = button.name, color = badgeText(button.color), fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
    Spacer(modifier = Modifier.width(12.dp))
    ActionDropdown(currentAction, onActionSelected, Modifier.weight(1f))
}

@Composable
private fun ActionDropdown(
    currentAction: GamepadAction,
    onActionSelected: (GamepadAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .focusRing(BoxShape)
                .clip(BoxShape)
                .background(colors.field)
                .border(1.dp, colors.line, BoxShape)
                .clickable { expanded = true }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = getActionDisplayName(currentAction),
                color = if (currentAction == GamepadAction.NONE) colors.textMuted else colors.textPrimary,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f)
            )
            Icon(
                LineIcons.Down, contentDescription = null, tint = colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }

        GamepadMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ELIGIBLE_ACTIONS.forEach { action ->
                val isCurrent = action == currentAction
                DropdownMenuItem(
                    modifier = (if (isCurrent) Modifier.startFocus() else Modifier).focusRing(),
                    text = {
                        Text(
                            text = getActionDisplayName(action),
                            color = colors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        onActionSelected(action)
                        expanded = false
                    }
                )
            }
        }
    }
}

private val ELIGIBLE_ACTIONS = listOf(
    GamepadAction.BACKUP,
    GamepadAction.RESTORE,
    GamepadAction.MANAGE_BACKUPS,
    GamepadAction.DELETE,
    GamepadAction.NEW_PROFILE,
    GamepadAction.SETTINGS,
    GamepadAction.PAGE_UP,
    GamepadAction.PAGE_DOWN,
    GamepadAction.NONE
)

private fun getActionDisplayName(action: GamepadAction): String {
    return when (action) {
        GamepadAction.BACKUP -> "Backup"
        GamepadAction.RESTORE -> "Restore"
        GamepadAction.MANAGE_BACKUPS -> "Manage Backups"
        GamepadAction.DELETE -> "Delete profile"
        GamepadAction.NEW_PROFILE -> "New profile"
        GamepadAction.SETTINGS -> "Settings"
        GamepadAction.PAGE_UP -> "Page up"
        GamepadAction.PAGE_DOWN -> "Page down"
        GamepadAction.NONE -> "None"
        GamepadAction.NAV_UP -> "Navigate up"
        GamepadAction.NAV_DOWN -> "Navigate down"
    }
}

private val MappingsSaver = Saver<Map<Int, GamepadAction>, HashMap<Int, String>>(
    save = { mappings -> mappings.mapValuesTo(HashMap()) { it.value.name } },
    restore = { names -> names.mapValues { GamepadAction.valueOf(it.value) } }
)

private class MappedButton(val name: String, val color: Color, val keyCode: Int)

private val MAPPED_BUTTONS = listOf(
    MappedButton("A", BadgeA, KeyEvent.KEYCODE_BUTTON_A),
    MappedButton("B", BadgeB, KeyEvent.KEYCODE_BUTTON_B),
    MappedButton("X", BadgeX, KeyEvent.KEYCODE_BUTTON_X),
    MappedButton("Y", BadgeY, KeyEvent.KEYCODE_BUTTON_Y),
    MappedButton("Start", BadgeDefault, KeyEvent.KEYCODE_BUTTON_START),
    MappedButton("Select", BadgeDefault, KeyEvent.KEYCODE_BUTTON_SELECT),
    MappedButton("LB", BadgeDefault, KeyEvent.KEYCODE_BUTTON_L1),
    MappedButton("RB", BadgeDefault, KeyEvent.KEYCODE_BUTTON_R1)
)
