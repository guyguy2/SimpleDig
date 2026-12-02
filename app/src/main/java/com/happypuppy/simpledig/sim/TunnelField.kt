package com.happypuppy.simpledig.sim

/**
 * 15x10 sub-cell 16-bit tunnel carving bitmask matching 1983 Digger rules.
 * - Bits 0..4 (0x001F): horizontal dirt slices
 * - Bits 6..11 (0x0FC0): vertical dirt slices
 * - Bit 13 (0x2000): center solid flag
 * - Bag support mask: 0x0FDF
 */
class TunnelField {
    private val cells = IntArray(DigConstants.MWIDTH * DigConstants.MHEIGHT) { SOLID_CELL }
    private val dirty = BooleanArray(DigConstants.MWIDTH * DigConstants.MHEIGHT) { true }

    fun resetSolid() {
        cells.fill(SOLID_CELL)
        dirty.fill(true)
    }

    fun initFromLayout(rows: List<String>) {
        resetSolid()
        for (v in 0 until DigConstants.MHEIGHT) {
            val row = rows[v]
            for (h in 0 until DigConstants.MWIDTH) {
                val idx = index(h, v)
                cells[idx] = when (row[h]) {
                    'V' -> SOLID_CELL and MASK_CLEAR_VERTICAL
                    'H' -> SOLID_CELL and MASK_CLEAR_HORIZONTAL
                    'S' -> SOLID_CELL and MASK_CLEAR_VERTICAL and MASK_CLEAR_HORIZONTAL
                    else -> SOLID_CELL
                }
                dirty[idx] = true
            }
        }
    }

    fun getCell(h: Int, v: Int): Int {
        if (h !in 0 until DigConstants.MWIDTH || v !in 0 until DigConstants.MHEIGHT) return 0
        return cells[index(h, v)]
    }

    fun isDirty(h: Int, v: Int): Boolean =
        h in 0 until DigConstants.MWIDTH && v in 0 until DigConstants.MHEIGHT && dirty[index(h, v)]

    fun clearDirty(h: Int, v: Int) {
        if (h in 0 until DigConstants.MWIDTH && v in 0 until DigConstants.MHEIGHT) {
            dirty[index(h, v)] = false
        }
    }

    fun markAllDirty() {
        dirty.fill(true)
    }

    fun isCenterSolid(h: Int, v: Int): Boolean =
        (getCell(h, v) and BIT_CENTER_SOLID) != 0

    fun hasBagSupport(h: Int, v: Int): Boolean {
        if (v >= DigConstants.MHEIGHT - 1) return true
        return (getCell(h, v + 1) and MASK_BAG_SUPPORT) == MASK_BAG_SUPPORT
    }

    fun isDugBelowGold(h: Int, v: Int): Boolean =
        v < DigConstants.MHEIGHT - 1 && (getCell(h, v + 1) and BIT_CENTER_SOLID) == 0

    /**
     * Checks connectivity between (h, v) and adjacent cell in [dir] without crossing uncarved dirt walls.
     */
    fun isFieldClear(dir: Direction, h: Int, v: Int): Boolean = when (dir) {
        Direction.RIGHT -> {
            if (h >= DigConstants.MWIDTH - 1) false
            else {
                val cur = getCell(h, v)
                val nxt = getCell(h + 1, v)
                (nxt and BIT_CENTER_SOLID) == 0 &&
                    ((nxt and 0x0001) == 0 || (cur and 0x0010) == 0)
            }
        }
        Direction.LEFT -> {
            if (h <= 0) false
            else {
                val cur = getCell(h, v)
                val prv = getCell(h - 1, v)
                (prv and BIT_CENTER_SOLID) == 0 &&
                    ((prv and 0x0010) == 0 || (cur and 0x0001) == 0)
            }
        }
        Direction.UP -> {
            if (v <= 0) false
            else {
                val cur = getCell(h, v)
                val abv = getCell(h, v - 1)
                (abv and BIT_CENTER_SOLID) == 0 &&
                    ((abv and 0x0800) == 0 || (cur and 0x0040) == 0)
            }
        }
        Direction.DOWN -> {
            if (v >= DigConstants.MHEIGHT - 1) false
            else {
                val cur = getCell(h, v)
                val blw = getCell(h, v + 1)
                (blw and BIT_CENTER_SOLID) == 0 &&
                    ((blw and 0x0040) == 0 || (cur and 0x0800) == 0)
            }
        }
        Direction.NONE -> false
    }

