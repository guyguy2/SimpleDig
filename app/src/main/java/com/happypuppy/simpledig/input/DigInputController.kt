package com.happypuppy.simpledig.input

import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.happypuppy.simpledig.render.DigRenderer
import com.happypuppy.simpledig.sim.ControlMode
import com.happypuppy.simpledig.sim.DigSimulation
import com.happypuppy.simpledig.sim.Direction
import com.happypuppy.simpledig.sim.GamePhase
import com.happypuppy.simpledig.sim.HudSnapshot
import com.happypuppy.simpledig.ui.DigHudAndModals
import com.happypuppy.simpledig.ui.DigUiIcons
import com.happypuppy.simpledig.ui.DigUiLayout
import com.happypuppy.simpledig.ui.GameUiPalette
import com.happypuppy.simpledig.ui.GameUiPrimitives
import com.happypuppy.simpledig.ui.SafeAreaInsets
import com.happypuppy.simpledig.ui.StartupSplashController
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Multi-touch pointer-isolated input controller supporting:
 * - Arcade Pad (left-gutter 4-way D-Pad + right-gutter Fire button with live recharge arc)
 * - Swipe + Fire (swipe anywhere left/center to queue turns + right-gutter Fire button)
 * - Hardware keyboard (Arrows/WASD move, Space/F1 fire, P/Esc/Back pause)
 */
