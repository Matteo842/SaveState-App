package com.savestate.app.ui.dialogs

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import com.savestate.app.data.BackupInfo
import com.savestate.app.ui.components.AppDialog
import com.savestate.app.ui.components.ButtonKind
import com.savestate.app.ui.components.LineIcons
import com.savestate.app.ui.components.LocalGamepad
import com.savestate.app.ui.components.dateTimeText
import com.savestate.app.ui.components.dialogHeight
import com.savestate.app.ui.components.listBox
import com.savestate.app.ui.components.listRow
import com.savestate.app.ui.components.rememberNow
import com.savestate.app.ui.components.startFocus
import com.savestate.app.ui.theme.LocalAppColors

/**
 * Dialog for managing backups (delete only). With the gamepad, A deletes the backup that has
 * the focus, after a question.
 */
@Composable
fun ManageBackupsDialog(
    profileName: String,
    backups: List<BackupInfo>,
    onDelete: (BackupInfo) -> Unit,
    onDismiss: () -> Unit
) {
    var askedBackup by rememberSaveable { mutableStateOf<String?>(null) }
    val controllerMode by LocalGamepad.current.controllerMode.collectAsState()
    val now = rememberNow()

    AppDialog(
        title = "Manage Backups",
        subtitle = profileName,
        onDismiss = onDismiss,
        height = dialogHeight(0.8f)
    ) {
        if (backups.isEmpty()) {
            NoBackups()
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = if (controllerMode) 0.dp else 12.dp)
                    .listBox()
                    .startFocus(key = backups)
            ) {
                itemsIndexed(backups) { index, backup ->
                    ManageBackupItem(
                        backup = backup,
                        isNewest = index == 0,
                        isLast = index == backups.lastIndex,
                        now = now,
                        onDelete = { askedBackup = backup.filePath }
                    )
                }
            }
        }
        if (controllerMode) GamepadHints("A" to "Delete", "B" to "Back")

        // Delete confirmation dialog
        backups.find { it.filePath == askedBackup }?.let { backup ->
            MessageDialog(
                title = { Text("Delete Backup?") },
                confirmText = "Delete",
                confirmKind = ButtonKind.DANGER,
                onConfirm = {
                    askedBackup = null
                    onDelete(backup)
                },
                onDismiss = { askedBackup = null },
                dismissText = "Cancel"
            ) {
                Text(
                    "The backup of ${dateTimeText(backup.createdAt)} (${backup.formattedSize}) will be deleted. " +
                        "This action cannot be undone."
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ManageBackupItem(
    backup: BackupInfo,
    isNewest: Boolean,
    isLast: Boolean,
    now: Long,
    onDelete: () -> Unit
) {
    val colors = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }
    val row = remember { BringIntoViewRequester() }
    LaunchedEffect(isFocused) { if (isFocused) row.bringIntoView() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(row)
            .listRow(isSelected = false, isLast = isLast)
            .then(if (isFocused) Modifier.border(2.dp, colors.padFocus) else Modifier)
            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BackupText(backup, isNewest, now, Modifier.weight(1f))
        IconButton(
            onClick = onDelete,
            // The whole row shows the focus
            modifier = Modifier.onFocusChanged { isFocused = it.isFocused }
        ) {
            Icon(
                imageVector = LineIcons.Trash,
                contentDescription = "Delete the backup of ${dateTimeText(backup.createdAt)}",
                tint = colors.statusError,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
