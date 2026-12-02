package com.happypuppy.simpledig.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmulatorArrowKeyRemapperTest {

    @Test
    fun `qwerty2 at ROTATION_90 un-rotates all four DPAD directions`() {
        val rot90 = 1
        assertEquals(
            EmulatorArrowKeyRemapper.KEYCODE_DPAD_UP,
            EmulatorArrowKeyRemapper.remapKeyCode(EmulatorArrowKeyRemapper.KEYCODE_DPAD_RIGHT, rot90, "qwerty2"),
        )
        assertEquals(
            EmulatorArrowKeyRemapper.KEYCODE_DPAD_RIGHT,
            EmulatorArrowKeyRemapper.remapKeyCode(EmulatorArrowKeyRemapper.KEYCODE_DPAD_DOWN, rot90, "qwerty2"),
        )
        assertEquals(
            EmulatorArrowKeyRemapper.KEYCODE_DPAD_DOWN,
            EmulatorArrowKeyRemapper.remapKeyCode(EmulatorArrowKeyRemapper.KEYCODE_DPAD_LEFT, rot90, "qwerty2"),
        )
        assertEquals(
            EmulatorArrowKeyRemapper.KEYCODE_DPAD_LEFT,
            EmulatorArrowKeyRemapper.remapKeyCode(EmulatorArrowKeyRemapper.KEYCODE_DPAD_UP, rot90, "qwerty2"),
        )
    }

    @Test
    fun `qwerty2 at ROTATION_270 un-rotates in opposite direction`() {
        val rot270 = 3
        assertEquals(
            EmulatorArrowKeyRemapper.KEYCODE_DPAD_UP,
            EmulatorArrowKeyRemapper.remapKeyCode(EmulatorArrowKeyRemapper.KEYCODE_DPAD_LEFT, rot270, "qwerty2"),
        )
        assertEquals(
            EmulatorArrowKeyRemapper.KEYCODE_DPAD_RIGHT,
            EmulatorArrowKeyRemapper.remapKeyCode(EmulatorArrowKeyRemapper.KEYCODE_DPAD_UP, rot270, "qwerty2"),
        )
        assertEquals(
            EmulatorArrowKeyRemapper.KEYCODE_DPAD_DOWN,
            EmulatorArrowKeyRemapper.remapKeyCode(EmulatorArrowKeyRemapper.KEYCODE_DPAD_RIGHT, rot270, "qwerty2"),
        )
        assertEquals(
            EmulatorArrowKeyRemapper.KEYCODE_DPAD_LEFT,
            EmulatorArrowKeyRemapper.remapKeyCode(EmulatorArrowKeyRemapper.KEYCODE_DPAD_DOWN, rot270, "qwerty2"),
        )
    }

    @Test
    fun `qwerty2 at ROTATION_0 leaves DPAD unchanged and ROTATION_180 flips opposites`() {
        assertEquals(
            EmulatorArrowKeyRemapper.KEYCODE_DPAD_UP,
            EmulatorArrowKeyRemapper.remapKeyCode(EmulatorArrowKeyRemapper.KEYCODE_DPAD_UP, 0, "qwerty2"),
        )
        assertEquals(
            EmulatorArrowKeyRemapper.KEYCODE_DPAD_DOWN,
            EmulatorArrowKeyRemapper.remapKeyCode(EmulatorArrowKeyRemapper.KEYCODE_DPAD_UP, 2, "qwerty2"),
        )
        assertEquals(
            EmulatorArrowKeyRemapper.KEYCODE_DPAD_LEFT,
            EmulatorArrowKeyRemapper.remapKeyCode(EmulatorArrowKeyRemapper.KEYCODE_DPAD_RIGHT, 2, "qwerty2"),
        )
    }

    @Test
    fun `non-DPAD keys on qwerty2 are never modified`() {
        val wKey = 51
        val spaceKey = 62
        val backKey = 4
        assertEquals(wKey, EmulatorArrowKeyRemapper.remapKeyCode(wKey, 1, "qwerty2"))
        assertEquals(spaceKey, EmulatorArrowKeyRemapper.remapKeyCode(spaceKey, 1, "qwerty2"))
        assertEquals(backKey, EmulatorArrowKeyRemapper.remapKeyCode(backKey, 1, "qwerty2"))
    }

    @Test
    fun `non-emulator devices are never modified at ROTATION_90`() {
        assertTrue(EmulatorArrowKeyRemapper.isEmulatorKeyboard("qwerty2"))
        assertTrue(EmulatorArrowKeyRemapper.isEmulatorKeyboard("qwerty"))
        assertFalse(EmulatorArrowKeyRemapper.isEmulatorKeyboard("Virtual"))
        assertFalse(EmulatorArrowKeyRemapper.isEmulatorKeyboard("Bluetooth Keyboard"))
        assertFalse(EmulatorArrowKeyRemapper.isEmulatorKeyboard(null))

        assertEquals(
            EmulatorArrowKeyRemapper.KEYCODE_DPAD_RIGHT,
            EmulatorArrowKeyRemapper.remapKeyCode(EmulatorArrowKeyRemapper.KEYCODE_DPAD_RIGHT, 1, "Virtual"),
        )
        assertEquals(
            EmulatorArrowKeyRemapper.KEYCODE_DPAD_RIGHT,
            EmulatorArrowKeyRemapper.remapKeyCode(EmulatorArrowKeyRemapper.KEYCODE_DPAD_RIGHT, 1, "Bluetooth Keyboard"),
        )
        assertEquals(
            EmulatorArrowKeyRemapper.KEYCODE_DPAD_RIGHT,
            EmulatorArrowKeyRemapper.remapKeyCode(EmulatorArrowKeyRemapper.KEYCODE_DPAD_RIGHT, 1, null),
        )
    }
}
