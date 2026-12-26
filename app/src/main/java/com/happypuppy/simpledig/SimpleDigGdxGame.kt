package com.happypuppy.simpledig

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.happypuppy.simpledig.audio.DigAudioController
import com.happypuppy.simpledig.data.GameRepository
import com.happypuppy.simpledig.data.GameSettings
import com.happypuppy.simpledig.input.DigInputController
import com.happypuppy.simpledig.render.DigRenderer
import com.happypuppy.simpledig.render.DigSprites
import com.happypuppy.simpledig.sim.DigEngine
import com.happypuppy.simpledig.sim.DigEvent
import com.happypuppy.simpledig.sim.DigSimulation
import com.happypuppy.simpledig.sim.GamePhase
import com.happypuppy.simpledig.ui.ActiveSheet
import com.happypuppy.simpledig.ui.AppBuildInfo
import com.happypuppy.simpledig.ui.DigHudAndModals
import com.happypuppy.simpledig.ui.GameUiPalette
import com.happypuppy.simpledig.ui.SafeAreaInsets
import com.happypuppy.simpledig.ui.SafeAreaInsetsHolder
import com.happypuppy.simpledig.ui.StartupSplashController

class SimpleDigGdxGame(
    private val buildInfo: AppBuildInfo,
    private val onRateApp: () -> Unit = {},
    private val onOpenPrivacyPolicy: () -> Unit = {},
    private val onFirstFrameRendered: () -> Unit = {},
    private val safeAreaInsetsHolder: SafeAreaInsetsHolder = SafeAreaInsetsHolder(),
) : ApplicationAdapter() {

    private lateinit var camera: OrthographicCamera
    private lateinit var viewport: ExtendViewport
    private lateinit var shapes: ShapeRenderer
    private lateinit var batch: SpriteBatch
    private lateinit var font: BitmapFont
    private lateinit var layout: GlyphLayout

    private lateinit var repository: GameRepository
    private lateinit var simulation: DigSimulation
    private lateinit var engine: DigEngine
    private lateinit var sprites: DigSprites
    private lateinit var renderer: DigRenderer
    private lateinit var audio: DigAudioController
    private lateinit var hudAndModals: DigHudAndModals
    private lateinit var inputController: DigInputController

    private val startupSplash = StartupSplashController()
    private val frameEvents = ArrayList<DigEvent>(16)
    private val shakeOffset = FloatArray(2)
    private var visibleLeftX = 0f
    private var visibleBottomY = 0f
    private var savedBestScore = 0
    private var highScoreDirty = false
    private var lastObservedPhase = GamePhase.READY
    private var lastInsetLeftPx = -1
    private var lastInsetTopPx = -1
    private var lastInsetRightPx = -1
    private var lastInsetBottomPx = -1
    private var systemReducedMotion = buildInfo.systemReducedMotion
    private var firstFrameNotified = false

    override fun create() {
        camera = OrthographicCamera()
        viewport = ExtendViewport(DigRenderer.WORLD_W, DigRenderer.WORLD_H, camera)

        shapes = ShapeRenderer()
        batch = SpriteBatch()
        val fontFile = Gdx.files.internal("fonts/arcade_ui.fnt")
        font = if (fontFile.exists()) {
            BitmapFont(fontFile).apply {
                region.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                setFixedWidthGlyphs("0123456789")
            }
        } else {
            BitmapFont().apply {
                region.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                setFixedWidthGlyphs("0123456789")
            }
        }
        layout = GlyphLayout()

        repository = GameRepository()
        savedBestScore = repository.loadHighScore()
        val savedSettings = repository.loadSettings()
        systemReducedMotion = buildInfo.systemReducedMotionProvider()

        simulation = DigSimulation(initialHighScore = savedBestScore)
        engine = DigEngine(simulation)
        sprites = DigSprites()
        renderer = DigRenderer(sprites)
        audio = DigAudioController().apply {
            load()
            soundEnabled = savedSettings.soundEnabled
            musicEnabled = savedSettings.musicEnabled
            hapticsEnabled = savedSettings.hapticsEnabled
            reducedMotion = savedSettings.reducedMotion || systemReducedMotion
        }

        hudAndModals = DigHudAndModals(
            buildInfo = buildInfo,
            onStartGame = {
                inputController.clearActivePointers()
                engine.resetTiming()
                simulation.startNewGame()
            },
            onResumeGame = {
                inputController.clearActivePointers()
                simulation.resumeGame()
            },
            onPauseGame = {
                inputController.clearActivePointers()
                simulation.pauseGame()
                flushHighScoreIfDirty()
                audio.stopAll()
            },
            onRestartGame = {
                flushHighScoreIfDirty()
                inputController.clearActivePointers()
                engine.resetTiming()
                simulation.startNewGame()
            },
            onReturnToTitle = {
                flushHighScoreIfDirty()
                inputController.clearActivePointers()
                engine.resetTiming()
                simulation.returnToTitle()
                audio.stopAll()
            },
            onUpdateSettings = { next -> applySettings(next) },
            onResetHighScore = {
                savedBestScore = 0
                highScoreDirty = false
                repository.saveHighScore(0)
                simulation.resetHighScore()
            },
            onRateApp = onRateApp,
            onOpenPrivacyPolicy = onOpenPrivacyPolicy,
            onUiClick = { audio.playUiClick() },
        ).apply {
            settings = savedSettings
        }

        inputController = DigInputController(
            viewport = viewport,
            sim = simulation,
            ui = hudAndModals,
            startupSplash = startupSplash,
            onBackPressed = { handleBackNavigation() },
            onSplashSkipped = { audio.playUiClick() },
        ).apply {
            controlMode = hudAndModals.settings.controlMode
        }

        applyEdgeToEdgeViewport(Gdx.graphics.width, Gdx.graphics.height)

        Gdx.input.setCatchKey(Input.Keys.BACK, true)
        Gdx.input.setCatchKey(Input.Keys.UP, true)
        Gdx.input.setCatchKey(Input.Keys.DOWN, true)
        Gdx.input.setCatchKey(Input.Keys.LEFT, true)
        Gdx.input.setCatchKey(Input.Keys.RIGHT, true)
        Gdx.input.setCatchKey(Input.Keys.SPACE, true)
        Gdx.input.setCatchKey(Input.Keys.ENTER, true)
        Gdx.input.inputProcessor = inputController
    }

    private fun applySettings(next: GameSettings) {
        repository.saveSettings(next)
        audio.soundEnabled = next.soundEnabled
        audio.musicEnabled = next.musicEnabled
        audio.hapticsEnabled = next.hapticsEnabled
        audio.reducedMotion = next.reducedMotion || systemReducedMotion
        inputController.controlMode = next.controlMode
    }

    private fun flushHighScoreIfDirty() {
        if (highScoreDirty) {
            highScoreDirty = false
            repository.saveHighScore(savedBestScore)
        }
    }

    private fun handleBackNavigation() {
        when (hudAndModals.activeSheet) {
            ActiveSheet.CONFIRM_RESET_BEST, ActiveSheet.ABOUT, ActiveSheet.SETTINGS -> {
                hudAndModals.closeSheet()
                return
            }
            ActiveSheet.NONE -> Unit
        }
        when (simulation.phase) {
            GamePhase.PLAYING, GamePhase.PLAYER_DYING -> {
                inputController.clearActivePointers()
                simulation.pauseGame()
                flushHighScoreIfDirty()
                audio.stopAll()
            }
            GamePhase.PAUSED -> {
                inputController.clearActivePointers()
                simulation.resumeGame()
            }
            else -> Unit
        }
    }

    private fun applyEdgeToEdgeViewport(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        viewport.update(width, height, false)
        val extraW = (viewport.worldWidth - DigRenderer.WORLD_W).coerceAtLeast(0f)
        val extraH = (viewport.worldHeight - DigRenderer.WORLD_H).coerceAtLeast(0f)
        visibleLeftX = -extraW * 0.5f
        visibleBottomY = -extraH * 0.5f
        camera.position.set(
            DigRenderer.WORLD_W * 0.5f,
            DigRenderer.WORLD_H * 0.5f,
            0f,
        )
        camera.update()
        applySafeAreaInsets(force = true)
    }

    private fun applySafeAreaInsets(force: Boolean = false) {
        val leftPx = safeAreaInsetsHolder.leftPx
        val topPx = safeAreaInsetsHolder.topPx
        val rightPx = safeAreaInsetsHolder.rightPx
        val bottomPx = safeAreaInsetsHolder.bottomPx
        if (!force &&
            leftPx == lastInsetLeftPx &&
            topPx == lastInsetTopPx &&
            rightPx == lastInsetRightPx &&
            bottomPx == lastInsetBottomPx
        ) {
            return
        }
        lastInsetLeftPx = leftPx
        lastInsetTopPx = topPx
        lastInsetRightPx = rightPx
        lastInsetBottomPx = bottomPx

        val screenW = Gdx.graphics.width.coerceAtLeast(1).toFloat()
        val screenH = Gdx.graphics.height.coerceAtLeast(1).toFloat()
        val worldPerPxX = viewport.worldWidth / screenW
        val worldPerPxY = viewport.worldHeight / screenH
        val safeInsets = SafeAreaInsets(
            left = leftPx * worldPerPxX,
            top = topPx * worldPerPxY,
            right = rightPx * worldPerPxX,
            bottom = bottomPx * worldPerPxY,
        )
        hudAndModals.updateViewportBounds(
            visibleLeftX = visibleLeftX,
            visibleBottomY = visibleBottomY,
            worldW = viewport.worldWidth,
            worldH = viewport.worldHeight,
            safeAreaInsets = safeInsets,
        )
        inputController.updateViewportBounds(
            leftX = visibleLeftX,
            worldW = viewport.worldWidth,
            bottomY = visibleBottomY,
            worldH = viewport.worldHeight,
            safeInsets = safeInsets,
        )
    }

    override fun resize(width: Int, height: Int) {
        applyEdgeToEdgeViewport(width, height)
    }

    override fun render() {
        applySafeAreaInsets()
        val rawDt = Gdx.graphics.deltaTime.coerceIn(0f, 0.05f)
        val effectiveReducedMotion = hudAndModals.settings.reducedMotion || systemReducedMotion

        if (startupSplash.isActive) {
            startupSplash.step(rawDt, effectiveReducedMotion)
            frameEvents.clear()
        } else {
            if (!hudAndModals.hasModalOpen) {
                engine.update(rawDt)
            }
            frameEvents.clear()
            simulation.drainEvents(frameEvents)
            if (frameEvents.isNotEmpty()) {
                audio.handleEvents(frameEvents)
                renderer.emitFromEvents(frameEvents, effectiveReducedMotion)
            }
        }
        audio.updateMusicForState(
            phase = simulation.phase,
            bonusActive = simulation.bonusActive,
            startBonusTimeLeft = simulation.startBonusTimeLeft,
            modalOpen = hudAndModals.hasModalOpen || startupSplash.isActive,
        )

        if (simulation.highScore > savedBestScore) {
            savedBestScore = simulation.highScore
            highScoreDirty = true
        }
        val currentPhase = simulation.phase
        if (currentPhase != lastObservedPhase) {
            lastObservedPhase = currentPhase
            if (currentPhase != GamePhase.PLAYING) {
                flushHighScoreIfDirty()
            }
        }

        if (!startupSplash.isActive) {
            renderer.updateVfx(rawDt, effectiveReducedMotion)
            audio.updateShake(rawDt, shakeOffset)
        }

        camera.position.set(
            DigRenderer.WORLD_W * 0.5f + shakeOffset[0],
            DigRenderer.WORLD_H * 0.5f + shakeOffset[1],
            0f,
        )
        camera.update()

        Gdx.gl.glClearColor(
            GameUiPalette.BG_CANVAS.r,
            GameUiPalette.BG_CANVAS.g,
            GameUiPalette.BG_CANVAS.b,
            1f,
        )
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        shapes.projectionMatrix = camera.combined
        batch.projectionMatrix = camera.combined

        if (!startupSplash.isActive || startupSplash.isRevealingUnderlying) {
            renderer.render(
                shapes = shapes,
                batch = batch,
                font = font,
                layout = layout,
                sim = simulation,
                renderAlpha = engine.renderAlpha,
                leftX = visibleLeftX,
                bottomY = visibleBottomY,
                worldW = viewport.worldWidth,
                worldH = viewport.worldHeight,
                reducedMotion = effectiveReducedMotion,
            )

            val snap = simulation.hudSnapshot()
            inputController.renderTouchControlsOverlay(shapes, batch, font, layout, snap)

            // Reset camera shake before HUD/modals so UI never wobbles
            camera.position.set(DigRenderer.WORLD_W * 0.5f, DigRenderer.WORLD_H * 0.5f, 0f)
            camera.update()
            shapes.projectionMatrix = camera.combined
            batch.projectionMatrix = camera.combined

            hudAndModals.render(shapes, batch, font, layout, snap)
        }

        if (startupSplash.isActive) {
            camera.position.set(DigRenderer.WORLD_W * 0.5f, DigRenderer.WORLD_H * 0.5f, 0f)
            camera.update()
            shapes.projectionMatrix = camera.combined
            batch.projectionMatrix = camera.combined

            hudAndModals.renderStartupSplash(
                shapes = shapes,
                batch = batch,
                font = font,
                layout = layout,
                backdropAlpha = startupSplash.backdropAlpha,
                contentAlpha = startupSplash.contentAlpha,
                contentScale = startupSplash.contentScale,
                progress = startupSplash.progress,
            )
        }

        if (!firstFrameNotified) {
            firstFrameNotified = true
            onFirstFrameRendered()
        }
    }

    override fun pause() {
        inputController.clearActivePointers()
        if (simulation.phase == GamePhase.PLAYING || simulation.phase == GamePhase.PLAYER_DYING) {
            simulation.pauseGame()
        }
        flushHighScoreIfDirty()
        audio.stopAll()
    }

    override fun resume() {
        systemReducedMotion = buildInfo.systemReducedMotionProvider()
        audio.reducedMotion = hudAndModals.settings.reducedMotion || systemReducedMotion
    }

    override fun dispose() {
        flushHighScoreIfDirty()
        shapes.dispose()
        batch.dispose()
        font.dispose()
        sprites.dispose()
        renderer.dispose()
        audio.dispose()
        hudAndModals.dispose()
    }

    companion object {
        fun playStoreMarketUri(packageName: String): String =
            "market://details?id=$packageName"

        fun playStoreWebUrl(packageName: String): String =
            "https://play.google.com/store/apps/details?id=$packageName"

        const val PRIVACY_POLICY_URL: String =
            "https://guyguy2.github.io/SimpleDig/privacy.html"
    }
}
