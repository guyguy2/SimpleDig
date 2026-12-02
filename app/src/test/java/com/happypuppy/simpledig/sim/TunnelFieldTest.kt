package com.happypuppy.simpledig.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TunnelFieldTest {

    @Test
    fun `initial cells are solid 0xFFFF and layout markers clear exact masks`() {
        val field = TunnelField()
        assertEquals(0xFFFF, field.getCell(0, 0))
        assertTrue(field.isCenterSolid(0, 0))

        val rows = List(DigConstants.MHEIGHT) { r ->
            when (r) {
                0 -> "VHS            "
                else -> "               "
            }
        }
        field.initFromLayout(rows)

        // 'V' clears vertical bits 6..11 and center bit 13
        assertEquals(0xFFFF and 0xD03F, field.getCell(0, 0))
        assertFalse(field.isCenterSolid(0, 0))
        // 'H' clears horizontal bits 0..4 and center bit 13
        assertEquals(0xFFFF and 0xDFE0, field.getCell(1, 0))
        assertFalse(field.isCenterSolid(1, 0))
        // 'S' clears both horizontal and vertical bits and center bit 13
        assertEquals(0xFFFF and 0xD020, field.getCell(2, 0))
        assertFalse(field.isCenterSolid(2, 0))
        // ' ' stays solid
        assertEquals(0xFFFF, field.getCell(3, 0))
        assertTrue(field.isCenterSolid(3, 0))
    }

    @Test
    fun `carving horizontally clears slices 0 to 4 and center bit`() {
        val field = TunnelField()
        // Start in carved (0, 0) and carve right into solid (1, 0)
        field.carveAt(0, 0, Direction.RIGHT)
        assertFalse(field.isCenterSolid(0, 0))
        assertFalse(field.isFieldClear(Direction.RIGHT, 0, 0))

        // Step across x = 4, 8, 12, 16, 20
        field.carveAt(4, 0, Direction.RIGHT)
        assertEquals(0, field.getCell(1, 0) and 0x0001)
        assertTrue(field.isCenterSolid(1, 0))

        field.carveAt(20, 0, Direction.RIGHT)
        assertFalse(field.isCenterSolid(1, 0))
        assertTrue(field.isFieldClear(Direction.RIGHT, 0, 0))
        assertTrue(field.isFieldClear(Direction.LEFT, 1, 0))
    }

    @Test
    fun `carving vertically clears slices 6 to 11 and enables UP DOWN connectivity`() {
        val field = TunnelField()
        field.carveAt(0, 0, Direction.DOWN)
        assertFalse(field.isFieldClear(Direction.DOWN, 0, 0))

        for (y in 3..18 step 3) {
            field.carveAt(0, y, Direction.DOWN)
        }
        assertFalse(field.isCenterSolid(0, 1))
        assertTrue(field.isFieldClear(Direction.DOWN, 0, 0))
        assertTrue(field.isFieldClear(Direction.UP, 0, 1))
    }

    @Test
    fun `isFieldClear blocks movement at grid borders and across uncarved walls`() {
        val field = TunnelField()
        field.initFromLayout(
            listOf(
                "H  H           ",
                "               ",
            ) + List(8) { "               " },
        )
        assertFalse(field.isFieldClear(Direction.LEFT, 0, 0))
        assertFalse(field.isFieldClear(Direction.UP, 0, 0))
        assertFalse(field.isFieldClear(Direction.RIGHT, 0, 0))
        assertFalse(field.isFieldClear(Direction.RIGHT, 14, 0))
        assertFalse(field.isFieldClear(Direction.DOWN, 0, 9))
    }

    @Test
    fun `hasBagSupport checks 0x0FDF below bag and bottom row`() {
        val field = TunnelField()
        assertTrue(field.hasBagSupport(4, 2))
        assertTrue(field.hasBagSupport(4, 9)) // bottom row always supported

        // Any horizontal or vertical carving in (4, 3) removes bag support at (4, 2)
        field.carveAt(4 * DigConstants.CELL_W + 4, 3 * DigConstants.CELL_H, Direction.RIGHT)
        assertFalse(field.hasBagSupport(4, 2))
    }

    @Test
    fun `isDugBelowGold detects center bit cleared in cell directly beneath gold`() {
        val field = TunnelField()
        assertFalse(field.isDugBelowGold(5, 4))
        field.carveAt(5 * DigConstants.CELL_W, 5 * DigConstants.CELL_H, Direction.RIGHT)
        assertTrue(field.isDugBelowGold(5, 4))
    }
}
