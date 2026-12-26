package com.savestate.app.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savestate.app.data.BackupInfo
import com.savestate.app.ui.components.EmptyState
import com.savestate.app.ui.components.GamepadBadge
import com.savestate.app.ui.components.ageText
import com.savestate.app.ui.components.dateTimeText
import com.savestate.app.ui.theme.TextMuted
import com.savestate.app.ui.theme.TextPrimary
import com.savestate.app.ui.theme.TextSecondary

/**
 * One backup in the lists of Restore and Manage: when it was made, how old and how big it is.
 * The newest is in bold. The name of the file is not here: it only repeats the profile.
 */
@Composable
internal fun BackupText(backup: BackupInfo, isNewest: Boolean, now: Long, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = dateTimeText(backup.createdAt),
            color = TextPrimary,
            fontSize = 15.sp,
            fontWeight = if (isNewest) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            text = listOfNotNull(
                "Latest".takeIf { isNewest }, ageText(backup.createdAt, now), backup.formattedSize
            ).joinToString(" · ").replaceFirstChar(Char::uppercase),
            color = TextMuted,
            fontSize = 13.sp
        )
    }
}

@Composable
internal fun NoBackups() = EmptyState(
    title = "No backups yet",
    text = "Make the first one with the Backup button.",
    modifier = Modifier.padding(16.dp)
)

/** What the buttons of the gamepad do in the open dialog, as pairs of button and action. */
@Composable
internal fun GamepadHints(vararg hints: Pair<String, String>, modifier: Modifier = Modifier) = Row(
    modifier = modifier.fillMaxWidth().padding(vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically
) {
    hints.forEach { (button, action) ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GamepadBadge(label = button, size = 22.dp)
            Text(text = action, color = TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}
