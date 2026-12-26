package com.savestate.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savestate.app.data.access.AccessRules
import com.savestate.app.data.model.GameProfile
import com.savestate.app.ui.theme.*

/** The selected profile, next to the list in landscape. */
@Composable
fun ProfileDetailPanel(
    profile: GameProfile?,
    /** See [rememberNow] */
    now: Long,
    onEditProfile: (String) -> Unit,
    modifier: Modifier = Modifier,
    editFocus: FocusRequester = remember { FocusRequester() }
) = GroupBox(title = "Details", modifier = modifier, fill = true) {
    if (profile == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Select a profile to see its details",
                color = TextMuted,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
        }
        return@GroupBox
    }
    Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmulatorIcon(profile.emulator, 40.dp)
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    text = profile.name,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Text(text = profile.emulator, color = TextSecondary, fontSize = 13.sp)
            }
        }
        Detail(
            label = "Backups",
            value = listOfNotNull(countText(profile.backupCount), profile.lastBackupAge(now)).joinToString(" · ")
        )
        Detail(label = "Save folder", value = readablePath(profile.savePath))
        profile.gameFilePrefix?.takeIf { it.isNotBlank() }?.let { Detail(label = "Files that start with", value = it) }
        if (profile.requiresRoot) Detail(
            label = "Protected folder",
            value = if (AccessRules.needsRoot(profile.savePath)) "Needs root" else "Needs Shizuku, Shevery or root"
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
    AppButton(
        text = "Edit Profile",
        icon = LineIcons.Edit,
        onClick = { onEditProfile(profile.id) },
        height = 36.dp,
        modifier = Modifier.fillMaxWidth().focusRequester(editFocus)
    )
}

/** A name in small letters with its value under it. */
@Composable
fun Detail(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(text = label, color = TextMuted, fontSize = 12.sp, lineHeight = 16.sp)
        Text(text = value, color = TextPrimary, fontSize = 14.sp, lineHeight = 19.sp)
    }
}
