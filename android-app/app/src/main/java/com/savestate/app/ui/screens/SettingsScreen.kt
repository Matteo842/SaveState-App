package com.savestate.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savestate.app.data.BackupDirectoryInfo
import com.savestate.app.data.access.ServiceState
import com.savestate.app.data.access.ServiceStatus
import com.savestate.app.ui.components.AppButton
import com.savestate.app.ui.components.AppScreen
import com.savestate.app.ui.components.BackBar
import com.savestate.app.ui.components.BoxShape
import com.savestate.app.ui.components.GroupBox
import com.savestate.app.ui.components.LineIcons
import com.savestate.app.ui.components.focusRing
import com.savestate.app.ui.components.startFocus
import com.savestate.app.ui.theme.*
import com.savestate.app.ui.tutorial.tutorialTarget

/** The settings. Each change is saved at once. */
@Composable
fun SettingsScreen(
    currentBackupPath: String,
    backupInfo: BackupDirectoryInfo?,
    maxBackupsPerProfile: Int,
    onMaxBackupsChange: (Int) -> Unit,
    maxSourceSizeMB: Int,
    onMaxSourceSizeChange: (Int) -> Unit,
    compressionLevel: Int,
    onCompressionLevelChange: (Int) -> Unit,
    isProtectedAccessEnabled: Boolean = false,
    accessServiceStatus: ServiceStatus? = null,
    onProtectedAccessChange: (Boolean) -> Unit = {},
    onOpenAccessApp: () -> Unit = {},
    theme: AppTheme,
    onThemeChange: (AppTheme) -> Unit,
    onBackClick: () -> Unit,
    onBrowseBackupPath: () -> Unit,
    onResetToDefault: () -> Unit,
    appVersion: String,
    modifier: Modifier = Modifier
) = AppScreen(
    modifier = modifier,
    topBar = {
        BackBar(
            title = "Settings",
            onBack = onBackClick,
            backModifier = Modifier.tutorialTarget("settings_back")
        )
    }
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BackupFolderBox(currentBackupPath, backupInfo, onBrowseBackupPath, onResetToDefault)
        ProtectedFoldersBox(
            isProtectedAccessEnabled, accessServiceStatus, onProtectedAccessChange, onOpenAccessApp
        )
        BackupsBox(
            maxBackupsPerProfile, onMaxBackupsChange,
            maxSourceSizeMB, onMaxSourceSizeChange,
            compressionLevel, onCompressionLevelChange
        )
        GroupBox(title = "Theme") {
            Row(
                modifier = Modifier.selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppTheme.entries.forEach {
                    ThemeCard(it, isSelected = it == theme, onClick = { onThemeChange(it) }, Modifier.weight(1f))
                }
            }
        }
        CommunityBox()
        PrivacyBox()
        Text(
            text = "SaveState $appVersion",
            color = TextMuted,
            fontSize = 13.sp,
            modifier = Modifier.padding(vertical = 4.dp)
        )
    }
}

@Composable
private fun BackupFolderBox(
    path: String,
    info: BackupDirectoryInfo?,
    onBrowse: () -> Unit,
    onReset: () -> Unit
) = GroupBox(title = "Backup Folder") {
    val colors = LocalAppColors.current
    Text(
        text = path,
        color = colors.textPrimary,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.field, BoxShape)
            .border(1.dp, colors.line, BoxShape)
            .padding(horizontal = 12.dp, vertical = 11.dp)
    )
    if (info?.exists == true) Text(
        text = (if (info.fileCount == 1) "1 file" else "${info.fileCount} files") + " · ${info.formattedSize}",
        color = colors.textMuted,
        fontSize = 13.sp,
        modifier = Modifier.padding(start = 2.dp, top = 6.dp)
    )
    Row(modifier = Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppButton(
            text = "Browse...",
            icon = LineIcons.Folder,
            onClick = onBrowse,
            modifier = Modifier.weight(1f).startFocus().tutorialTarget("browse_btn")
        )
        AppButton(
            text = "Use Default",
            icon = LineIcons.Refresh,
            onClick = onReset,
            modifier = Modifier.weight(1f)
        )
    }
}