    /**
     * Carves sub-cell bits along [dir] at logical coordinates ([x], [y]).
     */
    fun carveAt(x: Int, y: Int, dir: Direction) {
        val cx = x.coerceIn(0, DigConstants.MAX_X)
        val cy = y.coerceIn(0, DigConstants.MAX_Y)
        val h = cx / DigConstants.CELL_W
        val rx = cx % DigConstants.CELL_W
        val v = cy / DigConstants.CELL_H
        val ry = cy % DigConstants.CELL_H

        val carveHoriz = dir.isHorizontal() || dir == Direction.NONE || ry == 0
        val carveVert = dir.isVertical() || dir == Direction.NONE || rx == 0

        if (carveHoriz && ry == 0) {
            val s = (rx / DigConstants.STEP_X).coerceIn(0, 4)
            // Clear slices s..4 in (h, v)
            val maskCur = ((0x001F shl s) and 0x001F).inv()
            applyMask(h, v, maskCur)
            if (rx > 0 && h + 1 < DigConstants.MWIDTH) {
                // Clear slices 0..(s - 1) in (h + 1, v)
                val maskNext = ((1 shl s) - 1).inv()
                applyMask(h + 1, v, maskNext)
            }
        }

        if (carveVert && rx == 0) {
            val sv = (ry / DigConstants.STEP_Y).coerceIn(0, 5)
            // Clear vertical slices sv..5 (bits 6 + sv .. 11) in (h, v)
            val topSlicesMask = (((0x0FC0 shl sv) and 0x0FC0)).inv()
            applyMask(h, v, topSlicesMask)
            if (ry > 0 && v + 1 < DigConstants.MHEIGHT) {
                // Clear vertical slices 0..(sv - 1) (bits 6 .. 6 + sv - 1) in (h, v + 1)
                val botSlicesMask = (((1 shl sv) - 1) shl 6).inv()
                applyMask(h, v + 1, botSlicesMask)
            }
        }
    }

    /**
     * Checks if a fireball at ([fx], [fy]) moving in [dir] hits uncarved earth.
     */
    fun hitsSolidDirt(fx: Int, fy: Int, dir: Direction): Boolean {
        val h = (fx.coerceIn(0, DigConstants.MAX_X)) / DigConstants.CELL_W
        val rx = (fx.coerceIn(0, DigConstants.MAX_X)) % DigConstants.CELL_W
        val v = (fy.coerceIn(0, DigConstants.MAX_Y)) / DigConstants.CELL_H
        val ry = (fy.coerceIn(0, DigConstants.MAX_Y)) % DigConstants.CELL_H

        return when (dir) {
            Direction.RIGHT -> {
                if (rx == 0) (getCell(h, v) and 0x001F) != 0 && isCenterSolid(h, v)
                else {
                    val s = (rx / DigConstants.STEP_X).coerceIn(0, 4)
                    val curRem = getCell(h, v) and ((0x001F shl s) and 0x001F)
                    val nxtRem = if (h + 1 < DigConstants.MWIDTH) {
                        getCell(h + 1, v) and ((1 shl s) - 1)
                    } else 0
                    (curRem != 0 && isCenterSolid(h, v)) ||
                        (h + 1 < DigConstants.MWIDTH && nxtRem != 0 && isCenterSolid(h + 1, v))
                }
            }
            Direction.LEFT -> {
                if (rx == 0) (getCell(h, v) and 0x001F) != 0 && isCenterSolid(h, v)
                else {
                    val s = (rx / DigConstants.STEP_X).coerceIn(0, 4)
                    val curRem = getCell(h, v) and ((0x001F shl s) and 0x001F)
                    val nxtRem = if (h + 1 < DigConstants.MWIDTH) {
                        getCell(h + 1, v) and ((1 shl s) - 1)
                    } else 0
                    (curRem != 0 && isCenterSolid(h, v)) ||
                        (h + 1 < DigConstants.MWIDTH && nxtRem != 0 && isCenterSolid(h + 1, v))
                }
            }
            Direction.UP, Direction.DOWN -> {
                if (ry == 0) (getCell(h, v) and 0x0FC0) != 0 && isCenterSolid(h, v)
                else {
                    val sv = (ry / DigConstants.STEP_Y).coerceIn(0, 5)
                    val curRem = getCell(h, v) and ((0x0FC0 shl sv) and 0x0FC0)
                    val blwRem = if (v + 1 < DigConstants.MHEIGHT) {
                        getCell(h, v + 1) and (((1 shl sv) - 1) shl 6)
                    } else 0
                    (curRem != 0 && isCenterSolid(h, v)) ||
                        (v + 1 < DigConstants.MHEIGHT && blwRem != 0 && isCenterSolid(h, v + 1))
                }
            }
            Direction.NONE -> false
        }
    }

    private fun applyMask(h: Int, v: Int, mask: Int) {
        val idx = index(h, v)
        val before = cells[idx]
        var next = before and mask
        if ((next and MASK_HORIZONTAL_BITS) == 0 || (next and MASK_VERTICAL_BITS) == 0) {
            next = next and BIT_CENTER_SOLID.inv()
        }
        if (next != before) {
            cells[idx] = next
            dirty[idx] = true
        }
    }

    private fun index(h: Int, v: Int): Int = v * DigConstants.MWIDTH + h

    companion object {
        const val SOLID_CELL: Int = 0xFFFF
        const val MASK_HORIZONTAL_BITS: Int = 0x001F
        const val MASK_VERTICAL_BITS: Int = 0x0FC0
        const val BIT_CENTER_SOLID: Int = 0x2000
        const val MASK_BAG_SUPPORT: Int = 0x0FDF
        const val MASK_CLEAR_VERTICAL: Int = 0xD03F
        const val MASK_CLEAR_HORIZONTAL: Int = 0xDFE0
    }
}
