package com.savestate.app.controller

import android.view.KeyEvent

enum class GamepadAction {
    BACKUP, RESTORE, MANAGE_BACKUPS, DELETE,
    NEW_PROFILE, SETTINGS, NAV_UP, NAV_DOWN, PAGE_UP, PAGE_DOWN, NONE
}

/** What a key finds in the window that receives it. */
enum class KeyPlace {
    /** The profile list, with nothing above it. */
    LIST,

    /** The main screen, with the focus on one of its buttons. */
    CONTROLS,

    /** Another screen or a dialog, where the D-pad moves the focus. */
    SCREEN,

    /** Behind a dialog that is just opening: no key may do anything here. */
    COVERED
}

/** What the window has to do with a key. */
enum class KeyAnswer {
    /** Handle it as usual. */
    PASS,

    /** Nothing more to do. */
    DONE,

    /** Press the control that has the focus. */
    CONFIRM,

    /** The same as the back gesture. */
    BACK
}

/** Where the focus of the main screen has to go. */
enum class FocusMove { LEFT_OF_LIST, RIGHT_OF_LIST, TO_LIST }

/**
 * Decides what each key of the gamepad does. The buttons have the actions chosen by the user
 * only on the main screen: everywhere else A confirms, B goes back and the others do nothing.
 */
class GamepadRouter(
    private val onAction: (GamepadAction) -> Unit,
    private val onFocusMove: (FocusMove) -> Unit
) {
    var mappings: Map<Int, GamepadAction> = DEFAULT_MAPPINGS

    private var lastMove = 0L

    /**
     * @param repeatCount 0 for the first event of a press, more while the key is held down.
     * @param time of the event, in milliseconds.
     */
    fun onKey(keyCode: Int, isDown: Boolean, repeatCount: Int, time: Long, place: KeyPlace): KeyAnswer {
        val isPress = isDown && repeatCount == 0
        return when {
            keyCode in DIRECTIONS -> onDirection(keyCode, isDown, repeatCount, time, place)
            keyCode == KeyEvent.KEYCODE_DPAD_CENTER ->
                if (place == KeyPlace.CONTROLS || place == KeyPlace.SCREEN) KeyAnswer.PASS else KeyAnswer.DONE
            keyCode !in BUTTONS -> KeyAnswer.PASS
            place == KeyPlace.COVERED -> KeyAnswer.DONE
            place != KeyPlace.LIST && keyCode == KeyEvent.KEYCODE_BUTTON_A -> KeyAnswer.CONFIRM
            place == KeyPlace.SCREEN ->
                if (isPress && keyCode == KeyEvent.KEYCODE_BUTTON_B) KeyAnswer.BACK else KeyAnswer.DONE
            else -> {
                if (isPress) {
                    if (place == KeyPlace.CONTROLS && keyCode == KeyEvent.KEYCODE_BUTTON_B) {
                        onFocusMove(FocusMove.TO_LIST)
                    } else {
                        mappings[keyCode]?.takeIf { it != GamepadAction.NONE }?.let(onAction)
                    }
                }
                KeyAnswer.DONE
            }
        }
    }

    private fun onDirection(
        keyCode: Int, isDown: Boolean, repeatCount: Int, time: Long, place: KeyPlace
    ): KeyAnswer {
        if (place == KeyPlace.COVERED) return KeyAnswer.DONE
        if (isDown) {
            // Android repeats a held key every 50 ms: too fast to stop on the right line.
            if (repeatCount > 0 && time - lastMove < REPEAT_MS) return KeyAnswer.DONE
            lastMove = time
        }
        if (place != KeyPlace.LIST) return KeyAnswer.PASS
        if (isDown) {
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> onAction(GamepadAction.NAV_UP)
                KeyEvent.KEYCODE_DPAD_DOWN -> onAction(GamepadAction.NAV_DOWN)
                KeyEvent.KEYCODE_DPAD_LEFT -> if (repeatCount == 0) onFocusMove(FocusMove.LEFT_OF_LIST)
                KeyEvent.KEYCODE_DPAD_RIGHT -> if (repeatCount == 0) onFocusMove(FocusMove.RIGHT_OF_LIST)
            }
        }
        return KeyAnswer.DONE
    }

    companion object {
        private const val REPEAT_MS = 120L

        private val DIRECTIONS = setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT
        )

        private val BUTTONS = setOf(
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2,
            KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR,
            KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT
        )

        val DEFAULT_MAPPINGS = mapOf(
            KeyEvent.KEYCODE_BUTTON_A to GamepadAction.BACKUP,
            KeyEvent.KEYCODE_BUTTON_B to GamepadAction.DELETE,
            KeyEvent.KEYCODE_BUTTON_X to GamepadAction.RESTORE,
            KeyEvent.KEYCODE_BUTTON_Y to GamepadAction.MANAGE_BACKUPS,
            KeyEvent.KEYCODE_BUTTON_START to GamepadAction.NEW_PROFILE,
            KeyEvent.KEYCODE_BUTTON_SELECT to GamepadAction.SETTINGS,
            KeyEvent.KEYCODE_BUTTON_L1 to GamepadAction.PAGE_UP,
            KeyEvent.KEYCODE_BUTTON_R1 to GamepadAction.PAGE_DOWN
        )

        /** Keys that only a gamepad sends, or that move the focus like a gamepad does. */
        fun isGamepadKey(keyCode: Int) =
            keyCode in DIRECTIONS || keyCode in BUTTONS || keyCode == KeyEvent.KEYCODE_DPAD_CENTER
    }
}