class DigInputController(
    private val viewport: ExtendViewport,
    private val sim: DigSimulation,
    private val ui: DigHudAndModals,
    private val startupSplash: StartupSplashController,
    private val onBackPressed: () -> Unit,
    private val onSplashSkipped: () -> Unit = {},
) : InputAdapter() {

    var controlMode: ControlMode = ControlMode.ARCADE_PAD

    private val scratchVec = Vector2()

    private var visibleLeftX = 0f
    private var visibleWorldW = DigRenderer.WORLD_W

    private var dpadCenterX = 68f
    private var dpadCenterY = 216f
    private var fireCenterX = 892f
    private var fireCenterY = 216f

    private var dpadPointerId: Int = -1
    private var firePointerId: Int = -1
    private var swipePointerId: Int = -1
    private var swipeAnchorX: Float = 0f
    private var swipeAnchorY: Float = 0f

    private var currentTouchDir: Direction = Direction.NONE
    private var firePressed: Boolean = false
    private val heldKeys = HashSet<Int>(8)

    fun updateViewportBounds(
        leftX: Float,
        worldW: Float,
        bottomY: Float = 0f,
        worldH: Float = DigRenderer.WORLD_H,
        safeInsets: SafeAreaInsets = SafeAreaInsets.ZERO,
    ) {
        visibleLeftX = leftX
        visibleWorldW = worldW

        val centers = DigUiLayout.GutterControls.computeCenters(
            leftX = leftX,
            worldW = worldW,
            bottomY = bottomY,
            worldH = worldH,
            safeInsets = safeInsets,
        )
        dpadCenterX = centers.dpadCenterX
        dpadCenterY = centers.dpadCenterY
        fireCenterX = centers.fireCenterX
        fireCenterY = centers.fireCenterY
    }

    fun clearActivePointers() {
        dpadPointerId = -1
        firePointerId = -1
        swipePointerId = -1
        currentTouchDir = Direction.NONE
        firePressed = false
        heldKeys.clear()
        sim.setMoveInput(Direction.NONE)
    }

    override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        if (startupSplash.isActive) {
            if (startupSplash.skip()) {
                onSplashSkipped()
            }
            return true
        }
        unproject(screenX, screenY)
        val wx = scratchVec.x
        val wy = scratchVec.y

        if (ui.hasModalOpen || sim.phase != GamePhase.PLAYING) {
            return ui.handleTouchDown(wx, wy, sim.phase)
        }
        if (ui.handleTouchDown(wx, wy, sim.phase)) {
            return true
        }

        // Right-gutter FIRE button (always active in both modes)
        if (firePointerId == -1 && isInsideFireButton(wx, wy)) {
            firePointerId = pointer
            firePressed = true
            sim.requestFire()
            return true
        }

        if (controlMode == ControlMode.ARCADE_PAD) {
            if (dpadPointerId == -1 && wx < DigRenderer.BOARD_X + 24f) {
                dpadPointerId = pointer
                updateDpadDirection(wx, wy)
                return true
            }
        } else {
            if (swipePointerId == -1 && wx < DigRenderer.BOARD_X + DigRenderer.BOARD_W) {
                swipePointerId = pointer
                swipeAnchorX = wx
                swipeAnchorY = wy
                return true
            }
        }
        return false
    }

    override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
        if (startupSplash.isActive) return true
        if (ui.hasModalOpen || sim.phase != GamePhase.PLAYING) return false
        unproject(screenX, screenY)
        val wx = scratchVec.x
        val wy = scratchVec.y

        if (pointer == dpadPointerId) {
            updateDpadDirection(wx, wy)
            return true
        }
        if (pointer == swipePointerId) {
            val dx = wx - swipeAnchorX
            val dy = wy - swipeAnchorY
            if (hypot(dx, dy) >= SWIPE_THRESHOLD) {
                val dir = if (abs(dx) >= abs(dy)) {
                    if (dx > 0f) Direction.RIGHT else Direction.LEFT
                } else {
                    // World coordinates are Y-up; simulation is Y-down
                    if (dy > 0f) Direction.UP else Direction.DOWN
                }
                currentTouchDir = dir
                sim.setMoveInput(dir)
                swipeAnchorX = wx
                swipeAnchorY = wy
            }
            return true
        }
        return false
    }

    override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        if (startupSplash.isActive) return true
        if (pointer == firePointerId) {
            firePointerId = -1
            firePressed = false
            return true
        }
        if (pointer == dpadPointerId) {
            dpadPointerId = -1
            currentTouchDir = Direction.NONE
            syncKeyboardOrNone()
            return true
        }
        if (pointer == swipePointerId) {
            swipePointerId = -1
            return true
        }
        return false
    }

    override fun touchCancelled(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean =
        touchUp(screenX, screenY, pointer, button)

    override fun keyDown(keycode: Int): Boolean {
        if (startupSplash.isActive) {
            if (keycode == Input.Keys.BACK || keycode == Input.Keys.ESCAPE) {
                return false
            }
            if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE || keycode == Input.Keys.DPAD_CENTER) {
                if (startupSplash.skip()) {
                    onSplashSkipped()
                }
            }
            return true
        }
        if (keycode == Input.Keys.BACK || keycode == Input.Keys.ESCAPE || keycode == Input.Keys.P) {
            onBackPressed()
            return true
        }
        if (ui.hasModalOpen || sim.phase != GamePhase.PLAYING) return false

        when (keycode) {
            Input.Keys.SPACE, Input.Keys.F1, Input.Keys.ENTER -> {
                sim.requestFire()
                return true
            }
            Input.Keys.RIGHT, Input.Keys.D, Input.Keys.DPAD_RIGHT -> {
                heldKeys.add(keycode)
                sim.setMoveInput(Direction.RIGHT)
                return true
            }
            Input.Keys.LEFT, Input.Keys.A, Input.Keys.DPAD_LEFT -> {
                heldKeys.add(keycode)
                sim.setMoveInput(Direction.LEFT)
                return true
            }
            Input.Keys.UP, Input.Keys.W, Input.Keys.DPAD_UP -> {
                heldKeys.add(keycode)
                sim.setMoveInput(Direction.UP)
                return true
            }
            Input.Keys.DOWN, Input.Keys.S, Input.Keys.DPAD_DOWN -> {
                heldKeys.add(keycode)
                sim.setMoveInput(Direction.DOWN)
                return true
            }
        }
        return false
    }

    override fun keyUp(keycode: Int): Boolean {
        if (startupSplash.isActive) return true
        if (heldKeys.remove(keycode)) {
            syncKeyboardOrNone()
            return true
        }
        return false
    }

    private fun syncKeyboardOrNone() {
        if (dpadPointerId != -1) return
        val dir = when {
            Input.Keys.RIGHT in heldKeys || Input.Keys.D in heldKeys || Input.Keys.DPAD_RIGHT in heldKeys -> Direction.RIGHT
            Input.Keys.LEFT in heldKeys || Input.Keys.A in heldKeys || Input.Keys.DPAD_LEFT in heldKeys -> Direction.LEFT
            Input.Keys.UP in heldKeys || Input.Keys.W in heldKeys || Input.Keys.DPAD_UP in heldKeys -> Direction.UP
            Input.Keys.DOWN in heldKeys || Input.Keys.S in heldKeys || Input.Keys.DPAD_DOWN in heldKeys -> Direction.DOWN
            else -> Direction.NONE
        }
        sim.setMoveInput(dir)
    }

    private fun updateDpadDirection(wx: Float, wy: Float) {
        val dx = wx - dpadCenterX
        val dy = wy - dpadCenterY
        if (hypot(dx, dy) < DPAD_DEADZONE) {
            currentTouchDir = Direction.NONE
            sim.setMoveInput(Direction.NONE)
            return
        }
        val dir = if (abs(dx) >= abs(dy)) {
            if (dx > 0f) Direction.RIGHT else Direction.LEFT
        } else {
            if (dy > 0f) Direction.UP else Direction.DOWN
        }
        currentTouchDir = dir
        sim.setMoveInput(dir)
    }

    private fun isInsideFireButton(wx: Float, wy: Float): Boolean =
        hypot(wx - fireCenterX, wy - fireCenterY) <= FIRE_HIT_RADIUS

    private fun unproject(screenX: Int, screenY: Int) {
        scratchVec.set(screenX.toFloat(), screenY.toFloat())
        viewport.unproject(scratchVec)
    }

    fun renderTouchControlsOverlay(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        snap: HudSnapshot = sim.hudSnapshot(),
    ) {
        if (ui.hasModalOpen || sim.phase != GamePhase.PLAYING) return

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        if (controlMode == ControlMode.ARCADE_PAD) {
            // Left-gutter D-Pad base + 4 highlighted arms
            shapes.color = PAD_BASE_COLOR
            shapes.circle(dpadCenterX, dpadCenterY, DPAD_RADIUS, 28)

            val armLen = 28f
            val armThick = 24f
            // UP
            shapes.color = if (currentTouchDir == Direction.UP) GameUiPalette.ACCENT_PRIMARY else PAD_ARM_COLOR
            shapes.rect(dpadCenterX - armThick * 0.5f, dpadCenterY + 14f, armThick, armLen)
            // DOWN
            shapes.color = if (currentTouchDir == Direction.DOWN) GameUiPalette.ACCENT_PRIMARY else PAD_ARM_COLOR
            shapes.rect(dpadCenterX - armThick * 0.5f, dpadCenterY - 14f - armLen, armThick, armLen)
            // LEFT
            shapes.color = if (currentTouchDir == Direction.LEFT) GameUiPalette.ACCENT_PRIMARY else PAD_ARM_COLOR
            shapes.rect(dpadCenterX - 14f - armLen, dpadCenterY - armThick * 0.5f, armLen, armThick)
            // RIGHT
            shapes.color = if (currentTouchDir == Direction.RIGHT) GameUiPalette.ACCENT_PRIMARY else PAD_ARM_COLOR
            shapes.rect(dpadCenterX + 14f, dpadCenterY - armThick * 0.5f, armLen, armThick)

            // Crisp directional arrow glyphs on the 4 D-pad arms
            val arrowIdle = GameUiPalette.TEXT_PRIMARY
            val arrowActive = GameUiPalette.BG_CANVAS
            DigUiIcons.drawDirectionTriangle(
                shapes, dpadCenterX, dpadCenterY + 28f, 0f, 1f,
                if (currentTouchDir == Direction.UP) arrowActive else arrowIdle,
            )
            DigUiIcons.drawDirectionTriangle(
                shapes, dpadCenterX, dpadCenterY - 28f, 0f, -1f,
                if (currentTouchDir == Direction.DOWN) arrowActive else arrowIdle,
            )
            DigUiIcons.drawDirectionTriangle(
                shapes, dpadCenterX - 28f, dpadCenterY, -1f, 0f,
                if (currentTouchDir == Direction.LEFT) arrowActive else arrowIdle,
            )
            DigUiIcons.drawDirectionTriangle(
                shapes, dpadCenterX + 28f, dpadCenterY, 1f, 0f,
                if (currentTouchDir == Direction.RIGHT) arrowActive else arrowIdle,
            )

            shapes.color = PAD_CENTER_COLOR
            shapes.circle(dpadCenterX, dpadCenterY, 12f, 16)
        }

        // Right-gutter FIRE button + circular recharge progress arc
        shapes.color = PAD_BASE_COLOR
        shapes.circle(fireCenterX, fireCenterY, FIRE_OUTER_RADIUS, 32)
        if (snap.fireRechargeProgress > 0.01f) {
            shapes.color = if (snap.fireReady) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.ACCENT_WARN
            val sweepDeg = 360f * snap.fireRechargeProgress
            shapes.arc(fireCenterX, fireCenterY, FIRE_OUTER_RADIUS - 2f, 90f, -sweepDeg, 32)
        }
        shapes.color = when {
            firePressed -> GameUiPalette.ACCENT_WARN
            snap.fireReady -> FIRE_READY_FILL
            else -> PAD_ARM_COLOR
        }
        shapes.circle(fireCenterX, fireCenterY, FIRE_INNER_RADIUS, 28)

        val iconOuterColor = when {
            firePressed -> GameUiPalette.BG_CANVAS
            snap.fireReady -> FIRE_ICON_READY_COLOR
            else -> GameUiPalette.TEXT_SECONDARY
        }
        val iconCoreColor = when {
            firePressed -> GameUiPalette.TEXT_PRIMARY
            snap.fireReady -> GameUiPalette.TEXT_PRIMARY
            else -> PAD_ARM_COLOR
        }
        DigUiIcons.drawFireballIcon(
            shapes,
            fireCenterX,
            fireCenterY,
            color = iconOuterColor,
            coreColor = iconCoreColor,
            scale = DigUiLayout.FireButton.ICON_SCALE,
        )
        shapes.end()
    }

    companion object {
        private const val DPAD_RADIUS = 56f
        private const val DPAD_DEADZONE = 12f
        private const val FIRE_OUTER_RADIUS = DigUiLayout.FireButton.OUTER_RADIUS
        private const val FIRE_INNER_RADIUS = DigUiLayout.FireButton.INNER_RADIUS
        private const val FIRE_HIT_RADIUS = DigUiLayout.FireButton.HIT_RADIUS
        private const val SWIPE_THRESHOLD = 18f

        private val PAD_BASE_COLOR = Color(0.067f, 0.094f, 0.173f, 0.78f)
        private val PAD_ARM_COLOR = Color(0.169f, 0.227f, 0.361f, 0.90f)
        private val PAD_CENTER_COLOR = Color(0.094f, 0.133f, 0.239f, 0.95f)
        private val FIRE_READY_FILL = Color(0.08f, 0.38f, 0.46f, 0.92f)
        private val FIRE_ICON_READY_COLOR = Color.valueOf("FBBF24")
    }
}
