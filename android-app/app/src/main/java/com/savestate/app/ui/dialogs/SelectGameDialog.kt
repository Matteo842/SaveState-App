package com.savestate.app.ui.dialogs

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savestate.app.data.model.DetectedGame
import com.savestate.app.data.model.EmulatorInfo
import com.savestate.app.ui.components.AppButton
import com.savestate.app.ui.components.AppDialog
import com.savestate.app.ui.components.BoxShape
import com.savestate.app.ui.components.ButtonKind
import com.savestate.app.ui.components.LineIcons
import com.savestate.app.ui.components.dialogHeight
import com.savestate.app.ui.components.focusRing
import com.savestate.app.ui.components.isShortScreen
import com.savestate.app.ui.components.listBox
import com.savestate.app.ui.components.listRow
import com.savestate.app.ui.components.startFocus
import com.savestate.app.ui.main.GameScan
import com.savestate.app.ui.theme.*
import java.text.DateFormat
import java.util.Date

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
) = AppDialog(
    title = "Select Game",
    subtitle = emulator.displayName,
    onDismiss = onDismiss,
    height = dialogHeight(0.8f),
    fill = true
) {
    // Content: it takes the space that the header and the buttons leave
    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        when {
            scan.isRunning -> Loading(
                if (scan.isProtected) "Scanning protected folders..." else "Scanning folder...",
                Modifier.fillMaxHeight()
            )
            scan.games.isNotEmpty() -> GameList(scan.games, onGameSelected)
            // Protected scan without games: it failed or found nothing. Offer the manual SAF
            // fallback: many emulators let the user choose another folder.
            scan.isProtected -> ProtectedEmptyState(
                emulatorName = emulator.displayName,
                problem = scan.problem,
                onRetryScan = { onScanProtected?.invoke() },
                onBrowseFolder = onBrowseFolder
            )
            // Normal mode: ask user to select folder
            else -> SelectFolderPrompt(
                emulator = emulator,
                problem = scan.problem,
                onScanProtected = onScanProtected,
                onBrowseFolder = onBrowseFolder
            )
        }
    }

    // The games of a picked folder are shown without asking the next time: this is then the only
    // way to the protected folders.
    val scanProtectedToo = onScanProtected.takeIf { !scan.isProtected && !scan.isRunning && scan.games.isNotEmpty() }
    if (scanProtectedToo != null && !isShortScreen()) {
        ScanProtectedButton(
            onClick = scanProtectedToo,
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp)
        )
    }

    // Bottom buttons
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = if (isShortScreen()) 6.dp else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
    ) {
        // The user may have saves in a custom folder too
        if (!scan.isRunning && scan.games.isNotEmpty()) {
            AppButton(
                text = "Other Folder...",
                icon = LineIcons.Folder,
                onClick = onBrowseFolder,
                modifier = Modifier.weight(1f)
            )
        }
        // A short screen is wide: there is room for it here
        if (scanProtectedToo != null && isShortScreen()) {
            ScanProtectedButton(onClick = scanProtectedToo, modifier = Modifier.weight(1f))
        }
        AppButton(text = "Cancel", onClick = onDismiss, modifier = Modifier.widthIn(min = 110.dp))
    }
}

@Composable
private fun ScanProtectedButton(onClick: () -> Unit, modifier: Modifier) =
    AppButton(text = "Scan Protected Folders", icon = LineIcons.Lock, onClick = onClick, modifier = modifier)

@Composable
private fun GameList(games: List<DetectedGame>, onGameSelected: (DetectedGame) -> Unit) {
    val sorted = remember(games) { games.sortedBy { it.gameName } }
    Column {
        Text(
            text = if (games.size == 1) "1 game found. Tap it to add it." else "${games.size} games found. Tap one to add it.",
            color = TextSecondary,
            fontSize = 14.sp,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)
        )
        LazyColumn(modifier = Modifier.padding(horizontal = 12.dp).listBox().startFocus(key = games)) {
            itemsIndexed(sorted) { index, game ->
                GameListItem(game, isLast = index == sorted.lastIndex, onClick = { onGameSelected(game) })
            }
        }
    }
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
            imageVector = LineIcons.Folder,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = TextSecondary
        )
        
        // Title
        Text(
            text = "Select Save Folder",
            color = TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        
        if (problem != null) {
            Text(
                text = problem,
                color = StatusError,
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
            color = StatusSuccess,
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
                color = TextSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp
            )
        }
        
        // Before the warning, so that it is always visible
        AppButton(
            text = "Select Save Folder",
            icon = LineIcons.Folder,
            kind = ButtonKind.SAVE,
            onClick = onBrowseFolder,
            height = 48.dp,
            modifier = Modifier.fillMaxWidth().startFocus(key = problem)
        )
        
        if (onScanProtected != null) {
            AppButton(
                text = "Scan Protected Folders",
                icon = LineIcons.Lock,
                onClick = onScanProtected,
                height = 48.dp,
                modifier = Modifier.fillMaxWidth()
            )
        }
        
        val warning = when {
            hasOwnFolder -> "If it is empty, open $name once and save in a game, then try again."
            emulator.protectedFolders.isNotEmpty() ->
                "If you have not chosen another folder in $name, its saves can be in a folder that " +
                    "Android does not let you pick. Protected Folders in Settings can open it " +
                    "(needs Shizuku, Shevery or root)."
            else -> null
        }
        if (warning != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, LocalAppColors.current.line, BoxShape)
                    // It has the focus only to scroll here with the gamepad
                    .focusRing(BoxShape)
                    .focusable()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = LineIcons.Warning,
                    contentDescription = null,
                    tint = LocalAppColors.current.statusWarning,
                    modifier = Modifier.size(20.dp)
                )
                Text(text = warning, color = TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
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
            imageVector = LineIcons.Lock,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = TextSecondary
        )

        Text(
            text = if (problem != null) "Folder Not Opened" else "No Saves Found",
            color = TextPrimary,
            fontSize = 18.sp,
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
            AppButton(
                text = "Try Again",
                icon = LineIcons.Refresh,
                onClick = onRetryScan,
                height = 48.dp,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        AppButton(
            text = "Browse Save Folder",
            icon = LineIcons.Folder,
            kind = ButtonKind.SAVE,
            onClick = onBrowseFolder,
            height = 48.dp,
            modifier = Modifier.fillMaxWidth().startFocus(key = problem)
        )

        Spacer(modifier = Modifier.weight(1f, fill = false))
    }
}

/**
 * Individual game list item
 */
@Composable
private fun GameListItem(game: DetectedGame, isLast: Boolean, onClick: () -> Unit) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .focusRing()
        .listRow(isSelected = false, isLast = isLast)
        .clickable(onClick = onClick)
        .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Column(modifier = Modifier.weight(1f)) {
        // The whole name: two saves of the same game differ only at its end
        Text(text = game.gameName, color = TextPrimary, fontSize = 15.sp, lineHeight = 19.sp)
        val details = listOfNotNull(
            game.gameId.takeIf { it != game.gameName },
            game.lastModified.takeIf { it > 0 }
                ?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) }
        )
        if (details.isNotEmpty()) Text(
            text = details.joinToString(" · "),
            color = TextMuted,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
    Icon(LineIcons.Add, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
}