/** Shizuku, Shevery or root. */
@Composable
private fun ProtectedFoldersBox(
    isEnabled: Boolean,
    status: ServiceStatus?,
    onChange: (Boolean) -> Unit,
    onOpenApp: () -> Unit
) = GroupBox(title = "Protected Folders") {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth().tutorialTarget("root_switch"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(start = 2.dp)) {
            Text(text = "Open Android/data folders", color = colors.textPrimary, fontSize = 15.sp)
            Text(
                text = "For Dolphin, DuckStation, PPSSPP and others. Needs Shizuku, Shevery or a rooted device.",
                color = colors.textMuted,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = isEnabled,
            onCheckedChange = onChange,
            modifier = Modifier
                .focusRing(CircleShape)
                .semantics { contentDescription = "Open Android/data folders" },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.switchOn,
                checkedBorderColor = colors.switchOn,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = colors.switchOff,
                uncheckedBorderColor = colors.switchOff
            )
        )
    }
    if (status != null) AccessServiceInfo(status, onOpenApp)
}

/** State of the installed Shizuku-type app, and what to do when it cannot be used. */
@Composable
private fun AccessServiceInfo(status: ServiceStatus, onOpenApp: () -> Unit) {
    val name = status.name
    val isReady = status.state == ServiceState.READY
    val text = when (status.state) {
        ServiceState.READY -> "$name is running and allowed" + if (status.isRoot) " (as root)." else "."
        ServiceState.NOT_ALLOWED -> "$name is running. Turn this on and accept its request."
        ServiceState.NOT_RUNNING ->
            "$name is installed but not running. Open it and start its service. " +
                "It normally has to be started again after each restart of the phone. " +
                "A rooted device does not need it."
        ServiceState.TOO_OLD -> "This version of $name is too old. Update it."
        ServiceState.NOT_INSTALLED ->
            "Shizuku or Shevery not found. Without root, install one of them and start its service."
    }
    val color = if (isReady) StatusSuccess else LocalAppColors.current.statusWarning
    Row(modifier = Modifier.padding(start = 2.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            imageVector = if (isReady) LineIcons.Ok else LineIcons.Warning,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp)
        )
        Text(text = text, color = TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
    }
    if (status.state == ServiceState.NOT_RUNNING || status.state == ServiceState.TOO_OLD) {
        AppButton(
            text = "Open $name",
            onClick = onOpenApp,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
        )
    }
}

