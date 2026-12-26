package com.savestate.app.ui.dialogs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.savestate.app.ui.components.GamepadKeysOfDialog
import com.savestate.app.ui.components.focusRing
import com.savestate.app.ui.components.startFocus
import com.savestate.app.ui.theme.DarkSurface
import com.savestate.app.ui.theme.SaveStateRed
import com.savestate.app.ui.theme.TextPrimary
import com.savestate.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/** The colors of a [MessageDialog]. */
class MessageColors(
    val container: Color,
    val title: Color,
    val text: Color,
    val confirm: Color,
    val dismiss: Color,
    val ring: Color
)

/**
 * A message with one or two buttons, for touch and gamepad. A long text can be scrolled, also
 * with the D-pad: the buttons are in one row, so up and down are free.
 *
 * @param dismissText null when there is nothing to choose. When there is a choice, the gamepad
 *   starts on this button: these dialogs ask before something that cannot be undone.
 */
@Composable
fun MessageDialog(
    title: @Composable () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissText: String? = null,
    colors: MessageColors = MessageColors(
        DarkSurface, SaveStateRed, TextPrimary, SaveStateRed, TextSecondary, TextPrimary
    ),
    text: @Composable () -> Unit
) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    @Composable
    fun DialogButton(label: String, color: Color, isStart: Boolean, onClick: () -> Unit) {
        TextButton(
            onClick = onClick,
            colors = ButtonDefaults.textButtonColors(contentColor = color),
            modifier = (if (isStart) Modifier.startFocus() else Modifier)
                .focusRing(CircleShape, colors.ring)
                .onPreviewKeyEvent { event ->
                    val distance = when (event.key) {
                        Key.DirectionUp -> -SCROLL_STEP
                        Key.DirectionDown -> SCROLL_STEP
                        else -> return@onPreviewKeyEvent false
                    }
                    if (event.type == KeyEventType.KeyDown) scope.launch { scroll.animateScrollBy(distance) }
                    true
                }
        ) {
            Text(label)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.container,
        titleContentColor = colors.title,
        textContentColor = colors.text,
        title = {
            GamepadKeysOfDialog()
            title()
        },
        text = { Column(modifier = Modifier.verticalScroll(scroll)) { text() } },
        confirmButton = { DialogButton(confirmText, colors.confirm, isStart = dismissText == null, onConfirm) },
        dismissButton = dismissText?.let {
            { DialogButton(it, colors.dismiss, isStart = true, onDismiss) }
        }
    )
}

/** Asks before something that cannot be undone. */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissText: String = "Cancel"
) = MessageDialog(
    title = { Text(text = title, fontWeight = FontWeight.Bold) },
    confirmText = confirmText,
    onConfirm = onConfirm,
    onDismiss = onDismiss,
    dismissText = dismissText
) {
    Text(text = message, color = TextSecondary, fontSize = 14.sp)
}

private const val SCROLL_STEP = 150f

/**
 * For a screen with changes that are not saved: the back gesture, the arrow and the B button
 * ask before losing them.
 *
 * @return what the arrow of the screen has to do.
 */
@Composable
fun askBeforeLosingChanges(hasChanges: Boolean, onClose: () -> Unit): () -> Unit {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    val goBack = { if (hasChanges) isAsking = true else onClose() }
    BackHandler(enabled = hasChanges, onBack = goBack)
    if (isAsking) {
        ConfirmDialog(
            title = "Discard Changes?",
            message = "Your changes are not saved.",
            confirmText = "Discard",
            onConfirm = onClose,
            onDismiss = { isAsking = false },
            dismissText = "Keep Editing"
        )
    }
    return goBack
}
