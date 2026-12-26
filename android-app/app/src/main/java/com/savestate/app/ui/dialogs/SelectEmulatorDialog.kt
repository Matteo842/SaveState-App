package com.savestate.app.ui.dialogs

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.savestate.app.data.access.AccessRules
import com.savestate.app.data.model.EmulatorInfo
import com.savestate.app.ui.components.AppDialog
import com.savestate.app.ui.components.EmptyState
import com.savestate.app.ui.components.EmulatorIcon
import com.savestate.app.ui.components.LineIcons
import com.savestate.app.ui.components.dialogHeight
import com.savestate.app.ui.components.focusRing
import com.savestate.app.ui.components.listBox
import com.savestate.app.ui.components.listRow
import com.savestate.app.ui.components.startFocus
import com.savestate.app.ui.theme.*

/**
 * Dialog to select an emulator when creating a new profile
 * Shows list of detected installed emulators
 */
@Composable
fun SelectEmulatorDialog(
    installedEmulators: List<EmulatorInfo>,
    isLoading: Boolean = false,
    isProtectedAccessEnabled: Boolean = false,
    onEmulatorSelected: (EmulatorInfo) -> Unit,
    onDismiss: () -> Unit
) = AppDialog(
    title = "Select Emulator",
    onDismiss = onDismiss,
    height = dialogHeight(0.75f),
    fill = true
) {
    when {
        isLoading -> Loading("Looking for emulators...", Modifier.weight(1f))
        installedEmulators.isEmpty() -> EmptyState(
            title = "No emulators found",
            text = "Install a supported emulator, for example PPSSPP, RetroArch, Dolphin or DuckStation, " +
                "then come back here.",
            modifier = Modifier.weight(1f).padding(16.dp)
        )
        else -> LazyColumn(
            modifier = Modifier.weight(1f, fill = false).padding(12.dp).listBox().startFocus()
        ) {
            itemsIndexed(installedEmulators) { index, emulator ->
                EmulatorListItem(
                    emulator = emulator,
                    // An emulator is disabled only when its saves are in a protected folder
                    // AND the user has not turned protected folders on.
                    isDisabled = emulator.needsProtectedAccess && !isProtectedAccessEnabled,
                    isLast = index == installedEmulators.lastIndex,
                    onClick = { onEmulatorSelected(emulator) }
                )
            }
        }
    }
}

/** Something is being looked for: the dialog has nothing else to show. */
@Composable
internal fun Loading(text: String, modifier: Modifier = Modifier) = Column(
    modifier = modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
) {
    CircularProgressIndicator(color = SaveStateRed, strokeWidth = 3.dp, modifier = Modifier.size(40.dp))
    Text(text = text, color = TextSecondary, fontSize = 14.sp)
}

/**
 * Individual emulator list item
 */
@Composable
private fun EmulatorListItem(
    emulator: EmulatorInfo,
    isDisabled: Boolean,
    isLast: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .focusRing()
            .listRow(isSelected = false, isLast = isLast)
            // The gamepad must reach also a disabled one, to scroll the list and read why
            .then(if (isDisabled) Modifier.focusable() else Modifier.clickable(onClick = onClick))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        InstalledIcon(emulator.icon, emulator.displayName, Modifier.alpha(if (isDisabled) 0.45f else 1f))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = emulator.displayName,
                color = if (isDisabled) colors.textMuted else colors.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                // The package tells two installed versions of the same emulator apart
                text = if (isDisabled) "Turn on Protected Folders in Settings" else emulator.packageName,
                color = if (isDisabled) colors.statusWarning else colors.textMuted,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = if (isDisabled) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (emulator.needsProtectedAccess) {
            Row(
                modifier = Modifier
                    .background(colors.background, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    LineIcons.Lock, contentDescription = null, tint = colors.starGold,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (emulator.protectedFolders.all { AccessRules.needsRoot(it) }) "Root" else "Protected",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
            }
        }
    }
}

/** The icon of the installed app. */
@Composable
private fun InstalledIcon(icon: Drawable?, name: String, modifier: Modifier = Modifier) {
    val size = 40.dp
    if (icon == null) {
        EmulatorIcon(name, size, modifier)
        return
    }
    val pixels = with(LocalDensity.current) { size.roundToPx() }
    Image(
        bitmap = remember(icon, pixels) { icon.toBitmap(pixels, pixels).asImageBitmap() },
        contentDescription = null,
        modifier = modifier.size(size).clip(RoundedCornerShape(9.dp))
    )
}
