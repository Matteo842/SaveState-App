package com.savestate.app.ui.dialogs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savestate.app.ui.components.AppButton
import com.savestate.app.ui.components.ButtonKind
import com.savestate.app.ui.components.GamepadKeysOfDialog
import com.savestate.app.ui.components.startFocus
import com.savestate.app.ui.theme.LocalAppColors
import kotlinx.coroutines.launch

/**
 * A message with one or two buttons, for touch and gamepad. A long text can be scrolled, also
 * with the D-pad: the buttons are in one row, so up and down are free.
 *
 * @param dismissText null when there is nothing to choose. When there is a choice, the gamepad
 *   starts on this button: these dialogs ask before something that cannot be undone.
 * @param confirmKind the look of the button that confirms: red when something is lost
 */
@Composable
fun MessageDialog(
    title: @Composable () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissText: String? = null,
    confirmKind: ButtonKind = ButtonKind.NORMAL,
    text: @Composable () -> Unit
) {
    val colors = LocalAppColors.current
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    @Composable
    fun DialogButton(label: String, kind: ButtonKind, isStart: Boolean, onClick: () -> Unit) {
        AppButton(
            text = label,
            kind = kind,
            onClick = onClick,
            modifier = (if (isStart) Modifier.startFocus() else Modifier)
                .widthIn(min = 96.dp)
                .onPreviewKeyEvent { event ->
                    val distance = when (event.key) {
                        Key.DirectionUp -> -SCROLL_STEP
                        Key.DirectionDown -> SCROLL_STEP
                        else -> return@onPreviewKeyEvent false
                    }
                    if (event.type == KeyEventType.KeyDown) scope.launch { scroll.animateScrollBy(distance) }
                    true
                }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textPrimary,
        shape = RoundedCornerShape(10.dp),
        tonalElevation = 0.dp,
        modifier = Modifier.border(1.dp, colors.line, RoundedCornerShape(10.dp)),
        title = {
            GamepadKeysOfDialog()
            ProvideTextStyle(TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold)) { title() }
        },
        text = {
            ProvideTextStyle(TextStyle(fontSize = 15.sp, lineHeight = 21.sp)) {
                Column(modifier = Modifier.verticalScroll(scroll)) { text() }
            }
        },
        confirmButton = { DialogButton(confirmText, confirmKind, isStart = dismissText == null, onConfirm) },
        dismissButton = dismissText?.let {
            { DialogButton(it, ButtonKind.NORMAL, isStart = true, onDismiss) }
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
    title = { Text(text = title) },
    confirmText = confirmText,
    onConfirm = onConfirm,
    onDismiss = onDismiss,
    dismissText = dismissText,
    confirmKind = ButtonKind.DANGER
) {
    Text(text = message)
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
