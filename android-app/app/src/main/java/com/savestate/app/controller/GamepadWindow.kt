package com.savestate.app.controller

import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.Menu
import android.view.MotionEvent
import android.view.Window

/**
 * Gives the keys of a window to the gamepad first. The main window and each dialog need their
 * own: a dialog is a separate window, and its keys never reach the activity.
 */
class GamepadWindowCallback(
    private val original: Window.Callback,
    private val gamepad: GamepadManager,
    private val place: () -> KeyPlace,
    private val goBack: () -> Unit
) : Window.Callback by original {

    private val confirmKey = ConfirmKey()

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        when (gamepad.onKeyEvent(event, place())) {
            KeyAnswer.PASS -> return original.dispatchKeyEvent(event)
            KeyAnswer.DONE -> Unit
            KeyAnswer.CONFIRM -> confirmKey.from(event)?.let(original::dispatchKeyEvent)
            KeyAnswer.BACK -> goBack()
        }
        return true
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        gamepad.onTouch()
        return original.dispatchTouchEvent(event)
    }

    // Kotlin does not pass on the methods that have a default body in Java.
    override fun onProvideKeyboardShortcuts(
        data: MutableList<KeyboardShortcutGroup>?, menu: Menu?, deviceId: Int
    ) = original.onProvideKeyboardShortcuts(data, menu, deviceId)

    override fun onPointerCaptureChanged(hasCapture: Boolean) = original.onPointerCaptureChanged(hasCapture)
}

/** Turns the A button into the key that presses the focused control. */
class ConfirmKey {

    private var isDown = false

    /** @return null when there is nothing to press: a held button, or one pressed in another window. */
    fun from(event: KeyEvent): KeyEvent? {
        val wasDown = isDown
        isDown = event.action == KeyEvent.ACTION_DOWN
        if (isDown == wasDown || event.isCanceled || event.repeatCount > 0) return null
        return KeyEvent(
            event.downTime, event.eventTime, event.action, KeyEvent.KEYCODE_DPAD_CENTER, 0, 0,
            event.deviceId, 0, event.flags, event.source
        )
    }
}
