package com.savestate.app.controller

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class GamepadRouterTest {

    private val actions = mutableListOf<GamepadAction>()
    private val focusMoves = mutableListOf<FocusMove>()
    private val router = GamepadRouter(actions::add, focusMoves::add)

    private val mapped = GamepadRouter.DEFAULT_MAPPINGS.keys

    private fun press(key: Int, place: KeyPlace): KeyAnswer {
        val answer = router.onKey(key, isDown = true, repeatCount = 0, time = 0, place = place)
        router.onKey(key, isDown = false, repeatCount = 0, time = 10, place = place)
        return answer
    }

    @Test
    fun `on the list each button does its action once`() {
        mapped.forEach { press(it, KeyPlace.LIST) }
        assertEquals(GamepadRouter.DEFAULT_MAPPINGS.values.toList(), actions)
    }

    @Test
    fun `no action starts while something is open above the list`() {
        val all = mapped + listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN)
        for (place in listOf(KeyPlace.SCREEN, KeyPlace.COVERED)) all.forEach { press(it, place) }
        assertEquals(emptyList<GamepadAction>(), actions)
        assertEquals(emptyList<FocusMove>(), focusMoves)
    }

    @Test
    fun `on a screen A confirms, B goes back and the D-pad moves the focus`() {
        assertEquals(KeyAnswer.CONFIRM, press(KeyEvent.KEYCODE_BUTTON_A, KeyPlace.SCREEN))
        assertEquals(KeyAnswer.BACK, press(KeyEvent.KEYCODE_BUTTON_B, KeyPlace.SCREEN))
        assertEquals(KeyAnswer.PASS, press(KeyEvent.KEYCODE_DPAD_DOWN, KeyPlace.SCREEN))
        assertEquals(KeyAnswer.DONE, press(KeyEvent.KEYCODE_BUTTON_X, KeyPlace.SCREEN))
    }

    @Test
    fun `A and B do not depend on the choices of the user outside the list`() {
        router.mappings = mapOf(
            KeyEvent.KEYCODE_BUTTON_A to GamepadAction.DELETE,
            KeyEvent.KEYCODE_BUTTON_B to GamepadAction.NONE
        )
        assertEquals(KeyAnswer.CONFIRM, press(KeyEvent.KEYCODE_BUTTON_A, KeyPlace.SCREEN))
        assertEquals(KeyAnswer.BACK, press(KeyEvent.KEYCODE_BUTTON_B, KeyPlace.SCREEN))
        press(KeyEvent.KEYCODE_BUTTON_A, KeyPlace.LIST)
        press(KeyEvent.KEYCODE_BUTTON_B, KeyPlace.LIST)
        assertEquals(listOf(GamepadAction.DELETE), actions)
    }

    @Test
    fun `behind a dialog that is opening every key is dropped`() {
        (mapped + KeyEvent.KEYCODE_DPAD_DOWN + KeyEvent.KEYCODE_DPAD_CENTER).forEach {
            assertEquals(KeyAnswer.DONE, press(it, KeyPlace.COVERED))
        }
    }

    @Test
    fun `left and right go to the buttons, where A presses and B comes back`() {
        press(KeyEvent.KEYCODE_DPAD_LEFT, KeyPlace.LIST)
        press(KeyEvent.KEYCODE_DPAD_RIGHT, KeyPlace.LIST)
        assertEquals(KeyAnswer.CONFIRM, press(KeyEvent.KEYCODE_BUTTON_A, KeyPlace.CONTROLS))
        press(KeyEvent.KEYCODE_BUTTON_B, KeyPlace.CONTROLS)
        assertEquals(listOf(FocusMove.LEFT_OF_LIST, FocusMove.RIGHT_OF_LIST, FocusMove.TO_LIST), focusMoves)
        // B must not delete the profile here
        assertEquals(emptyList<GamepadAction>(), actions)
    }

    @Test
    fun `a held button acts once, a held direction repeats at a readable speed`() {
        for (repeat in 0..20) {
            router.onKey(KeyEvent.KEYCODE_BUTTON_A, true, repeat, repeat * 50L, KeyPlace.LIST)
        }
        assertEquals(listOf(GamepadAction.BACKUP), actions)
        actions.clear()
        for (repeat in 0..12) {
            router.onKey(KeyEvent.KEYCODE_DPAD_DOWN, true, repeat, 1000 + repeat * 50L, KeyPlace.LIST)
        }
        assertEquals(List(5) { GamepadAction.NAV_DOWN }, actions)
    }

    @Test
    fun `other keys are left to Android`() {
        for (place in KeyPlace.entries) {
            assertEquals(KeyAnswer.PASS, press(KeyEvent.KEYCODE_VOLUME_UP, place))
            assertEquals(KeyAnswer.PASS, press(KeyEvent.KEYCODE_BACK, place))
        }
    }
}
