package com.savestate.app.ui.dialogs

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.savestate.app.data.BackupInfo
import com.savestate.app.ui.components.GamepadDialog
import com.savestate.app.ui.components.LocalGamepad
import com.savestate.app.ui.components.dialogHeight
import com.savestate.app.ui.components.focusRing
import com.savestate.app.ui.components.isShortScreen
import com.savestate.app.ui.components.startFocus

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

    val height = dialogHeight(0.8f)
    GamepadDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .height(height)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF1a1f2e),
                            Color(0xFF0d1117)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    color = Color(0xFF3d4663),
                    shape = RoundedCornerShape(24.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = if (isShortScreen()) 10.dp else 20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Manage Backups",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = profileName,
                            fontSize = 14.sp,
                            color = Color(0xFF8b949e)
                        )
                    }
                    
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.focusRing(CircleShape, Color.White)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color(0xFF8b949e)
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(if (isShortScreen()) 4.dp else 16.dp))
                
                // Content
                if (backups.isEmpty()) {
                    // No backups available
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "📦",
                                fontSize = 48.sp
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "No backups available",
                                fontSize = 18.sp,
                                color = Color(0xFF8b949e)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Create a backup first using the Backup button",
                                fontSize = 14.sp,
                                color = Color(0xFF6e7681),
                                modifier = Modifier.padding(horizontal = 32.dp)
                            )
                        }
                    }
                } else {
                    // Backup list
                    Text(
                        text = "Tap the delete icon to remove a backup:",
                        fontSize = 14.sp,
                        color = Color(0xFF8b949e),
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    
                    LazyColumn(
                        modifier = Modifier.weight(1f).startFocus(key = backups),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(backups) { backup ->
                            ManageBackupItem(
                                backup = backup,
                                onDelete = { askedBackup = backup.filePath }
                            )
                        }
                    }
                }
                
                if (controllerMode) {
                    Spacer(modifier = Modifier.height(if (isShortScreen()) 8.dp else 16.dp))
                    // Premium controller navigation hints
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .background(Color(0xFF161b22), shape = RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFF3d4663), shape = RoundedCornerShape(12.dp))
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .background(Color(0xFFf85149), shape = CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "A",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "Delete",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .background(Color(0xFF8b949e), shape = CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "B",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "Back",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
        
        // Delete confirmation dialog
        backups.find { it.filePath == askedBackup }?.let { backup ->
            MessageDialog(
                title = { Text("Delete Backup?") },
                confirmText = "Delete",
                onConfirm = {
                    askedBackup = null
                    onDelete(backup)
                },
                onDismiss = { askedBackup = null },
                dismissText = "Cancel",
                colors = MessageColors(
                    container = Color(0xFF161b22),
                    title = Color.White,
                    text = Color(0xFFc9d1d9),
                    confirm = Color(0xFFf85149),
                    dismiss = MaterialTheme.colorScheme.primary,
                    ring = Color.White
                )
            ) {
                Text("Are you sure you want to delete this backup?\n\n${backup.fileName}\n\nThis action cannot be undone.")
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ManageBackupItem(
    backup: BackupInfo,
    onDelete: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val row = remember { BringIntoViewRequester() }
    LaunchedEffect(isFocused) { if (isFocused) row.bringIntoView() }
    val borderColor = if (isFocused) Color(0xFFf85149) else Color(0xFF30363d)
    val backgroundColor = if (isFocused) Color(0xFF1f1515) else Color.Transparent
    
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(row)
            .clip(RoundedCornerShape(12.dp))
            .background(backgroundColor)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = backup.formattedDate,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = backup.formattedSize,
                    fontSize = 13.sp,
                    color = Color(0xFF8b949e)
                )
                Text(
                    text = backup.fileName,
                    fontSize = 13.sp,
                    color = Color(0xFF6e7681),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        
        IconButton(
            onClick = onDelete,
            // The whole row shows the focus
            modifier = Modifier.onFocusChanged { isFocused = it.isFocused }
        ) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = "Delete backup",
                tint = Color(0xFFf85149)
            )
        }
    }
}
