package com.happypuppy.simpledig.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.simpledig.sim.BagState
import com.happypuppy.simpledig.sim.DeathStage
import com.happypuppy.simpledig.sim.DigConstants
import com.happypuppy.simpledig.sim.DigEvent
import com.happypuppy.simpledig.sim.DigSimulation
import com.happypuppy.simpledig.sim.Direction
import com.happypuppy.simpledig.sim.EnemyKind
import com.happypuppy.simpledig.sim.GamePhase
import com.happypuppy.simpledig.ui.GameUiPalette
import com.happypuppy.simpledig.ui.GameUiPrimitives
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * Painter's-order 60 FPS interpolated renderer for Simple Dig with pooled particles & popups.
 */
class DigRenderer(
    private val sprites: DigSprites,
) {
    private val dirtMask = DirtMaskRenderer(sprites)
    private val rng = Random(77)

    private class Particle {
        var active = false
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var life = 0f
        var maxLife = 0.4f
        var size = 4f
        val color = Color()
    }

    private class FloatingPopup {
        var active = false
        var x = 0f
        var y = 0f
        var life = 0f
        var maxLife = 0.9f
        var text = ""
        val color = Color()
    }

    private val particles = Array(MAX_PARTICLES) { Particle() }
    private val popups = Array(MAX_POPUPS) { FloatingPopup() }
    private val scratchColor = Color()
    private var animClock = 0f
    private var diggerMovePhase = 0f
    private var lastDt = 0f

    fun emitFromEvents(events: List<DigEvent>, reducedMotion: Boolean) {
        for (ev in events) {
            when (ev) {
                is DigEvent.EmeraldCollected -> {
                    val wx = cellCenterX(ev.h)
                    val wy = cellCenterY(ev.v)
                    if (!reducedMotion) {
                        spawnBurst(wx, wy, 7, GameUiPalette.ACCENT_SUCCESS)
                    }
                    if (ev.octaveBonus) {
                        spawnPopup(wx, wy + 12f, "OCTAVE +250!", GameUiPalette.ACCENT_SUCCESS)
                    }
                }
                is DigEvent.GoldCollected -> {
                    val wx = cellCenterX(ev.h)
                    val wy = cellCenterY(ev.v)
                    if (!reducedMotion) {
                        spawnBurst(wx, wy, 10, GameUiPalette.ACCENT_WARN)
                    }
                    spawnPopup(wx, wy + 10f, "+${ev.points}", GameUiPalette.ACCENT_WARN)
                }
                is DigEvent.BagBreak -> {
                    if (!reducedMotion) {
                        spawnBurst(cellCenterX(ev.h), cellCenterY(ev.v), 12, GameUiPalette.ACCENT_WARN)
                    }
                }
                is DigEvent.FireExplode -> {
                    if (!reducedMotion) {
                        spawnBurst(logicalToWorldX(ev.x.toFloat()) + TILE_PX * 0.5f, logicalToWorldY(ev.y.toFloat()) + TILE_PX * 0.5f, 8, GameUiPalette.ACCENT_WARN)
                    }
                }
                is DigEvent.EnemyKilled -> {
                    val wx = logicalToWorldX(ev.x.toFloat()) + TILE_PX * 0.5f
                    val wy = logicalToWorldY(ev.y.toFloat()) + TILE_PX * 0.5f
                    if (!reducedMotion) {
                        spawnBurst(wx, wy, 12, GameUiPalette.ACCENT_PRIMARY)
                    }
                    spawnPopup(wx, wy + 12f, "+${ev.points}", GameUiPalette.ACCENT_PRIMARY)
                }
                is DigEvent.EnemyEatenBonus -> {
                    val wx = logicalToWorldX(ev.x.toFloat()) + TILE_PX * 0.5f
                    val wy = logicalToWorldY(ev.y.toFloat()) + TILE_PX * 0.5f
                    if (!reducedMotion) {
                        spawnBurst(wx, wy, 12, GameUiPalette.ACCENT_PRIMARY)
                    }
                    spawnPopup(wx, wy + 12f, "+${ev.points}", GameUiPalette.ACCENT_PRIMARY)
                }
                is DigEvent.BonusActivated -> {
                    val wx = cellCenterX(DigConstants.MONSTER_SPAWN_H)
                    val wy = cellCenterY(DigConstants.MONSTER_SPAWN_V)
                    spawnPopup(wx - 24f, wy - 8f, "+1000 BONUS!", GameUiPalette.ACCENT_DANGER)
                }
                is DigEvent.ExtraLifeAwarded -> {
                    spawnPopup(BOARD_X + BOARD_W * 0.5f, BOARD_Y + BOARD_H - 28f, "1UP!", GameUiPalette.ACCENT_SUCCESS)
                }
                is DigEvent.PlayerDied -> {
                    if (!reducedMotion) {
                        spawnBurst(logicalToWorldX(ev.x.toFloat()) + TILE_PX * 0.5f, logicalToWorldY(ev.y.toFloat()) + TILE_PX * 0.5f, 16, GameUiPalette.ACCENT_DANGER)
                    }
                }
                else -> Unit
            }
        }
    }

    fun updateVfx(dt: Float, reducedMotion: Boolean) {
        lastDt = dt
        animClock += dt
        for (p in particles) {
            if (!p.active) continue
            p.life += dt
            if (p.life >= p.maxLife) {
                p.active = false
            } else if (!reducedMotion) {
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.vy -= 140f * dt
            }
        }
        for (pop in popups) {
            if (!pop.active) continue
            pop.life += dt
            if (pop.life >= pop.maxLife) {
                pop.active = false
            } else {
                pop.y += 28f * dt
            }
        }
    }

    fun render(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        sim: DigSimulation,
        renderAlpha: Float,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        reducedMotion: Boolean,
    ) {
        dirtMask.sync(sim.soilTheme, sim.tunnelField)

        // 1. Cover-aspect cavern backdrop (never pillarboxes on 20:9 displays)
        batch.begin()
        val bg = sprites.bgCavern
        if (bg != null) {
            val scale = max(worldW / bg.width.toFloat(), worldH / bg.height.toFloat())
            val drawW = bg.width * scale
            val drawH = bg.height * scale
            batch.setColor(0.95f, 0.95f, 0.95f, 1f)
            batch.draw(
                bg,
                leftX + (worldW - drawW) * 0.5f,
                bottomY + (worldH - drawH) * 0.5f,
                drawW,
                drawH,
            )
            batch.setColor(1f, 1f, 1f, 1f)
        }
        batch.end()

        // 2. Mine board frame & dark carved tunnel recess
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BOARD_BORDER_COLOR
        shapes.rect(BOARD_X - 3f, BOARD_Y - 3f, BOARD_W + 6f, BOARD_H + 6f)
        shapes.color = BOARD_RECESS_COLOR
        shapes.rect(BOARD_X, BOARD_Y, BOARD_W, BOARD_H)
        shapes.end()

        // 3. Dirt mask texture + Bonus Mode strobe + game entities
        batch.begin()
        batch.draw(dirtMask.texture, BOARD_X, BOARD_Y, BOARD_W, BOARD_H)

        // Emeralds
        val emeraldTex = sprites.emeraldGem
        if (emeraldTex != null) {
            val bob = if (reducedMotion) 0f else sin(animClock * 4f) * 1.4f
            for (v in 0 until DigConstants.MHEIGHT) {
                for (h in 0 until DigConstants.MWIDTH) {
                    if (sim.hasEmeraldAt(h, v)) {
                        drawCenteredSprite(batch, emeraldTex, cellCenterX(h), cellCenterY(v) + bob, 32f, 32f)
                    }
                }
            }
        }

        // Bonus cherry
        if (sim.bonusCherryVisible) {
            val cherryTex = sprites.bonusCherry
            if (cherryTex != null) {
                val pulse = if (reducedMotion) 1f else 1f + 0.08f * sin(animClock * 8f)
                drawCenteredSprite(
                    batch,
                    cherryTex,
                    cellCenterX(DigConstants.MONSTER_SPAWN_H),
                    cellCenterY(DigConstants.MONSTER_SPAWN_V),
                    36f * pulse,
                    36f * pulse,
                )
            }
        }

        // Bags & Broken Gold
        for (bag in sim.bags) {
            if (bag.state == BagState.GONE) continue
            val lx = lerp(bag.prevX.toFloat(), bag.x.toFloat(), renderAlpha)
            val ly = lerp(bag.prevY.toFloat(), bag.y.toFloat(), renderAlpha)
            val cx = logicalToWorldX(lx) + TILE_PX * 0.5f
            val cy = logicalToWorldY(ly) + TILE_PX * 0.5f

            when (bag.state) {
                BagState.INTACT -> {
                    sprites.bagIntact?.let { drawCenteredSprite(batch, it, cx, cy, 38f, 38f) }
                }
                BagState.WOBBLING -> {
                    val left = (bag.wt % 4) < 2
                    val tex = if (left) sprites.bagWobbleL else sprites.bagWobbleR
                    (tex ?: sprites.bagIntact)?.let { drawCenteredSprite(batch, it, cx, cy, 40f, 40f) }
                }
                BagState.FALLING -> {
                    (sprites.bagFalling ?: sprites.bagIntact)?.let {
                        drawCenteredSprite(batch, it, cx, cy, 34f, 44f)
                    }
                }
                BagState.BROKEN_GOLD -> {
                    val goldTex = sprites.goldNuggets
                    if (goldTex != null) {
                        val blinkOut = bag.gt > LevelCatalogApproxWarn(sim.level) && (bag.gt % 2 == 0)
                        if (!blinkOut) {
                            drawCenteredSprite(batch, goldTex, cx, cy - 2f, 40f, 34f)
                        }
                    }
                }
                BagState.GONE -> Unit
            }
        }

        // Enemies
        for (enemy in sim.enemies) {
            if (!enemy.active || !enemy.alive) continue
            val lx = lerp(enemy.prevX.toFloat(), enemy.x.toFloat(), renderAlpha)
            val ly = lerp(enemy.prevY.toFloat(), enemy.y.toFloat(), renderAlpha)
            val cx = logicalToWorldX(lx) + TILE_PX * 0.5f
            val cy = logicalToWorldY(ly) + TILE_PX * 0.5f

            val isSquashed = enemy.squashedByBagId >= 0
            val flipX = enemy.dir == Direction.RIGHT
            val phase = animClock * 6.5f + enemy.slot * 0.37f
            val frame2 = (phase.toInt() % 2) == 1
            val hop = if (reducedMotion || isSquashed) 0f else kotlin.math.abs(sin(phase * kotlin.math.PI).toFloat()) * 2.2f

            val tex: Texture? = when {
                isSquashed -> sprites.enemySquashed
                sim.bonusActive -> if (frame2) sprites.enemyScared2 else sprites.enemyScared1
                enemy.kind == EnemyKind.BURROWER -> if (frame2) sprites.burrower2 else sprites.burrower1
                else -> if (frame2) sprites.crawler2 else sprites.crawler1
            }
            if (tex != null) {
                val drawW = if (isSquashed) 44f else 40f
                val drawH = if (isSquashed) 24f else 40f
                drawOrientedSprite(batch, tex, cx, cy + hop, drawW, drawH, flipX = flipX, rotationDeg = 0f)
            }
        }

        // Player Excavator or Gravestone
        val p = sim.player
        val plx = lerp(p.prevX.toFloat(), p.x.toFloat(), renderAlpha)
        val ply = lerp(p.prevY.toFloat(), p.y.toFloat(), renderAlpha)
        val pcx = logicalToWorldX(plx) + TILE_PX * 0.5f
        val pcy = logicalToWorldY(ply) + TILE_PX * 0.5f

        if (sim.phase == GamePhase.PLAYER_DYING) {
            if (sim.deathStage == DeathStage.TOMBSTONE) {
                sprites.gravestoneRip?.let { drawCenteredSprite(batch, it, pcx, pcy, 38f, 42f) }
            } else {
                val blink = (sim.tickCount % 2L == 0L)
                val tex = if (blink) sprites.drillRigRecharging else sprites.drillRigCharged
                tex?.let { drawCenteredSprite(batch, it, pcx, pcy, 44f, 38f) }
            }
        } else if (p.alive) {
            val invBlink = p.invincibleTicks > 0 && ((animClock * 16f).toInt() % 2 == 0)
            if (!invBlink) {
                val isMoving = p.x != p.prevX || p.y != p.prevY
                if (isMoving) {
                    diggerMovePhase += lastDt * 12f
                }
                val fireReady = !sim.fireball.active && sim.fireRechargeRemaining == 0
                val treadFrame = (diggerMovePhase.toInt() % 2) == 1
                val rigTex = when {
                    fireReady && treadFrame -> sprites.drillRigTread2
                    fireReady -> sprites.drillRigCharged
                    treadFrame -> sprites.drillRigRechargingTread2 ?: sprites.drillRigRecharging
                    else -> sprites.drillRigRecharging
                }
                if (rigTex != null) {
                    var flipX = false
                    var rot = 0f
                    when (p.dir) {
                        Direction.RIGHT, Direction.NONE -> Unit
                        Direction.LEFT -> flipX = true
                        Direction.UP -> rot = 90f
                        Direction.DOWN -> rot = -90f
                    }
                    val rumble = if (isMoving && !reducedMotion) {
                        0.6f * sin(diggerMovePhase * 3.14f)
                    } else {
                        0f
                    }
                    val drawX = pcx + if (p.dir.isVertical()) rumble else 0f
                    val drawY = pcy + if (p.dir.isVertical()) 0f else rumble
                    drawOrientedSprite(batch, rigTex, drawX, drawY, 44f, 36f, flipX = flipX, rotationDeg = rot)
                }
            }
        }

        // Fireball / Explosion
        if (sim.fireball.active) {
            val fb = sim.fireball
            val flx = lerp(fb.prevX.toFloat(), fb.x.toFloat(), renderAlpha)
            val fly = lerp(fb.prevY.toFloat(), fb.y.toFloat(), renderAlpha)
            val fcx = logicalToWorldX(flx) + TILE_PX * 0.5f
            val fcy = logicalToWorldY(fly) + TILE_PX * 0.5f

            if (fb.exploding) {
                sprites.explosion1?.let {
                    val scale = 0.7f + fb.expsn * 0.18f
                    drawCenteredSprite(batch, it, fcx, fcy, 38f * scale, 38f * scale)
                }
            } else {
                val fTex = if (((animClock * 18f).toInt() % 2) == 0) sprites.fireball1 else sprites.fireball2
                fTex?.let {
                    drawOrientedSprite(batch, it, fcx, fcy, 28f, 28f, flipX = false, rotationDeg = animClock * 360f)
                }
            }
        }
        batch.end()

        // 4. Bonus Mode strobe overlay + pooled particles
        val strobeActive = sim.bonusActive &&
            (sim.startBonusTimeLeft > 0 || (sim.bonusTimeLeft in 1..19)) &&
            !reducedMotion
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        if (strobeActive && ((animClock * 12f).toInt() % 2 == 0)) {
            shapes.setColor(0.13f, 0.83f, 0.93f, 0.12f)
            shapes.rect(BOARD_X, BOARD_Y, BOARD_W, BOARD_H)
        }
        for (part in particles) {
            if (!part.active) continue
            val alpha = (1f - part.life / part.maxLife).coerceIn(0f, 1f)
            scratchColor.set(part.color.r, part.color.g, part.color.b, alpha)
            shapes.color = scratchColor
            shapes.circle(part.x, part.y, part.size * alpha, 8)
        }
        shapes.end()

        // 5. Floating score popups
        batch.begin()
        for (pop in popups) {
            if (!pop.active) continue
            val alpha = (1f - pop.life / pop.maxLife).coerceIn(0f, 1f)
            scratchColor.set(pop.color.r, pop.color.g, pop.color.b, alpha)
            GameUiPrimitives.drawCenteredText(batch, font, layout, pop.text, pop.x, pop.y, 0.36f, scratchColor)
        }
        batch.end()
    }

    private fun LevelCatalogApproxWarn(level: Int): Int =
        (150 - level.coerceIn(1, 10) * 10) - 20

    private fun spawnBurst(wx: Float, wy: Float, count: Int, baseColor: Color) {
        var spawned = 0
        for (p in particles) {
            if (p.active) continue
            p.active = true
            p.x = wx
            p.y = wy
            p.vx = (rng.nextFloat() * 2f - 1f) * 120f
            p.vy = rng.nextFloat() * 140f + 20f
            p.life = 0f
            p.maxLife = 0.25f + rng.nextFloat() * 0.25f
            p.size = 3f + rng.nextFloat() * 3f
            p.color.set(baseColor)
            spawned++
            if (spawned >= count) break
        }
    }

    private fun spawnPopup(wx: Float, wy: Float, text: String, color: Color) {
        for (pop in popups) {
            if (!pop.active) {
                pop.active = true
                pop.x = wx
                pop.y = wy
                pop.life = 0f
                pop.maxLife = 0.85f
                pop.text = text
                pop.color.set(color)
                return
            }
        }
    }

    private fun drawCenteredSprite(
        batch: SpriteBatch,
        tex: Texture,
        cx: Float,
        cy: Float,
        boxW: Float,
        boxH: Float,
    ) {
        val aspect = tex.width.toFloat() / tex.height.toFloat().coerceAtLeast(1f)
        val drawW: Float
        val drawH: Float
        if (boxW / boxH > aspect) {
            drawH = boxH
            drawW = boxH * aspect
        } else {
            drawW = boxW
            drawH = boxW / aspect
        }
        batch.draw(tex, cx - drawW * 0.5f, cy - drawH * 0.5f, drawW, drawH)
    }

    private fun drawOrientedSprite(
        batch: SpriteBatch,
        tex: Texture,
        cx: Float,
        cy: Float,
        boxW: Float,
        boxH: Float,
        flipX: Boolean,
        rotationDeg: Float,
    ) {
        val aspect = tex.width.toFloat() / tex.height.toFloat().coerceAtLeast(1f)
        val drawW: Float
        val drawH: Float
        if (boxW / boxH > aspect) {
            drawH = boxH
            drawW = boxH * aspect
        } else {
            drawW = boxW
            drawH = boxW / aspect
        }
        batch.draw(
            tex,
            cx - drawW * 0.5f,
            cy - drawH * 0.5f,
            drawW * 0.5f,
            drawH * 0.5f,
            drawW,
            drawH,
            1f,
            1f,
            rotationDeg,
            0,
            0,
            tex.width,
            tex.height,
            flipX,
            false,
        )
    }

    private fun lerp(a: Float, b: Float, alpha: Float): Float = a + (b - a) * alpha

    fun dispose() {
        dirtMask.dispose()
    }

    companion object {
        const val WORLD_W: Float = 960f
        const val WORLD_H: Float = 540f
        const val HUD_HEIGHT: Float = 52f

        const val TILE_PX: Float = 46f
        const val BOARD_W: Float = DigConstants.MWIDTH * TILE_PX // 690
        const val BOARD_H: Float = DigConstants.MHEIGHT * TILE_PX // 460
        const val BOARD_X: Float = 135f
        const val BOARD_Y: Float = 14f

        private const val MAX_PARTICLES = 64
        private const val MAX_POPUPS = 16

        private val BOARD_BORDER_COLOR = Color(0.17f, 0.23f, 0.36f, 0.95f)
        private val BOARD_RECESS_COLOR = Color(0.04f, 0.06f, 0.12f, 0.90f)

        fun logicalToWorldX(lx: Float): Float =
            BOARD_X + (lx / DigConstants.CELL_W.toFloat()) * TILE_PX

        fun logicalToWorldY(ly: Float): Float =
            BOARD_Y + ((DigConstants.MHEIGHT - 1).toFloat() - ly / DigConstants.CELL_H.toFloat()) * TILE_PX

        fun cellCenterX(h: Int): Float = BOARD_X + (h + 0.5f) * TILE_PX
        fun cellCenterY(v: Int): Float = BOARD_Y + ((DigConstants.MHEIGHT - 1 - v) + 0.5f) * TILE_PX
    }
}
