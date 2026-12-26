package com.savestate.app.ui.dialogs

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savestate.app.data.model.GameProfile
import com.savestate.app.ui.theme.SaveStateRed
import com.savestate.app.ui.theme.TextMuted
import com.savestate.app.ui.theme.TextPrimary
import com.savestate.app.ui.theme.TextSecondary

/** Something that did not work, with what the user can do about it. */
data class Problem(val title: String, val message: String)

/**
 * Shows a [problem] until the user closes it. A toast is not enough here: from Android 12
 * it shows only two lines, and the advice at the end of the message would be cut.
 */
@Composable
fun ProblemDialog(problem: Problem, onDismiss: () -> Unit) = MessageDialog(
    title = { WarningTitle(problem.title) },
    confirmText = "OK",
    onConfirm = onDismiss,
    onDismiss = onDismiss
) {
    Text(text = problem.message, color = TextPrimary, fontSize = 14.sp)
}

/** @param profile the profile of the backup, null when it was deleted in the meantime */
@Composable
fun BackupFailedDialog(profile: GameProfile?, message: String, onDismiss: () -> Unit) = MessageDialog(
    title = { WarningTitle("Backup Failed") },
    confirmText = "OK",
    onConfirm = onDismiss,
    onDismiss = onDismiss
) {
    Text(text = "Profile: ${profile?.name ?: "Unknown"}", color = TextSecondary, fontSize = 13.sp)
    Spacer(modifier = Modifier.height(12.dp))
    Text(text = message, color = TextPrimary, fontSize = 14.sp)
    // Protected folders are not picked by hand: this advice is not for them.
    if (profile?.requiresRoot != true) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "The source save folder may have been moved, deleted, or permissions were revoked. Try re-selecting the emulator folder and re-adding the profile.",
            color = TextMuted,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun WarningTitle(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = SaveStateRed,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = text, fontWeight = FontWeight.Bold)
    }
}
