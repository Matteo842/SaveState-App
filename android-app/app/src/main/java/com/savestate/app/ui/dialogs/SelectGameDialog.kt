package com.savestate.app.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.savestate.app.data.model.DetectedGame
import com.savestate.app.data.model.EmulatorInfo
import com.savestate.app.ui.components.GamepadDialog
import com.savestate.app.ui.components.dialogHeight
import com.savestate.app.ui.components.focusRing
import com.savestate.app.ui.components.isShortScreen
import com.savestate.app.ui.components.startFocus
import com.savestate.app.ui.main.GameScan
import com.savestate.app.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

/**
 * Dialog to select a game from the detected games list
 * Shows after user selects an emulator
 */
@Composable
fun SelectGameDialog(
    emulator: EmulatorInfo,
    scan: GameScan,
    onScanProtected: (() -> Unit)? = null,
    onGameSelected: (DetectedGame) -> Unit,
    onBrowseFolder: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val detectedGames = scan.games
    val height = dialogHeight(0.75f)
    GamepadDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .height(height),
            shape = RoundedCornerShape(12.dp),
            color = DarkSurface,
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // Header
                GameDialogHeader(
                    emulatorName = emulator.displayName,
                    onClose = onDismiss
                )
                
                // Content: it takes the space that the header and the buttons leave
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (scan.isRunning) {
                    // Loading state
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            CircularProgressIndicator(
                                color = SaveStateRed,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = if (scan.isProtected) "Scanning protected folders..."
                                       else "Scanning folder...",
                                color = TextSecondary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                } else if (detectedGames.isEmpty()) {
                    if (scan.isProtected) {
                        // Protected scan without games: it failed or found nothing.
                        // Offer the manual SAF fallback: many emulators let the user
                        // choose another folder.
                        ProtectedEmptyState(
                            emulatorName = emulator.displayName,
                            problem = scan.problem,
                            onRetryScan = { onScanProtected?.invoke() },
                            onBrowseFolder = onBrowseFolder
                        )
                    } else {
                        // Normal mode: ask user to select folder
                        SelectFolderPrompt(
                            emulator = emulator,
                            problem = scan.problem,
                            onScanProtected = onScanProtected,
                            onBrowseFolder = onBrowseFolder
                        )
                    }
                } else {
                    // Games list with subtitle
                    Column {
                        Text(
                            text = "Found ${detectedGames.size} game(s). Select one to add:",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            lineHeight = 18.sp
                        )
                        
                        LazyColumn(
                            modifier = Modifier
                                .startFocus(key = detectedGames)
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(detectedGames.sortedBy { it.gameName }) { game ->
                                GameListItem(
                                    game = game,
                                    onClick = { onGameSelected(game) }
                                )
                            }
                        }
                    }
                }
                }
                
                // Bottom buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = if (isShortScreen()) 4.dp else 16.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // The user may have saves in a custom folder too
                    if (!scan.isRunning && detectedGames.isNotEmpty()) {
                        TextButton(
                            onClick = onBrowseFolder,
                            modifier = Modifier.focusRing(CircleShape),
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = SaveStateRed
                            )
                        ) {
                            Text("Browse Other Folder")
                        }
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.focusRing(CircleShape),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = TextSecondary
                        )
                    ) {
                        Text("Cancel")
                    }
                }
            }
        }
    }
}

/**
 * Dialog header with emulator name
 */
@Composable
private fun GameDialogHeader(
    emulatorName: String,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(DarkSurfaceVariant)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.SportsEsports,
                contentDescription = null,
                tint = SaveStateRed,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = "Select $emulatorName Game",
                color = SaveStateRed,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
        
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(32.dp).focusRing(CircleShape)
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Close",
                tint = TextSecondary
            )
        }
    }
    
    HorizontalDivider(color = SaveStateRed.copy(alpha = 0.3f))
}

/**
 * Asks for the folder of the saves. The texts come from the entry of the emulator.
 *
 * @param problem why the folder picked before was not good
 * @param onScanProtected null when protected folders are turned off, or not useful
 */
