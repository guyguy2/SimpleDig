package com.happypuppy.simpledig.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.glutils.PixmapTextureData
import com.happypuppy.simpledig.sim.DigConstants
import com.happypuppy.simpledig.sim.SoilTheme
import com.happypuppy.simpledig.sim.TunnelField
import java.util.EnumMap

/**
 * Dirty-cell offscreen Pixmap -> Texture renderer for sub-cell tunnel carving over soil strata.
 * Zero per-frame allocations; uploads texture only when at least one cell changed.
 */
class DirtMaskRenderer(
    private val sprites: DigSprites,
) {
    private val soilPixmaps = EnumMap<SoilTheme, Pixmap>(SoilTheme::class.java)
    private val maskPixmap = Pixmap(MASK_W, MASK_H, Pixmap.Format.RGBA8888).apply {
        blending = Pixmap.Blending.None
    }
    private val textureData = PixmapTextureData(maskPixmap, null, false, false, true)
    val texture: Texture = Texture(textureData).apply {
        setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
    }

    private var activeTheme: SoilTheme? = null

    init {
        for (theme in SoilTheme.entries) {
            val file = Gdx.files.internal(sprites.soilPathFor(theme))
            if (file.exists()) {
                soilPixmaps[theme] = Pixmap(file)
            }
        }
    }

    fun sync(theme: SoilTheme, field: TunnelField) {
        if (activeTheme != theme) {
            activeTheme = theme
            field.markAllDirty()
        }

        val soil = soilPixmaps[theme]
        var anyDirty = false

        for (v in 0 until DigConstants.MHEIGHT) {
            for (h in 0 until DigConstants.MWIDTH) {
                if (field.isDirty(h, v)) {
                    paintCell(h, v, field.getCell(h, v), soil)
                    field.clearDirty(h, v)
                    anyDirty = true
                }
            }
        }

        if (anyDirty) {
            texture.load(textureData)
        }
    }

    private fun paintCell(h: Int, v: Int, cellMask: Int, soil: Pixmap?) {
        val baseX = h * CELL_PX
        val baseY = v * CELL_PX
        val sw = soil?.width ?: 1
        val sh = soil?.height ?: 1

        for (py in 0 until CELL_PX) {
            val vy = (py * 6) / CELL_PX
            val vCleared = (cellMask and (1 shl (6 + vy))) == 0
            val inShaftBand = py in 0 until CELL_PX // full vertical span for vertical slices
            val inHorizTunnelBand = py in RIM_PX until (CELL_PX - RIM_PX)

            for (px in 0 until CELL_PX) {
                val hx = (px * 5) / CELL_PX
                val hCleared = (cellMask and (1 shl hx)) == 0
                val inVertTunnelBand = px in RIM_PX until (CELL_PX - RIM_PX)

                val carved = (hCleared && inHorizTunnelBand) || (vCleared && inVertTunnelBand && inShaftBand)
                if (carved) {
                    maskPixmap.drawPixel(baseX + px, baseY + py, 0x00000000)
                } else {
                    val sampleRgba = if (soil != null) {
                        val sx = (baseX + px) % sw
                        val sy = (baseY + py) % sh
                        soil.getPixel(sx, sy)
                    } else {
                        0x8B5A2BFF.toInt()
                    }
                    // Subtle chiseled shadow rim around carved tunnels
                    val nearCarve = isNearCarved(cellMask, px, py)
                    val outRgba = if (nearCarve) darkenRgba(sampleRgba, 0.56f) else sampleRgba
                    maskPixmap.drawPixel(baseX + px, baseY + py, outRgba)
                }
            }
        }
    }

    private fun isNearCarved(cellMask: Int, px: Int, py: Int): Boolean {
        for (dy in -2..2) {
            val ny = py + dy
            if (ny !in 0 until CELL_PX) continue
            val vy = (ny * 6) / CELL_PX
            val vCleared = (cellMask and (1 shl (6 + vy))) == 0
            val inHorizBand = ny in RIM_PX until (CELL_PX - RIM_PX)
            for (dx in -2..2) {
                val nx = px + dx
                if (nx !in 0 until CELL_PX) continue
                val hx = (nx * 5) / CELL_PX
                val hCleared = (cellMask and (1 shl hx)) == 0
                val inVertBand = nx in RIM_PX until (CELL_PX - RIM_PX)
                if ((hCleared && inHorizBand) || (vCleared && inVertBand)) {
                    return true
                }
            }
        }
        return false
    }

    private fun darkenRgba(rgba: Int, factor: Float): Int {
        val r = (((rgba ushr 24) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val g = (((rgba ushr 16) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val b = (((rgba ushr 8) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val a = rgba and 0xFF
        return (r shl 24) or (g shl 16) or (b shl 8) or a
    }

    fun dispose() {
        texture.dispose()
        maskPixmap.dispose()
        for (pm in soilPixmaps.values) {
            pm.dispose()
        }
        soilPixmaps.clear()
    }

    companion object {
        const val CELL_PX: Int = 30
        const val RIM_PX: Int = 3
        const val MASK_W: Int = DigConstants.MWIDTH * CELL_PX // 450
        const val MASK_H: Int = DigConstants.MHEIGHT * CELL_PX // 300
    }
}
