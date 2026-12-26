package com.happypuppy.simpledig.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.simpledig.data.GameSettings
import com.happypuppy.simpledig.render.DigRenderer
import com.happypuppy.simpledig.sim.ControlMode
import com.happypuppy.simpledig.sim.DigConstants
import com.happypuppy.simpledig.sim.GamePhase
import com.happypuppy.simpledig.sim.HudSnapshot

data class AppBuildInfo(
    val versionName: String,
    val versionCode: Long,
    val systemReducedMotion: Boolean = false,
    val systemReducedMotionProvider: () -> Boolean = { systemReducedMotion },
)

enum class ActiveSheet {
    NONE,
    SETTINGS,
    ABOUT,
    CONFIRM_RESET_BEST,
}

/**
 * HappyPuppyApps Option A dark-first HUD bar and input-isolated modal overlays for Simple Dig.
 */
class DigHudAndModals(
    private val buildInfo: AppBuildInfo,
    private val onStartGame: () -> Unit,
    private val onResumeGame: () -> Unit,
    private val onPauseGame: () -> Unit,
    private val onRestartGame: () -> Unit,
    private val onReturnToTitle: () -> Unit,
    private val onUpdateSettings: (GameSettings) -> Unit,
    private val onResetHighScore: () -> Unit,
    private val onRateApp: () -> Unit,
    private val onOpenPrivacyPolicy: () -> Unit,
    private val onUiClick: () -> Unit,
) {
    var activeSheet: ActiveSheet = ActiveSheet.NONE
        private set

    var settings: GameSettings = GameSettings()

    private var leftX = 0f
    private var bottomY = 0f
    private var fullW = DigRenderer.WORLD_W
    private var fullH = DigRenderer.WORLD_H
    private var safeInsets = SafeAreaInsets.ZERO

    private var hudY = DigRenderer.WORLD_H - DigRenderer.HUD_HEIGHT
    private var hudTop = DigRenderer.WORLD_H
    private var scoreX = DigUiLayout.Hud.SAFE_INSET_X
    private var hiX = DigUiLayout.Hud.SAFE_INSET_X + DigUiLayout.Hud.HI_SCORE_OFFSET_X
    private var levelX = DigUiLayout.Hud.LEVEL_X
    private var livesStartX = DigUiLayout.Hud.LIVES_START_X
    private var bonusX = DigUiLayout.Hud.BONUS_X

    // Cached formatted strings to keep render() allocation-free
    private var lastScore = -1
    private var cachedScoreText = "SCORE 0"
    private var cachedFinalScoreText = "FINAL SCORE: 0"
    private var lastHighScore = -1
    private var cachedHiText = "HI 0"
    private var cachedHighScoreLineText = "HIGH SCORE: 0"
    private var lastLevel = -1
    private var cachedLevelText = "LEVEL 1"
    private var cachedStageClearText = "STAGE 1 CLEAR!"
    private var cachedReachedLevelText = "REACHED LEVEL 1"
    private var lastPausedScore = -1
    private var lastPausedLevel = -1
    private var cachedPausedStatsText = "SCORE 0   |   LEVEL 1"
    private val aboutVersionText = "v${buildInfo.versionName} (${buildInfo.versionCode}) - HAPPY PUPPY APPS"

    private val splashBgColor = Color(GameUiPalette.BG_CANVAS)
    private val splashCyanColor = Color(GameUiPalette.ACCENT_PRIMARY)
    private val splashAmberColor = Color(GameUiPalette.ACCENT_WARN)
    private val splashSurfaceColor = Color(GameUiPalette.SURFACE_ELEVATED)
    private val splashTextPrimary = Color(GameUiPalette.TEXT_PRIMARY)
    private val splashTextSecondary = Color(GameUiPalette.TEXT_SECONDARY)

    private val logoTexture: Texture? = run {
        val f = Gdx.files.internal("images/happy_puppy_logo.png")
        if (f.exists()) {
            Texture(f).apply {
                setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            }
        } else {
            null
        }
    }

    private val mascotTexture: Texture? = run {
        val f = Gdx.files.internal("images/happy_puppy_mascot.png")
        if (f.exists()) {
            Texture(f).apply {
                setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            }
        } else {
            null
        }
    }

    private val pauseBtnRect = HitRect()
    private val pauseHitRect = HitRect()

    val hasModalOpen: Boolean
        get() = activeSheet != ActiveSheet.NONE

    fun updateViewportBounds(
        visibleLeftX: Float,
        visibleBottomY: Float,
        worldW: Float,
        worldH: Float,
        safeAreaInsets: SafeAreaInsets = SafeAreaInsets.ZERO,
    ) {
        leftX = visibleLeftX
        bottomY = visibleBottomY
        fullW = worldW
        fullH = worldH
        safeInsets = safeAreaInsets
        val hudLayout = DigUiLayout.Hud.computeLayout(leftX, bottomY, fullW, fullH, safeInsets)
        hudY = hudLayout.hudY
        hudTop = hudLayout.hudTop
        scoreX = hudLayout.scoreX
        hiX = hudLayout.hiX
        levelX = hudLayout.levelX
        livesStartX = hudLayout.livesStartX
        bonusX = hudLayout.bonusX
        pauseBtnRect.set(
            hudLayout.pauseVisualRect.x,
            hudLayout.pauseVisualRect.y,
            hudLayout.pauseVisualRect.w,
            hudLayout.pauseVisualRect.h,
        )
        pauseHitRect.set(
            hudLayout.pauseHitRect.x,
            hudLayout.pauseHitRect.y,
            hudLayout.pauseHitRect.w,
            hudLayout.pauseHitRect.h,
        )
    }

    private fun refreshCachedStrings(snap: HudSnapshot) {
        if (snap.score != lastScore) {
            lastScore = snap.score
            cachedScoreText = "SCORE ${snap.score}"
            cachedFinalScoreText = "FINAL SCORE: ${snap.score}"
        }
        if (snap.highScore != lastHighScore) {
            lastHighScore = snap.highScore
            cachedHiText = "HI ${snap.highScore}"
            cachedHighScoreLineText = "HIGH SCORE: ${snap.highScore}"
        }
        if (snap.level != lastLevel) {
            lastLevel = snap.level
            cachedLevelText = "LEVEL ${snap.level}"
            cachedStageClearText = "STAGE ${snap.level} CLEAR!"
            cachedReachedLevelText = "REACHED LEVEL ${snap.level}"
        }
        if (snap.score != lastPausedScore || snap.level != lastPausedLevel) {
            lastPausedScore = snap.score
            lastPausedLevel = snap.level
            cachedPausedStatsText = "SCORE ${snap.score}   |   LEVEL ${snap.level}"
        }
    }

    fun closeSheet() {
        activeSheet = ActiveSheet.NONE
    }

    fun render(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        snap: HudSnapshot,
    ) {
        refreshCachedStrings(snap)
        val topY = bottomY + fullH

        // 1. Top HUD Bar (extends upward to topY to cover any top display-cutout band)
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = GameUiPalette.SURFACE_HUD
        shapes.rect(leftX, hudY, fullW, topY - hudY)
        shapes.color = GameUiPalette.BORDER_SUBTLE
        shapes.rect(leftX, hudY, fullW, 2f)

        // Lives icons (mini excavator badges, max 5)
        val lifeCenterY = hudY + DigUiLayout.Hud.LIFE_CENTER_OFFSET_Y
        for (i in 0 until DigConstants.MAX_LIVES) {
            val mx = livesStartX + i * DigUiLayout.Hud.LIVES_STEP_X
            if (i < snap.lives) {
                shapes.color = GameUiPalette.ACCENT_WARN
                shapes.rect(mx, lifeCenterY - 6f, 13f, 9f)
                shapes.color = GameUiPalette.ACCENT_PRIMARY
                shapes.rect(mx + 3f, lifeCenterY + 3f, 6f, 4f)
                shapes.color = GameUiPalette.TEXT_PRIMARY
                shapes.triangle(mx + 13f, lifeCenterY - 5f, mx + 13f, lifeCenterY + 3f, mx + 19f, lifeCenterY - 1f)
            } else {
                shapes.color = GameUiPalette.BORDER_SUBTLE
                shapes.rect(mx, lifeCenterY - 6f, 13f, 9f)
            }
        }

        // Pause button (Tier 1 icon-only visual >= 48x48u with >= 64x64u physical touch hit rect)
        if (snap.phase == GamePhase.PLAYING || snap.phase == GamePhase.PLAYER_DYING) {
            GameUiPrimitives.drawButtonFilled(shapes, pauseBtnRect, GameUiPalette.SURFACE_ELEVATED, 10f)
            DigUiIcons.drawPauseIcon(
                shapes,
                pauseBtnRect.x + pauseBtnRect.w * 0.5f,
                pauseBtnRect.y + pauseBtnRect.h * 0.5f,
                GameUiPalette.TEXT_PRIMARY,
                scale = 1.0f,
            )
        }
        shapes.end()

        val textY = hudY + DigUiLayout.Hud.TEXT_OFFSET_Y
        batch.begin()
        GameUiPrimitives.drawLeftText(
            batch, font, layout,
            cachedScoreText,
            scoreX, textY, DigUiTypography.HUD_SCORE, GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawLeftText(
            batch, font, layout,
            cachedHiText,
            hiX, textY, DigUiTypography.HUD_META, GameUiPalette.TEXT_SECONDARY,
        )
        GameUiPrimitives.drawLeftText(
            batch, font, layout,
            cachedLevelText,
            levelX, textY, DigUiTypography.HUD_META, GameUiPalette.ACCENT_PRIMARY,
        )
        if (snap.bonusActive) {
            GameUiPrimitives.drawLeftText(
                batch, font, layout,
                "BONUS!",
                bonusX, textY, DigUiTypography.HUD_META, GameUiPalette.ACCENT_DANGER,
            )
        }
        batch.end()

        // 2. Modal Sheets or Game Phase Overlays
        when {
            activeSheet == ActiveSheet.SETTINGS -> renderSettingsModal(shapes, batch, font, layout)
            activeSheet == ActiveSheet.ABOUT -> renderAboutModal(shapes, batch, font, layout)
            activeSheet == ActiveSheet.CONFIRM_RESET_BEST -> renderConfirmResetModal(shapes, batch, font, layout)
            snap.phase == GamePhase.READY -> renderReadyModal(shapes, batch, font, layout, snap)
            snap.phase == GamePhase.PAUSED -> renderPausedModal(shapes, batch, font, layout, snap)
            snap.phase == GamePhase.LEVEL_COMPLETE -> renderLevelCompleteBanner(shapes, batch, font, layout, snap)
            snap.phase == GamePhase.GAME_OVER -> renderGameOverModal(shapes, batch, font, layout, snap)
        }
    }

    fun handleTouchDown(wx: Float, wy: Float, phase: GamePhase): Boolean {
        when (activeSheet) {
            ActiveSheet.SETTINGS -> {
                val s = DigUiLayout.Settings
                when {
                    s.soundRowHit.contains(wx, wy) -> {
                        val next = settings.copy(soundEnabled = !settings.soundEnabled)
                        settings = next
                        onUpdateSettings(next)
                        onUiClick()
                    }
                    s.musicRowHit.contains(wx, wy) -> {
                        val next = settings.copy(musicEnabled = !settings.musicEnabled)
                        settings = next
                        onUpdateSettings(next)
                        onUiClick()
                    }
                    s.hapticsRowHit.contains(wx, wy) -> {
                        val next = settings.copy(hapticsEnabled = !settings.hapticsEnabled)
                        settings = next
                        onUpdateSettings(next)
                        onUiClick()
                    }
                    s.controlsRowHit.contains(wx, wy) -> {
                        val nextMode = if (settings.controlMode == ControlMode.ARCADE_PAD) {
                            ControlMode.SWIPE_FIRE
                        } else {
                            ControlMode.ARCADE_PAD
                        }
                        val next = settings.copy(controlMode = nextMode)
                        settings = next
                        onUpdateSettings(next)
                        onUiClick()
                    }
                    s.reducedMotionRowHit.contains(wx, wy) -> {
                        val next = settings.copy(reducedMotion = !settings.reducedMotion)
                        settings = next
                        onUpdateSettings(next)
                        onUiClick()
                    }
                    s.resetBestRowHit.contains(wx, wy) -> {
                        onUiClick()
                        activeSheet = ActiveSheet.CONFIRM_RESET_BEST
                    }
                    s.aboutRowHit.contains(wx, wy) -> {
                        onUiClick()
                        activeSheet = ActiveSheet.ABOUT
                    }
                    s.doneBtnHit.contains(wx, wy) || s.closeBtnHit.contains(wx, wy) || !s.card.contains(wx, wy) -> {
                        onUiClick()
                        activeSheet = ActiveSheet.NONE
                    }
                }
                return true
            }
            ActiveSheet.ABOUT -> {
                val a = DigUiLayout.About
                when {
                    a.privacyBtnHit.contains(wx, wy) -> {
                        onUiClick()
                        onOpenPrivacyPolicy()
                    }
                    a.rateBtnHit.contains(wx, wy) -> {
                        onUiClick()
                        onRateApp()
                    }
                    a.backBtnHit.contains(wx, wy) || a.closeBtnHit.contains(wx, wy) || !a.card.contains(wx, wy) -> {
                        onUiClick()
                        activeSheet = ActiveSheet.SETTINGS
                    }
                }
                return true
            }
            ActiveSheet.CONFIRM_RESET_BEST -> {
                val c = DigUiLayout.ConfirmReset
                when {
                    c.resetBtnHit.contains(wx, wy) -> {
                        onUiClick()
                        onResetHighScore()
                        activeSheet = ActiveSheet.SETTINGS
                    }
                    c.cancelBtnHit.contains(wx, wy) || !c.card.contains(wx, wy) -> {
                        onUiClick()
                        activeSheet = ActiveSheet.SETTINGS
                    }
                }
                return true
            }
            ActiveSheet.NONE -> Unit
        }

        if ((phase == GamePhase.PLAYING || phase == GamePhase.PLAYER_DYING) && pauseHitRect.contains(wx, wy)) {
            onUiClick()
            onPauseGame()
            return true
        }

        when (phase) {
            GamePhase.READY -> {
                val r = DigUiLayout.Ready
                when {
                    r.startBtnHit.contains(wx, wy) -> {
                        onUiClick()
                        onStartGame()
                    }
                    r.settingsBtnHit.contains(wx, wy) -> {
                        onUiClick()
                        activeSheet = ActiveSheet.SETTINGS
                    }
                }
                return true
            }
            GamePhase.PAUSED -> {
                val p = DigUiLayout.Paused
                when {
                    p.resumeBtnHit.contains(wx, wy) -> {
                        onUiClick()
                        onResumeGame()
                    }
                    p.settingsBtnHit.contains(wx, wy) -> {
                        onUiClick()
                        activeSheet = ActiveSheet.SETTINGS
                    }
                    p.restartBtnHit.contains(wx, wy) -> {
                        onUiClick()
                        onRestartGame()
                    }
                }
                return true
            }
            GamePhase.GAME_OVER -> {
                val g = DigUiLayout.GameOver
                when {
                    g.playAgainBtnHit.contains(wx, wy) -> {
                        onUiClick()
                        onStartGame()
                    }
                    g.mainMenuBtnHit.contains(wx, wy) -> {
                        onUiClick()
                        onReturnToTitle()
                    }
                }
                return true
            }
            GamePhase.PLAYER_DYING, GamePhase.LEVEL_COMPLETE -> return true
            GamePhase.PLAYING -> return false
        }
    }

    private fun measureButtonWithIconStartX(
        rect: UiRect,
        font: BitmapFont,
        layout: GlyphLayout,
        label: String,
        scale: Float,
    ): Float {
        font.data.setScale(scale)
        layout.setText(font, label)
        val totalW = DigUiTypography.BUTTON_ICON_W + DigUiTypography.BUTTON_ICON_GAP + layout.width
        return rect.centerX - totalW * 0.5f
    }

    private fun renderReadyModal(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        snap: HudSnapshot,
    ) {
        val r = DigUiLayout.Ready
        val cx = DigUiLayout.WORLD_CX
        val settingsStartX = measureButtonWithIconStartX(r.settingsBtn, font, layout, r.SETTINGS_TEXT, DigUiTypography.SECONDARY_CTA)

        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, fullW, fullH, r.card, GameUiPalette.ACCENT_WARN)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, r.startBtn, GameUiPalette.ACCENT_WARN, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, r.settingsBtn, GameUiPalette.SURFACE_ELEVATED, 12f)
        DigUiIcons.drawSettingsGearIcon(
            shapes,
            settingsStartX + DigUiTypography.BUTTON_ICON_W * 0.5f,
            r.settingsBtn.centerY,
            GameUiPalette.TEXT_PRIMARY,
            GameUiPalette.SURFACE_ELEVATED,
            scale = 0.92f,
        )
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, r.TITLE_TEXT, cx, r.TITLE_Y, DigUiTypography.TITLE_HERO, GameUiPalette.ACCENT_WARN)
        GameUiPrimitives.drawCenteredText(batch, font, layout, r.TAGLINE_TEXT, cx, r.TAGLINE_Y, DigUiTypography.BODY_SUBTITLE, GameUiPalette.TEXT_SECONDARY)
        val hint = if (settings.controlMode == ControlMode.ARCADE_PAD) {
            r.HINT_ARCADE_PAD
        } else {
            r.HINT_SWIPE_FIRE
        }
        GameUiPrimitives.drawCenteredText(batch, font, layout, hint, cx, r.HINT_Y, DigUiTypography.HINT_CAPTION, GameUiPalette.ACCENT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, cachedHighScoreLineText, cx, r.HIGH_SCORE_Y, DigUiTypography.MODAL_STAT, GameUiPalette.TEXT_PRIMARY)

        GameUiPrimitives.drawCenteredText(batch, font, layout, r.START_TEXT, r.startBtn.centerX, r.startBtn.centerY, DigUiTypography.PRIMARY_CTA, GameUiPalette.BG_CANVAS)
        GameUiPrimitives.drawLeftText(
            batch, font, layout, r.SETTINGS_TEXT,
            settingsStartX + DigUiTypography.BUTTON_ICON_W + DigUiTypography.BUTTON_ICON_GAP,
            r.settingsBtn.centerY, DigUiTypography.SECONDARY_CTA, GameUiPalette.TEXT_PRIMARY,
        )
        batch.end()
    }

    private fun renderPausedModal(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        snap: HudSnapshot,
    ) {
        val p = DigUiLayout.Paused
        val cx = DigUiLayout.WORLD_CX
        val settingsStartX = measureButtonWithIconStartX(p.settingsBtn, font, layout, p.SETTINGS_TEXT, DigUiTypography.SECONDARY_CTA)
        val restartStartX = measureButtonWithIconStartX(p.restartBtn, font, layout, p.RESTART_TEXT, DigUiTypography.SECONDARY_CTA)

        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, fullW, fullH, p.card, GameUiPalette.ACCENT_PRIMARY)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, p.resumeBtn, GameUiPalette.ACCENT_PRIMARY, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, p.settingsBtn, GameUiPalette.SURFACE_ELEVATED, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, p.restartBtn, GameUiPalette.SURFACE_ELEVATED, 12f)
        DigUiIcons.drawSettingsGearIcon(
            shapes,
            settingsStartX + DigUiTypography.BUTTON_ICON_W * 0.5f,
            p.settingsBtn.centerY,
            GameUiPalette.TEXT_PRIMARY,
            GameUiPalette.SURFACE_ELEVATED,
            scale = 0.92f,
        )
        DigUiIcons.drawRestartIcon(
            shapes,
            restartStartX + DigUiTypography.BUTTON_ICON_W * 0.5f,
            p.restartBtn.centerY,
            GameUiPalette.ACCENT_WARN,
            scale = 0.96f,
        )
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, p.TITLE_TEXT, cx, p.TITLE_Y, DigUiTypography.MODAL_TITLE, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, cachedPausedStatsText, cx, p.STATS_Y, DigUiTypography.MODAL_STAT, GameUiPalette.TEXT_SECONDARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, p.RESUME_TEXT, p.resumeBtn.centerX, p.resumeBtn.centerY, DigUiTypography.PRIMARY_CTA, GameUiPalette.BG_CANVAS)
        GameUiPrimitives.drawLeftText(
            batch, font, layout, p.SETTINGS_TEXT,
            settingsStartX + DigUiTypography.BUTTON_ICON_W + DigUiTypography.BUTTON_ICON_GAP,
            p.settingsBtn.centerY, DigUiTypography.SECONDARY_CTA, GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawLeftText(
            batch, font, layout, p.RESTART_TEXT,
            restartStartX + DigUiTypography.BUTTON_ICON_W + DigUiTypography.BUTTON_ICON_GAP,
            p.restartBtn.centerY, DigUiTypography.SECONDARY_CTA, GameUiPalette.ACCENT_WARN,
        )
        batch.end()
    }

    private fun renderLevelCompleteBanner(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        snap: HudSnapshot,
    ) {
        val lc = DigUiLayout.LevelComplete
        val cx = DigUiLayout.WORLD_CX
        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, fullW, fullH, lc.card, GameUiPalette.ACCENT_SUCCESS)

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, cachedStageClearText, cx, lc.TITLE_Y, DigUiTypography.STAGE_CLEAR_TITLE, GameUiPalette.ACCENT_SUCCESS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, lc.SUBTITLE_TEXT, cx, lc.SUBTITLE_Y, DigUiTypography.STAGE_CLEAR_SUB, GameUiPalette.TEXT_PRIMARY)
        batch.end()
    }

    private fun renderGameOverModal(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        snap: HudSnapshot,
    ) {
        val g = DigUiLayout.GameOver
        val cx = DigUiLayout.WORLD_CX
        val menuStartX = measureButtonWithIconStartX(g.mainMenuBtn, font, layout, g.MAIN_MENU_TEXT, DigUiTypography.SECONDARY_CTA)

        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, fullW, fullH, g.card, GameUiPalette.ACCENT_DANGER)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, g.playAgainBtn, GameUiPalette.ACCENT_WARN, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, g.mainMenuBtn, GameUiPalette.SURFACE_ELEVATED, 12f)
        DigUiIcons.drawHomeIcon(
            shapes,
            menuStartX + DigUiTypography.BUTTON_ICON_W * 0.5f,
            g.mainMenuBtn.centerY,
            GameUiPalette.TEXT_PRIMARY,
            GameUiPalette.SURFACE_ELEVATED,
            scale = 0.92f,
        )
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, g.TITLE_TEXT, cx, g.TITLE_Y, DigUiTypography.GAME_OVER_TITLE, GameUiPalette.ACCENT_DANGER)
        if (snap.isNewBest) {
            GameUiPrimitives.drawCenteredText(batch, font, layout, g.NEW_BEST_TEXT, cx, g.SUBTITLE_Y, DigUiTypography.MODAL_STAT, GameUiPalette.ACCENT_SUCCESS)
        } else {
            GameUiPrimitives.drawCenteredText(batch, font, layout, cachedReachedLevelText, cx, g.SUBTITLE_Y, DigUiTypography.BODY_SUBTITLE, GameUiPalette.TEXT_SECONDARY)
        }
        GameUiPrimitives.drawCenteredText(batch, font, layout, cachedFinalScoreText, cx, g.FINAL_SCORE_Y, DigUiTypography.STAT_HIGHLIGHT, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, cachedHighScoreLineText, cx, g.HIGH_SCORE_Y, DigUiTypography.BODY_SUBTITLE, GameUiPalette.TEXT_SECONDARY)

        GameUiPrimitives.drawCenteredText(batch, font, layout, g.PLAY_AGAIN_TEXT, g.playAgainBtn.centerX, g.playAgainBtn.centerY, DigUiTypography.PRIMARY_CTA, GameUiPalette.BG_CANVAS)
        GameUiPrimitives.drawLeftText(
            batch, font, layout, g.MAIN_MENU_TEXT,
            menuStartX + DigUiTypography.BUTTON_ICON_W + DigUiTypography.BUTTON_ICON_GAP,
            g.mainMenuBtn.centerY, DigUiTypography.SECONDARY_CTA, GameUiPalette.TEXT_PRIMARY,
        )
        batch.end()
    }

    private fun renderSettingsModal(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
    ) {
        val s = DigUiLayout.Settings
        val cx = DigUiLayout.WORLD_CX
        val aboutStartX = measureButtonWithIconStartX(s.aboutRow, font, layout, s.ABOUT_TEXT, DigUiTypography.SECONDARY_CTA)

        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, fullW, fullH, s.card, GameUiPalette.ACCENT_PRIMARY)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, s.closeBtn, GameUiPalette.SURFACE_ELEVATED, 10f)
        DigUiIcons.drawCloseIcon(shapes, s.closeBtn.centerX, s.closeBtn.centerY, GameUiPalette.TEXT_PRIMARY, scale = 1.0f)

        GameUiPrimitives.drawButtonFilled(shapes, s.soundRow, GameUiPalette.SURFACE_ELEVATED, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, s.musicRow, GameUiPalette.SURFACE_ELEVATED, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, s.hapticsRow, GameUiPalette.SURFACE_ELEVATED, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, s.reducedMotionRow, GameUiPalette.SURFACE_ELEVATED, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, s.controlsRow, GameUiPalette.SURFACE_ELEVATED, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, s.resetBestRow, GameUiPalette.SURFACE_ELEVATED, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, s.aboutRow, GameUiPalette.SURFACE_ELEVATED, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, s.doneBtn, GameUiPalette.ACCENT_PRIMARY, 12f)

        DigUiIcons.drawSpeakerIcon(
            shapes, s.soundRow.x + s.ROW_ICON_OFFSET_X, s.soundRow.centerY,
            if (settings.soundEnabled) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.TEXT_SECONDARY,
            muted = !settings.soundEnabled,
            scale = 0.96f,
        )
        DigUiIcons.drawMusicNoteIcon(
            shapes, s.musicRow.x + s.ROW_ICON_OFFSET_X, s.musicRow.centerY,
            if (settings.musicEnabled) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.TEXT_SECONDARY,
            muted = !settings.musicEnabled,
            scale = 0.96f,
        )
        DigUiIcons.drawHapticsIcon(
            shapes, s.hapticsRow.x + s.ROW_ICON_OFFSET_X, s.hapticsRow.centerY,
            if (settings.hapticsEnabled) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.TEXT_SECONDARY,
            GameUiPalette.SURFACE_ELEVATED,
            muted = !settings.hapticsEnabled,
            scale = 0.96f,
        )
        DigUiIcons.drawMotionIcon(
            shapes, s.reducedMotionRow.x + s.ROW_ICON_OFFSET_X, s.reducedMotionRow.centerY,
            if (settings.reducedMotion) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.TEXT_SECONDARY,
            reduced = settings.reducedMotion,
            scale = 0.96f,
        )
        DigUiIcons.drawGamepadIcon(
            shapes, s.controlsRow.x + s.ROW_ICON_OFFSET_X, s.controlsRow.centerY,
            GameUiPalette.ACCENT_PRIMARY,
            GameUiPalette.SURFACE_ELEVATED,
            scale = 0.96f,
        )
        DigUiIcons.drawInfoIcon(
            shapes,
            aboutStartX + DigUiTypography.BUTTON_ICON_W * 0.5f,
            s.aboutRow.centerY,
            GameUiPalette.ACCENT_PRIMARY,
            GameUiPalette.SURFACE_ELEVATED,
            scale = 0.94f,
        )
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, s.TITLE_TEXT, cx, s.TITLE_Y, DigUiTypography.MODAL_TITLE, GameUiPalette.TEXT_PRIMARY)

        drawToggleRowText(batch, font, layout, s.soundRow, s.SOUND_LABEL, if (settings.soundEnabled) "ON" else "OFF", settings.soundEnabled)
        drawToggleRowText(batch, font, layout, s.musicRow, s.MUSIC_LABEL, if (settings.musicEnabled) "ON" else "OFF", settings.musicEnabled)
        drawToggleRowText(batch, font, layout, s.hapticsRow, s.HAPTICS_LABEL, if (settings.hapticsEnabled) "ON" else "OFF", settings.hapticsEnabled)
        drawToggleRowText(batch, font, layout, s.reducedMotionRow, s.REDUCED_MOTION_LABEL, if (settings.reducedMotion) "ON" else "OFF", settings.reducedMotion)
        drawToggleRowText(batch, font, layout, s.controlsRow, s.CONTROLS_LABEL, settings.controlMode.label, true)

        GameUiPrimitives.drawCenteredText(batch, font, layout, s.RESET_BEST_TEXT, s.resetBestRow.centerX, s.resetBestRow.centerY, DigUiTypography.SECONDARY_CTA, GameUiPalette.ACCENT_DANGER)
        GameUiPrimitives.drawLeftText(
            batch, font, layout, s.ABOUT_TEXT,
            aboutStartX + DigUiTypography.BUTTON_ICON_W + DigUiTypography.BUTTON_ICON_GAP,
            s.aboutRow.centerY, DigUiTypography.SECONDARY_CTA, GameUiPalette.ACCENT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(batch, font, layout, s.DONE_TEXT, s.doneBtn.centerX, s.doneBtn.centerY, DigUiTypography.PRIMARY_CTA, GameUiPalette.BG_CANVAS)
        batch.end()
    }

    private fun drawToggleRowText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        rect: UiRect,
        label: String,
        value: String,
        active: Boolean,
    ) {
        val cy = rect.centerY
        GameUiPrimitives.drawLeftText(batch, font, layout, label, rect.x + DigUiLayout.Settings.ROW_TEXT_INSET_X, cy, DigUiTypography.SETTINGS_ROW, GameUiPalette.TEXT_PRIMARY)
        val valColor = if (active) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.TEXT_SECONDARY
        GameUiPrimitives.drawRightText(batch, font, layout, value, rect.right - DigUiLayout.Settings.ROW_VALUE_INSET_X, cy, DigUiTypography.SETTINGS_ROW, valColor)
    }

    private fun renderAboutModal(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
    ) {
        val a = DigUiLayout.About
        val cx = DigUiLayout.WORLD_CX
        val iconAndGap = DigUiTypography.BUTTON_ICON_W + DigUiTypography.BUTTON_ICON_GAP
        val privacyStartX = measureButtonWithIconStartX(a.privacyBtn, font, layout, a.PRIVACY_TEXT, DigUiTypography.SECONDARY_CTA)
        val rateStartX = measureButtonWithIconStartX(a.rateBtn, font, layout, a.RATE_TEXT, DigUiTypography.SECONDARY_CTA)
        val backStartX = measureButtonWithIconStartX(a.backBtn, font, layout, a.BACK_TEXT, DigUiTypography.PRIMARY_CTA)

        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, fullW, fullH, a.card, GameUiPalette.ACCENT_WARN)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, a.closeBtn, GameUiPalette.SURFACE_ELEVATED, 10f)
        DigUiIcons.drawCloseIcon(shapes, a.closeBtn.centerX, a.closeBtn.centerY, GameUiPalette.TEXT_PRIMARY, scale = 1.0f)

        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            a.trustPillRect.x,
            a.trustPillRect.y,
            a.trustPillRect.w,
            a.trustPillRect.h,
            a.trustPillRect.h * 0.5f,
            GameUiPalette.SURFACE_ELEVATED,
        )
        GameUiPrimitives.drawButtonFilled(shapes, a.privacyBtn, GameUiPalette.SURFACE_ELEVATED, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, a.rateBtn, GameUiPalette.SURFACE_ELEVATED, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, a.backBtn, GameUiPalette.ACCENT_PRIMARY, 12f)

        DigUiIcons.drawShieldIcon(
            shapes,
            privacyStartX + DigUiTypography.BUTTON_ICON_W * 0.5f,
            a.privacyBtn.centerY,
            GameUiPalette.TEXT_PRIMARY,
            GameUiPalette.SURFACE_ELEVATED,
            scale = 0.94f,
        )
        DigUiIcons.drawStarIcon(
            shapes,
            rateStartX + DigUiTypography.BUTTON_ICON_W * 0.5f,
            a.rateBtn.centerY,
            GameUiPalette.ACCENT_WARN,
            scale = 0.94f,
        )
        DigUiIcons.drawBackArrowIcon(
            shapes,
            backStartX + DigUiTypography.BUTTON_ICON_W * 0.5f,
            a.backBtn.centerY,
            GameUiPalette.BG_CANVAS,
            scale = 0.96f,
        )
        shapes.end()

        batch.begin()
        if (logoTexture != null) {
            batch.draw(logoTexture, a.logoRect.x, a.logoRect.y, a.logoRect.w, a.logoRect.h)
        }
        GameUiPrimitives.drawCenteredText(batch, font, layout, a.APP_NAME_TEXT, cx, a.APP_NAME_Y, DigUiTypography.ABOUT_APP_NAME, GameUiPalette.ACCENT_WARN)
        GameUiPrimitives.drawCenteredText(
            batch, font, layout,
            aboutVersionText,
            cx, a.VERSION_Y, DigUiTypography.BODY_SUBTITLE, GameUiPalette.TEXT_SECONDARY,
        )
        val baseTrustScale = DigUiTypography.BODY_SUBTITLE
        font.data.setScale(baseTrustScale)
        layout.setText(font, a.TRUST_TEXT)
        val trustScale = if (layout.width > a.TRUST_TEXT_MAX_W && layout.width > 0f) {
            baseTrustScale * (a.TRUST_TEXT_MAX_W / layout.width)
        } else {
            baseTrustScale
        }
        GameUiPrimitives.drawCenteredText(batch, font, layout, a.TRUST_TEXT, cx, a.trustPillRect.centerY, trustScale, GameUiPalette.ACCENT_SUCCESS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, a.FOOTER_TEXT, cx, a.FOOTER_Y, DigUiTypography.HINT_CAPTION, GameUiPalette.TEXT_PRIMARY)

        GameUiPrimitives.drawLeftText(
            batch, font, layout, a.PRIVACY_TEXT,
            privacyStartX + iconAndGap,
            a.privacyBtn.centerY, DigUiTypography.SECONDARY_CTA, GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawLeftText(
            batch, font, layout, a.RATE_TEXT,
            rateStartX + iconAndGap,
            a.rateBtn.centerY, DigUiTypography.SECONDARY_CTA, GameUiPalette.ACCENT_WARN,
        )
        GameUiPrimitives.drawLeftText(
            batch, font, layout, a.BACK_TEXT,
            backStartX + iconAndGap,
            a.backBtn.centerY, DigUiTypography.PRIMARY_CTA, GameUiPalette.BG_CANVAS,
        )
        batch.end()
    }

    private fun renderConfirmResetModal(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
    ) {
        val c = DigUiLayout.ConfirmReset
        val cx = DigUiLayout.WORLD_CX

        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, fullW, fullH, c.card, GameUiPalette.ACCENT_DANGER)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, c.cancelBtn, GameUiPalette.ACCENT_PRIMARY, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, c.resetBtn, GameUiPalette.ACCENT_DANGER, 10f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, c.TITLE_TEXT, cx, c.TITLE_Y, DigUiTypography.CONFIRM_TITLE, GameUiPalette.ACCENT_DANGER)
        GameUiPrimitives.drawCenteredText(batch, font, layout, c.BODY_TEXT, cx, c.BODY_Y, DigUiTypography.BODY_SUBTITLE, GameUiPalette.TEXT_SECONDARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, c.CANCEL_TEXT, c.cancelBtn.centerX, c.cancelBtn.centerY, DigUiTypography.CONFIRM_CTA, GameUiPalette.BG_CANVAS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, c.RESET_TEXT, c.resetBtn.centerX, c.resetBtn.centerY, DigUiTypography.CONFIRM_CTA, GameUiPalette.BG_CANVAS)
        batch.end()
    }

    fun renderStartupSplash(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        backdropAlpha: Float,
        contentAlpha: Float,
        contentScale: Float,
        progress: Float,
    ) {
        val bgAlpha = backdropAlpha.coerceIn(0f, 1f)
        val fgAlpha = contentAlpha.coerceIn(0f, 1f)
        if (bgAlpha <= 0.001f && fgAlpha <= 0.001f) return

        val sp = DigUiLayout.Splash
        val cx = DigUiLayout.WORLD_CX
        val scale = contentScale.coerceIn(0.85f, 1.05f)

        val mascotY = sp.MASCOT_Y
        val studioTitleY = sp.STUDIO_TITLE_Y
        val presentsY = sp.PRESENTS_Y
        val dividerY = sp.DIVIDER_Y
        val gameTitleY = sp.GAME_TITLE_Y
        val taglineY = sp.TAGLINE_Y
        val barW = sp.BAR_W
        val barH = sp.BAR_H
        val barY = sp.BAR_Y
        val skipHintY = sp.SKIP_HINT_Y

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        if (bgAlpha > 0.001f) {
            splashBgColor.set(GameUiPalette.BG_CANVAS).apply { a = bgAlpha }
            shapes.color = splashBgColor
            shapes.rect(leftX, bottomY, fullW, fullH)
        }

        if (fgAlpha > 0.001f) {
            // Cyan and warm amber ambient halos behind the Happy Puppy mascot
            splashCyanColor.set(GameUiPalette.ACCENT_PRIMARY).apply { a = 0.07f * fgAlpha }
            shapes.color = splashCyanColor
            shapes.circle(cx, mascotY, 96f * scale, 36)
            splashAmberColor.set(GameUiPalette.ACCENT_WARN).apply { a = 0.13f * fgAlpha }
            shapes.color = splashAmberColor
            shapes.circle(cx, mascotY, 66f * scale, 32)

            // Cyan divider pill between studio credit and game title
            splashCyanColor.set(GameUiPalette.ACCENT_PRIMARY).apply { a = 0.78f * fgAlpha }
            GameUiPrimitives.drawRoundedRectFilled(
                shapes = shapes,
                x = cx - 32f,
                y = dividerY - 1.5f,
                w = 64f,
                h = 3f,
                radius = 1.5f,
                color = splashCyanColor,
            )

            // Bottom progress track + fill
            splashSurfaceColor.set(GameUiPalette.SURFACE_ELEVATED).apply { a = fgAlpha }
            GameUiPrimitives.drawRoundedRectFilled(
                shapes = shapes,
                x = cx - barW * 0.5f,
                y = barY,
                w = barW,
                h = barH,
                radius = barH * 0.5f,
                color = splashSurfaceColor,
            )
            val clampedProgress = progress.coerceIn(0f, 1f)
            val fillW = (barW * clampedProgress).coerceAtLeast(if (clampedProgress > 0f) barH else 0f)
            if (fillW > 0f) {
                splashAmberColor.set(GameUiPalette.ACCENT_WARN).apply { a = fgAlpha }
                GameUiPrimitives.drawRoundedRectFilled(
                    shapes = shapes,
                    x = cx - barW * 0.5f,
                    y = barY,
                    w = fillW,
                    h = barH,
                    radius = barH * 0.5f,
                    color = splashAmberColor,
                )
            }
        }
        shapes.end()

        if (fgAlpha <= 0.001f) return

        splashTextPrimary.set(GameUiPalette.TEXT_PRIMARY).apply { a = fgAlpha }
        splashTextSecondary.set(GameUiPalette.TEXT_SECONDARY).apply { a = fgAlpha }
        splashAmberColor.set(GameUiPalette.ACCENT_WARN).apply { a = fgAlpha }

        batch.begin()
        val tex = mascotTexture
        if (tex != null) {
            val aspect = tex.width.toFloat() / tex.height.coerceAtLeast(1).toFloat()
            val drawW = sp.MASCOT_DRAW_W * scale
            val drawH = drawW / aspect
            batch.setColor(1f, 1f, 1f, fgAlpha)
            batch.draw(tex, cx - drawW * 0.5f, mascotY - drawH * 0.5f, drawW, drawH)
            batch.setColor(1f, 1f, 1f, 1f)
        }

        GameUiPrimitives.drawCenteredText(
            batch, font, layout, sp.STUDIO_TITLE_TEXT, cx, studioTitleY, DigUiTypography.STUDIO_TITLE, splashTextPrimary,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, sp.PRESENTS_TEXT, cx, presentsY, DigUiTypography.BODY_SUBTITLE, splashTextSecondary,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, sp.GAME_TITLE_TEXT, cx, gameTitleY, DigUiTypography.TITLE_HERO, splashAmberColor,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, sp.TAGLINE_TEXT, cx, taglineY, DigUiTypography.BODY_SUBTITLE, splashTextSecondary,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, sp.SKIP_HINT_TEXT, cx, skipHintY, DigUiTypography.HINT_CAPTION, splashTextSecondary,
        )
        batch.end()

        font.data.setScale(1f)
        font.color = Color.WHITE
    }

    fun dispose() {
        logoTexture?.dispose()
        mascotTexture?.dispose()
    }
}