@Composable
private fun SelectFolderPrompt(
    emulator: EmulatorInfo,
    problem: String?,
    onScanProtected: (() -> Unit)?,
    onBrowseFolder: () -> Unit
) {
    val name = emulator.displayName
    val folderToPick = emulator.entry.folderToPick
    val hasOwnFolder = folderToPick == null && emulator.providerAuthority != null
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(modifier = Modifier.weight(1f, fill = false))
        
        // Icon
        Icon(
            imageVector = Icons.Filled.FolderOpen,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = SaveStateRed
        )
        
        // Title
        Text(
            text = "Select Save Folder",
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        
        if (problem != null) {
            Text(
                text = problem,
                color = SaveStateRed,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
        }
        
        // Instructions
        Text(
            text = if (hasOwnFolder) "$name shares its folder with other apps. Open it and tap \"Use this folder\":"
                   else "Navigate to your $name save folder:",
            color = TextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        
        // Path
        Text(
            text = when {
                folderToPick != null -> folderToPick
                hasOwnFolder -> name
                else -> emulator.protectedFolders.first().removePrefix("/storage/emulated/0/")
            },
            color = Color(0xFF4CAF50),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        
        val hint = listOfNotNull(
            "If another folder opens, choose $name in the menu at the top left.".takeIf { hasOwnFolder },
            emulator.entry.pickHint
        ).joinToString("\n").ifEmpty { null }
        if (hint != null) {
            Text(
                text = hint,
                color = TextMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                lineHeight = 16.sp
            )
        }
        
        // Big prominent button — FIRST, always visible
        Button(
            onClick = onBrowseFolder,
            colors = ButtonDefaults.buttonColors(
                containerColor = SaveStateRed
            ),
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .height(52.dp)
                .startFocus(key = problem)
                .focusRing(RoundedCornerShape(12.dp)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Select Save Folder",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        
        if (onScanProtected != null) {
            TextButton(
                onClick = onScanProtected,
                modifier = Modifier.focusRing(CircleShape),
                colors = ButtonDefaults.textButtonColors(contentColor = SaveStateRed)
            ) {
                Text("Scan Protected Folders")
            }
        }
        
        // Important warning — at the bottom, less prominent
        val warning = when {
            hasOwnFolder -> "If it is empty, open $name once and save in a game, then try again."
            emulator.protectedFolders.isNotEmpty() ->
                "If you have not chosen another folder in $name, its saves can be in a folder that " +
                    "Android does not let you pick. Protected Folders in Settings can open it " +
                    "(needs Shizuku, Shevery or root)."
            else -> null
        }
        if (warning != null) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = DarkSurfaceVariant,
                // It has the focus only to scroll here with the gamepad
                modifier = Modifier.padding(horizontal = 4.dp).focusRing(RoundedCornerShape(6.dp)).focusable()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "⚠️",
                        fontSize = 14.sp,
                        modifier = Modifier.padding(top = 1.dp)
                    )
                    Text(
                        text = warning,
                        color = TextSecondary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }
    }
}

/**
 * Shown when the scan of the protected folders finds no saves, or cannot be done: then
 * [problem] tells the reason and what to do. Also offers to pick a folder, for the users
 * who have chosen another one inside the emulator.
 */
@Composable
private fun ProtectedEmptyState(
    emulatorName: String,
    problem: String? = null,
    onRetryScan: () -> Unit = {},
    onBrowseFolder: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(modifier = Modifier.weight(1f, fill = false))

        Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = TextMuted
        )

        Text(
            text = if (problem != null) "Folder Not Opened" else "No Saves Found",
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = if (problem != null) {
                problem
            } else {
                "No save data was found in $emulatorName's protected folders.\n" +
                    "Make sure that a game has saved at least once. " +
                    "If you chose another folder inside $emulatorName, select it below."
            },
            color = TextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            lineHeight = 20.sp
        )

        if (problem != null) {
            OutlinedButton(
                onClick = onRetryScan,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                border = androidx.compose.foundation.BorderStroke(1.dp, SaveStateRed.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(52.dp)
                    .focusRing(RoundedCornerShape(12.dp)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "Try Again",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = onBrowseFolder,
            colors = ButtonDefaults.buttonColors(
                containerColor = SaveStateRed
            ),
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .height(52.dp)
                .startFocus(key = problem)
                .focusRing(RoundedCornerShape(12.dp)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Browse Save Folder",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.weight(1f, fill = false))
    }
}

/**
 * Individual game list item
 */
@Composable
private fun GameListItem(
    game: DetectedGame,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .focusRing(RoundedCornerShape(6.dp))
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(6.dp),
        color = DarkSurfaceVariant.copy(alpha = 0.7f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Game icon
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SaveStateRed.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Gamepad,
                    contentDescription = null,
                    tint = SaveStateRed,
                    modifier = Modifier.size(24.dp)
                )
            }
            
            // Game info
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = game.gameName,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Game ID (if different from name)
                    if (game.gameId != game.gameName) {
                        Text(
                            text = game.gameId,
                            color = TextMuted,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                    
                    // Last modified
                    if (game.lastModified > 0) {
                        val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                        Text(
                            text = dateFormat.format(Date(game.lastModified)),
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }
            
            // Selection dot
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(SaveStateRed.copy(alpha = 0.6f))
            )
        }
    }
}
