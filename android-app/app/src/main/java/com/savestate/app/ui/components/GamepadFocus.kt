package com.savestate.app.ui.components

import android.content.res.Configuration
import android.os.Build
import android.view.KeyEvent
import android.view.WindowManager
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import com.savestate.app.controller.ConfirmKey
import com.savestate.app.controller.GamepadManager
import com.savestate.app.controller.GamepadWindowCallback
import com.savestate.app.controller.KeyAnswer
import com.savestate.app.controller.KeyPlace
import com.savestate.app.ui.theme.LocalAppColors
import com.savestate.app.ui.theme.TextPrimary

val LocalGamepad = staticCompositionLocalOf<GamepadManager> { error("No gamepad") }

/** Draws a ring around a control while it has the focus. Put it before the control itself. */
@Composable
fun Modifier.focusRing(shape: Shape = RoundedCornerShape(4.dp), color: Color = TextPrimary): Modifier {
    var isFocused by remember { mutableStateOf(false) }
    return onFocusChanged { isFocused = it.isFocused }
        .drawWithContent {
            drawContent()
            if (isFocused) {
                inset(1.dp.toPx()) {
                    drawOutline(
                        shape.createOutline(size, layoutDirection, this), color, style = Stroke(2.dp.toPx())
                    )
                }
            }
        }
}

/**
 * Marks the control, or the group of controls, that gets the focus when the screen or the dialog
 * opens and the user has a gamepad. Without this the first press of A would do nothing.
 *
 * @param key when it changes the focus comes here again, for example when a list is loaded.
 */
@Composable
fun Modifier.startFocus(key: Any? = Unit): Modifier {
    val controllerMode by LocalGamepad.current.controllerMode.collectAsState()
    val inputMode = LocalInputModeManager.current
    val requester = remember { FocusRequester() }
    LaunchedEffect(controllerMode, key) {
        if (controllerMode) {
            withFrameNanos { } // The content must be on the screen first
            inputMode.takeFocus(requester)
        }
    }
    return focusRequester(requester).focusGroup()
}

/**
 * Moves the focus to a control. After a touch Android gives the focus to nothing until the next
 * press of the D-pad, so the touch mode is left first.
 *
 * @return false when the control is not on the screen.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun InputModeManager.takeFocus(requester: FocusRequester): Boolean {
    requestInputMode(InputMode.Keyboard)
    return runCatching { requester.requestFocus() }.isSuccess
}

/**
 * Keys of a text field for the gamepad: up and down leave it, A opens the keyboard again.
 * Without this the D-pad would only move the cursor.
 */
@Composable
fun Modifier.fieldKeys(): Modifier {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    return onPreviewKeyEvent { event ->
        val isDown = event.type == KeyEventType.KeyDown
        when (event.key) {
            Key.DirectionUp -> if (isDown) focusManager.moveFocus(FocusDirection.Up)
            Key.DirectionDown -> if (isDown) focusManager.moveFocus(FocusDirection.Down)
            Key.DirectionCenter -> if (isDown) keyboard?.show()
            else -> return@onPreviewKeyEvent false
        }
        true
    }
}

/** A [Dialog] that can be used with the gamepad: D-pad to move, A to confirm, B to go back. */
@Composable
fun GamepadDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit
) {
    Dialog(onDismissRequest, properties) {
        GamepadKeysOfDialog()
        content()
    }
}

/** Gives the keys of the dialog where it is called to the gamepad. */
@Composable
fun GamepadKeysOfDialog() {
    val gamepad = LocalGamepad.current
    val view = LocalView.current
    DisposableEffect(view, gamepad) {
        val window = (view.parent as? DialogWindowProvider)?.window
        val original = window?.callback
        if (original != null) {
            window.callback = GamepadWindowCallback(
                original, gamepad,
                place = { KeyPlace.SCREEN },
                goBack = { view.findViewTreeOnBackPressedDispatcherOwner()?.onBackPressedDispatcher?.onBackPressed() }
            )
        }
        onDispose { window?.callback = original }
    }
}

/** A [DropdownMenu] that can be used with the gamepad. A menu is a window without a callback. */
@Composable
fun GamepadMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val gamepad = LocalGamepad.current
    val border = Modifier.border(1.dp, LocalAppColors.current.line, RoundedCornerShape(4.dp))
    DropdownMenu(expanded, onDismissRequest, border.then(modifier)) {
        val view = LocalView.current
        val confirmKey = remember { ConfirmKey() }
        Column(
            modifier = Modifier.onPreviewKeyEvent { key ->
                val event: KeyEvent = key.nativeKeyEvent
                when (gamepad.onKeyEvent(event, KeyPlace.SCREEN)) {
                    KeyAnswer.PASS -> return@onPreviewKeyEvent false
                    KeyAnswer.DONE -> Unit
                    KeyAnswer.CONFIRM -> confirmKey.from(event)?.let(view::dispatchKeyEvent)
                    KeyAnswer.BACK -> onDismissRequest()
                }
                true
            },
            content = content
        )
    }
}

/** True on a handheld or a phone held sideways, where the height is little. */
@Composable
fun isShortScreen(): Boolean {
    val screen = LocalConfiguration.current
    return screen.orientation == Configuration.ORIENTATION_LANDSCAPE && screen.screenHeightDp < 520
}

/**
 * Height for a big dialog: a part of the space between the system bars, almost all of it when
 * it is little. Call it outside the dialog. A dialog measures itself on the whole screen, and
 * its bottom, where the buttons are, could end below the edge.
 *
 * @param usual part of the height on a screen that is not short.
 */
@Composable
fun dialogHeight(usual: Float): Dp {
    val density = LocalDensity.current
    val context = LocalContext.current
    val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val window = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        context.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds.height()
    } else {
        context.resources.displayMetrics.heightPixels
    }
    val free = window - bars.getTop(density) - bars.getBottom(density)
    return with(density) { free.toDp() } * if (isShortScreen()) 0.97f else usual
}
