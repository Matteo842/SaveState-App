package com.savestate.app.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savestate.app.data.BackupInfo
import com.savestate.app.ui.components.AppButton
import com.savestate.app.ui.components.AppDialog
import com.savestate.app.ui.components.ButtonKind
import com.savestate.app.ui.components.LineIcons
import com.savestate.app.ui.components.LocalGamepad
import com.savestate.app.ui.components.dialogHeight
import com.savestate.app.ui.components.focusRing
import com.savestate.app.ui.components.listBox
import com.savestate.app.ui.components.listRow
import com.savestate.app.ui.components.rememberNow
import com.savestate.app.ui.components.startFocus
import com.savestate.app.ui.theme.TextSecondary

/**
 * Dialog for selecting a backup to restore from. A touch selects a backup and the button
 * restores it. With the gamepad the backup that has the focus is the selected one, and A
 * restores it.
 *
 * @param isCovered another dialog is above this one
 */
@Composable
fun RestoreBackupDialog(
    profileName: String,
    backups: List<BackupInfo>,
    isRestoring: Boolean,
    isCovered: Boolean,
    onRestore: (BackupInfo) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedBackup by remember(backups) { mutableStateOf(backups.firstOrNull()) }
    val controllerMode by LocalGamepad.current.controllerMode.collectAsState()
    val now = rememberNow()

    AppDialog(
        title = "Restore Backup",
        subtitle = profileName,
        onDismiss = onDismiss,
        height = dialogHeight(0.8f),
        canClose = !isRestoring
    ) {
        if (backups.isEmpty()) {
            NoBackups()
            if (controllerMode) GamepadHints("B" to "Back")
            return@AppDialog
        }
        Text(
            text = "Select a backup. It will replace the current saves of the game.",
            color = TextSecondary,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)
        )
        LazyColumn(
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(horizontal = 12.dp)
                .listBox()
                .startFocus(key = isRestoring || isCovered)
        ) {
            itemsIndexed(backups) { index, backup ->
                BackupText(
                    backup = backup,
                    isNewest = index == 0,
                    now = now,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { if (it.isFocused) selectedBackup = backup }
                        .focusRing()
                        .listRow(isSelected = selectedBackup == backup, isLast = index == backups.lastIndex)
                        .selectable(
                            selected = selectedBackup == backup,
                            enabled = !isRestoring && !isCovered,
                            role = Role.RadioButton,
                            onClick = {
                                selectedBackup = backup
                                if (controllerMode) onRestore(backup)
                            }
                        )
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                )
            }
        }
        if (controllerMode) {
            GamepadHints("A" to if (isRestoring) "Restoring..." else "Restore", "B" to "Back")
        } else {
            AppButton(
                text = if (isRestoring) "Restoring..." else "Restore Selected",
                icon = LineIcons.Restore,
                kind = ButtonKind.SAVE,
                onClick = { selectedBackup?.let(onRestore) },
                enabled = selectedBackup != null && !isRestoring,
                isBusy = isRestoring,
                height = 48.dp,
                modifier = Modifier.fillMaxWidth().padding(12.dp)
            )
        }
    }
}
