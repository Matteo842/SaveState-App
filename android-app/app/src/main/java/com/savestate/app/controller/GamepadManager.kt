package com.savestate.app.controller

import android.content.Context
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Knows whether the user is using a gamepad now, and gives its keys to [GamepadRouter].
 * The keys arrive from each window: see [GamepadWindowCallback]. Call [close] at the end.
 */
class GamepadManager(context: Context, onAction: (GamepadAction) -> Unit) : InputManager.InputDeviceListener {

    private val _controllerMode = MutableStateFlow(false)

    /** True from the first key of the gamepad until the next touch. */
    val controllerMode: StateFlow<Boolean> = _controllerMode.asStateFlow()

    private val _controllerConnected = MutableStateFlow(false)
    val controllerConnected: StateFlow<Boolean> = _controllerConnected.asStateFlow()

    private val _focusMoves = MutableSharedFlow<FocusMove>(extraBufferCapacity = 1)
    val focusMoves: SharedFlow<FocusMove> = _focusMoves.asSharedFlow()

    /** True when a button of the main screen has the focus, and not the list. */
    val controlsFocused = MutableStateFlow(false)

    private val router = GamepadRouter(onAction, onFocusMove = { _focusMoves.tryEmit(it) })
    private val inputManager = context.getSystemService(Context.INPUT_SERVICE) as InputManager

    init {
        updateControllerConnected()
        inputManager.registerInputDeviceListener(this, Handler(Looper.getMainLooper()))
    }

    fun close() = inputManager.unregisterInputDeviceListener(this)

    fun updateMappings(newMappings: Map<Int, GamepadAction>) {
        router.mappings = newMappings
    }

    fun onTouch() {
        _controllerMode.value = false
    }

    fun onKeyEvent(event: KeyEvent, place: KeyPlace): KeyAnswer {
        if (GamepadRouter.isGamepadKey(event.keyCode)) _controllerMode.value = true
        return router.onKey(
            event.keyCode, event.action == KeyEvent.ACTION_DOWN, event.repeatCount, event.eventTime, place
        )
    }

    override fun onInputDeviceAdded(deviceId: Int) = updateControllerConnected()
    override fun onInputDeviceRemoved(deviceId: Int) = updateControllerConnected()
    override fun onInputDeviceChanged(deviceId: Int) = updateControllerConnected()

    private fun updateControllerConnected() {
        _controllerConnected.value = InputDevice.getDeviceIds().any { id ->
            val device = InputDevice.getDevice(id)
            device != null && !device.isVirtual &&
                (device.supportsSource(InputDevice.SOURCE_GAMEPAD) || device.supportsSource(InputDevice.SOURCE_JOYSTICK))
        }
    }
}
