package com.happypuppy.simpledig.input

/**
 * Pure-Kotlin helper that un-rotates Android Emulator `qwerty2` DPAD arrow keycodes when
 * the host emulator window rotates them according to display rotation.
 */
object EmulatorArrowKeyRemapper {
    const val KEYCODE_DPAD_UP: Int = 19
    const val KEYCODE_DPAD_DOWN: Int = 20
    const val KEYCODE_DPAD_LEFT: Int = 21
    const val KEYCODE_DPAD_RIGHT: Int = 22

    private val RING = intArrayOf(
        KEYCODE_DPAD_UP,
        KEYCODE_DPAD_RIGHT,
        KEYCODE_DPAD_DOWN,
        KEYCODE_DPAD_LEFT,
    )

    fun isEmulatorKeyboard(deviceName: String?): Boolean =
        deviceName.equals("qwerty2", ignoreCase = true) ||
            deviceName.equals("qwerty", ignoreCase = true)

    fun remapKeyCode(keyCode: Int, displayRotation: Int, deviceName: String?): Int {
        if (!isEmulatorKeyboard(deviceName)) return keyCode
        val steps = ((displayRotation % 4) + 4) % 4
        if (steps == 0) return keyCode
        val idx = RING.indexOf(keyCode)
        if (idx < 0) return keyCode
        return RING[(idx - steps + 4) % 4]
    }
}