@Composable
private fun BackupsBox(
    maxBackups: Int,
    onMaxBackupsChange: (Int) -> Unit,
    maxSizeMB: Int,
    onMaxSizeChange: (Int) -> Unit,
    compression: Int,
    onCompressionChange: (Int) -> Unit
) = GroupBox(title = "Backups") {
    Stepper(
        label = "Backups to keep",
        hint = "For each profile. The oldest are deleted.",
        value = if (maxBackups < 0) "Unlimited" else "$maxBackups",
        onLess = { onMaxBackupsChange(maxBackups - 1) }.takeIf { maxBackups > 1 },
        onMore = { onMaxBackupsChange(maxBackups + 1) }.takeIf { maxBackups < 99 }
    )
    Spacer(modifier = Modifier.height(12.dp))
    Stepper(
        label = "Largest save",
        hint = "Bigger ones are not backed up.",
        value = if (maxSizeMB <= 0) "Unlimited" else "$maxSizeMB MB",
        onLess = {
            val step = if (maxSizeMB > 1000) 500 else if (maxSizeMB > 100) 100 else 50
            onMaxSizeChange((maxSizeMB - step).coerceAtLeast(50))
        }.takeIf { maxSizeMB > 50 },
        onMore = {
            val step = if (maxSizeMB >= 1000) 500 else if (maxSizeMB >= 100) 100 else 50
            onMaxSizeChange((maxSizeMB + step).coerceAtMost(5000))
        }.takeIf { maxSizeMB < 5000 }
    )
    Text(
        text = "Compression",
        color = TextPrimary,
        fontSize = 15.sp,
        modifier = Modifier.padding(start = 2.dp, top = 14.dp, bottom = 6.dp)
    )
    Row(
        modifier = Modifier.selectableGroup().tutorialTarget("compression_group"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Choice("Standard", "Recommended", compression == 6, { onCompressionChange(6) }, Modifier.weight(1f))
        Choice("Maximum", "Slower", compression == 9, { onCompressionChange(9) }, Modifier.weight(1f))
        Choice("None", "Faster", compression == 0, { onCompressionChange(0) }, Modifier.weight(1f))
    }
}

/** A number with the buttons to change it. A null action turns its button off. */
@Composable
private fun Stepper(
    label: String,
    hint: String,
    value: String,
    onLess: (() -> Unit)?,
    onMore: (() -> Unit)?
) = Row(verticalAlignment = Alignment.CenterVertically) {
    Column(modifier = Modifier.weight(1f).padding(start = 2.dp, end = 8.dp)) {
        Text(text = label, color = TextPrimary, fontSize = 15.sp)
        Text(text = hint, color = TextMuted, fontSize = 13.sp, lineHeight = 17.sp)
    }

    @Composable
    fun Step(sign: String, description: String, onClick: (() -> Unit)?) = AppButton(
        text = sign,
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        modifier = Modifier.width(44.dp).semantics { contentDescription = "$label: $description" }
    )
    Step("−", "less", onLess)
    Text(
        text = value,
        color = TextPrimary,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.widthIn(min = 76.dp).padding(horizontal = 4.dp)
    )
    Step("+", "more", onMore)
}

/** The box of one of a few choices: the accent color is on the chosen one. */
@Composable
private fun Modifier.choiceBox(isSelected: Boolean, onClick: () -> Unit): Modifier {
    val colors = LocalAppColors.current
    return focusRing(BoxShape)
        .clip(BoxShape)
        .background(if (isSelected) colors.accentSoft else Color.Transparent)
        .border(if (isSelected) 1.5.dp else 1.dp, if (isSelected) colors.accent else colors.line, BoxShape)
        .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
}

@Composable
private fun Choice(
    label: String,
    hint: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) = Column(
    modifier = modifier.choiceBox(isSelected, onClick).padding(horizontal = 4.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally
) {
    Text(
        text = label,
        color = TextPrimary,
        fontSize = 14.sp,
        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
    )
    Text(text = hint, color = TextMuted, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1)
}

/** A theme with a small drawing of the main screen in its colors, as in the settings of the desktop. */
@Composable
private fun ThemeCard(theme: AppTheme, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) =
    Column(
        modifier = modifier.choiceBox(isSelected, onClick).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val colors = theme.colors
        val small = RoundedCornerShape(2.dp)

        @Composable
        fun Bar(color: Color, modifier: Modifier) = Box(modifier = modifier.height(3.dp).background(color, small))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(colors.background)
                .border(1.dp, colors.line, RoundedCornerShape(4.dp))
        ) {
            Box(modifier = Modifier.fillMaxWidth().background(colors.titleBar).padding(5.dp)) {
                Bar(colors.textPrimary, Modifier.fillMaxWidth(0.45f))
            }
            Column(
                modifier = Modifier
                    .padding(5.dp)
                    .clip(small)
                    .background(colors.field)
                    .border(0.5.dp, colors.line, small)
            ) {
                listOf(0.7f, 0.5f, 0.6f).forEachIndexed { index, width ->
                    val isRowSelected = index == 1
                    Column(modifier = Modifier.background(if (isRowSelected) colors.rowSelected else Color.Transparent)) {
                        Row(modifier = Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Bar(colors.starGold, Modifier.width(3.dp))
                            Bar(colors.textPrimary, Modifier.fillMaxWidth(width))
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (isRowSelected) 1.5.dp else 0.5.dp)
                                .background(if (isRowSelected) colors.accent else colors.rowLine)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.padding(start = 5.dp, end = 5.dp, bottom = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                listOf(colors.backupText, colors.restoreText, colors.manageText).forEach { color ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(colors.action, small)
                            .border(0.5.dp, colors.actionBorder, small)
                            .padding(4.dp)
                    ) { Bar(color, Modifier.fillMaxWidth()) }
                }
            }
        }
        Text(
            text = theme.displayName,
            color = TextPrimary,
            fontSize = 14.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
        )
    }

@Composable
private fun CommunityBox() = GroupBox(title = "Community") {
    val context = LocalContext.current
    AppButton(
        text = "Join the Discord Server",
        icon = LineIcons.Chat,
        onClick = { openLink(context, "https://discord.gg/6d7Qv4hAky") },
        modifier = Modifier.fillMaxWidth()
    )
    Text(
        text = "Get help, share feedback, and chat with other users.",
        color = TextMuted,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        modifier = Modifier.padding(start = 2.dp, top = 8.dp)
    )
}

/** Google Play wants the link to the privacy policy in the app too, not only in the store. */
@Composable
private fun PrivacyBox() = GroupBox(title = "Privacy and Terms") {
    val context = LocalContext.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppButton(
            text = "Privacy Policy",
            onClick = { openLink(context, "https://matteo842.dev/SaveState/docs/android-privacy.html") },
            modifier = Modifier.weight(1f)
        )
        AppButton(
            text = "Terms",
            onClick = { openLink(context, "https://matteo842.dev/SaveState/docs/android-terms.html") },
            modifier = Modifier.weight(1f)
        )
    }
}

private fun openLink(context: Context, address: String) {
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(address)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: Exception) {
        // No app can open the link: nothing to do.
    }
}
