package com.happypuppy.simpledig.ui

/**
 * Pure-Kotlin typography tokens and layout geometry for Simple Dig (zero Android or libGDX imports).
 * Shared as a single source of truth between rendering, touch hit-testing, and JVM unit tests.
 */
object DigUiTypography {
    const val MIN_TOUCH_TARGET: Float = 48f
    /** Physical >= 48dp touch floor on a 411dp-tall landscape phone (64 * 411 / 540 = 48.7dp). */
    const val MIN_PHYSICAL_TOUCH_TARGET: Float = 64f
    const val ATLAS_EM_SIZE: Float = 36f
    const val ATLAS_GLYPH_OVERHANG: Float = 4f
    const val MAX_CRISP_SCALE: Float = 1.0f
    const val BUTTON_ICON_W: Float = 20f
    const val BUTTON_ICON_GAP: Float = 9f

    const val TITLE_HERO: Float = 0.86f
    const val GAME_OVER_TITLE: Float = 0.84f
    const val STAGE_CLEAR_TITLE: Float = 0.80f
    const val MODAL_TITLE: Float = 0.76f
    const val ABOUT_APP_NAME: Float = 0.68f
    const val CONFIRM_TITLE: Float = 0.66f
    const val STUDIO_TITLE: Float = 0.60f

    const val PRIMARY_CTA: Float = 0.58f
    const val CONFIRM_CTA: Float = 0.56f
    const val STAT_HIGHLIGHT: Float = 0.56f
    const val SECONDARY_CTA: Float = 0.54f
    const val SETTINGS_ROW: Float = 0.54f
    const val HUD_SCORE: Float = 0.52f
    const val HUD_PAUSE: Float = 0.52f
    const val FIRE_BUTTON: Float = 0.52f
    const val STAGE_CLEAR_SUB: Float = 0.52f
    const val MODAL_STAT: Float = 0.50f
    const val HUD_META: Float = 0.48f
    const val BODY_SUBTITLE: Float = 0.46f
    const val HINT_CAPTION: Float = 0.45f

    val allScaleTokens: List<Pair<String, Float>> = listOf(
        "TITLE_HERO" to TITLE_HERO,
        "GAME_OVER_TITLE" to GAME_OVER_TITLE,
        "STAGE_CLEAR_TITLE" to STAGE_CLEAR_TITLE,
        "MODAL_TITLE" to MODAL_TITLE,
        "ABOUT_APP_NAME" to ABOUT_APP_NAME,
        "CONFIRM_TITLE" to CONFIRM_TITLE,
        "STUDIO_TITLE" to STUDIO_TITLE,
        "PRIMARY_CTA" to PRIMARY_CTA,
        "CONFIRM_CTA" to CONFIRM_CTA,
        "STAT_HIGHLIGHT" to STAT_HIGHLIGHT,
        "SECONDARY_CTA" to SECONDARY_CTA,
        "SETTINGS_ROW" to SETTINGS_ROW,
        "HUD_SCORE" to HUD_SCORE,
        "HUD_PAUSE" to HUD_PAUSE,
        "FIRE_BUTTON" to FIRE_BUTTON,
        "STAGE_CLEAR_SUB" to STAGE_CLEAR_SUB,
        "MODAL_STAT" to MODAL_STAT,
        "HUD_META" to HUD_META,
        "BODY_SUBTITLE" to BODY_SUBTITLE,
        "HINT_CAPTION" to HINT_CAPTION,
    )
}

data class UiRect(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
) {
    val right: Float get() = x + w
    val top: Float get() = y + h
    val centerX: Float get() = x + w * 0.5f
    val centerY: Float get() = y + h * 0.5f

    fun contains(px: Float, py: Float): Boolean =
        px >= x && px <= right && py >= y && py <= top

    fun expandedToMinTouch(minSize: Float = DigUiTypography.MIN_PHYSICAL_TOUCH_TARGET): UiRect {
        val targetW = maxOf(w, minSize)
        val targetH = maxOf(h, minSize)
        val dx = (targetW - w) * 0.5f
        val dy = (targetH - h) * 0.5f
        return UiRect(x - dx, y - dy, targetW, targetH)
    }
}

data class SafeAreaInsets(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
) {
    companion object {
        val ZERO: SafeAreaInsets = SafeAreaInsets()
    }
}

/**
 * Thread-safe, allocation-free pixel inset holder written on the Android UI thread by
 * OnApplyWindowInsetsListener and polled on the libGDX GL thread.
 */
class SafeAreaInsetsHolder {
    @Volatile var leftPx: Int = 0
    @Volatile var topPx: Int = 0
    @Volatile var rightPx: Int = 0
    @Volatile var bottomPx: Int = 0
}

data class HudBarLayout(
    val hudY: Float,
    val hudTop: Float,
    val safeLeft: Float,
    val safeRight: Float,
    val scoreX: Float,
    val hiX: Float,
    val levelX: Float,
    val livesStartX: Float,
    val bonusX: Float,
    val pauseVisualRect: UiRect,
    val pauseHitRect: UiRect,
)

data class GutterControlLayout(
    val dpadCenterX: Float,
    val dpadCenterY: Float,
    val fireCenterX: Float,
    val fireCenterY: Float,
)

object DigUiLayout {
    const val WORLD_W: Float = 960f
    const val WORLD_H: Float = 540f
    const val HUD_HEIGHT: Float = 52f
    const val PLAY_AREA_H: Float = WORLD_H - HUD_HEIGHT
    const val WORLD_CX: Float = WORLD_W * 0.5f

    const val BOARD_X: Float = 135f
    const val BOARD_Y: Float = 14f
    const val BOARD_W: Float = 690f
    const val BOARD_H: Float = 460f

    object Hud {
        const val SAFE_INSET_X: Float = 28f
        const val CUTOUT_PADDING_X: Float = 8f
        const val HI_SCORE_OFFSET_X: Float = 190f
        const val LEVEL_X: Float = 395f
        const val LIVES_START_X: Float = 560f
        const val LIVES_STEP_X: Float = 24f
        const val LIFE_BADGE_W: Float = 19f
        const val BONUS_X: Float = 700f
        const val PAUSE_BTN_W: Float = 54f
        const val PAUSE_BTN_H: Float = 48f
        const val PAUSE_BTN_OFFSET_Y: Float = 2f
        const val TEXT_OFFSET_Y: Float = 27f
        const val LIFE_CENTER_OFFSET_Y: Float = 26f
        private const val WORST_HI_CLEARANCE_X: Float = 128f
        private const val WORST_BONUS_WIDTH_X: Float = 102f

        fun computeLayout(
            leftX: Float,
            bottomY: Float,
            fullW: Float,
            fullH: Float,
            safeInsets: SafeAreaInsets = SafeAreaInsets.ZERO,
        ): HudBarLayout {
            val topY = bottomY + fullH
            val hudTop = topY - safeInsets.top.coerceAtLeast(0f)
            val hudY = hudTop - HUD_HEIGHT
            val insetLeft = maxOf(
                SAFE_INSET_X,
                if (safeInsets.left > 0f) safeInsets.left + CUTOUT_PADDING_X else 0f,
            )
            val insetRight = maxOf(
                SAFE_INSET_X,
                if (safeInsets.right > 0f) safeInsets.right + CUTOUT_PADDING_X else 0f,
            )
            val safeLeft = leftX + insetLeft
            val safeRight = leftX + fullW - insetRight

            val pauseVisualRect = UiRect(
                x = safeRight - PAUSE_BTN_W,
                y = hudY + PAUSE_BTN_OFFSET_Y,
                w = PAUSE_BTN_W,
                h = PAUSE_BTN_H,
            )
            val pauseHitW = maxOf(PAUSE_BTN_W, DigUiTypography.MIN_PHYSICAL_TOUCH_TARGET)
            val pauseHitH = maxOf(PAUSE_BTN_H, DigUiTypography.MIN_PHYSICAL_TOUCH_TARGET)
            val pauseHitRect = UiRect(
                x = safeRight - pauseHitW,
                y = hudTop - pauseHitH,
                w = pauseHitW,
                h = pauseHitH,
            )

            val scoreX = safeLeft
            val hiX = safeLeft + HI_SCORE_OFFSET_X
            val minLevelX = hiX + WORST_HI_CLEARANCE_X
            val desiredShift = (minLevelX - LEVEL_X).coerceAtLeast(0f)
            val maxShift = (pauseHitRect.x - 16f - (BONUS_X + WORST_BONUS_WIDTH_X)).coerceAtLeast(0f)
            val appliedShift = desiredShift.coerceAtMost(maxShift)

            return HudBarLayout(
                hudY = hudY,
                hudTop = hudTop,
                safeLeft = safeLeft,
                safeRight = safeRight,
                scoreX = scoreX,
                hiX = hiX,
                levelX = LEVEL_X + appliedShift,
                livesStartX = LIVES_START_X + appliedShift,
                bonusX = BONUS_X + appliedShift,
                pauseVisualRect = pauseVisualRect,
                pauseHitRect = pauseHitRect,
            )
        }

        fun pauseRect(
            leftX: Float,
            bottomY: Float,
            fullW: Float,
            fullH: Float,
            safeInsets: SafeAreaInsets = SafeAreaInsets.ZERO,
        ): UiRect = computeLayout(leftX, bottomY, fullW, fullH, safeInsets).pauseVisualRect

        fun pauseHitRect(
            leftX: Float,
            bottomY: Float,
            fullW: Float,
            fullH: Float,
            safeInsets: SafeAreaInsets = SafeAreaInsets.ZERO,
        ): UiRect = computeLayout(leftX, bottomY, fullW, fullH, safeInsets).pauseHitRect
    }

    object DPad {
        const val RADIUS: Float = 56f
    }

    object FireButton {
        const val OUTER_RADIUS: Float = 46f
        const val INNER_RADIUS: Float = 38f
        const val HIT_RADIUS: Float = 56f
        const val ICON_SCALE: Float = 1.95f
        /** Maximum vertex radius of [DigUiIcons.drawFireballIcon] at scale 1.0f. */
        const val ICON_MAX_EXTENT: Float = 11.4f

        fun fireRect(
            leftX: Float,
            bottomY: Float,
            fullW: Float,
            fullH: Float,
            safeInsets: SafeAreaInsets = SafeAreaInsets.ZERO,
        ): UiRect {
            val centers = GutterControls.computeCenters(leftX, fullW, bottomY, fullH, safeInsets)
            val r = OUTER_RADIUS
            return UiRect(centers.fireCenterX - r, centers.fireCenterY - r, r * 2f, r * 2f)
        }

        fun fireHitRect(
            leftX: Float,
            bottomY: Float,
            fullW: Float,
            fullH: Float,
            safeInsets: SafeAreaInsets = SafeAreaInsets.ZERO,
        ): UiRect {
            val centers = GutterControls.computeCenters(leftX, fullW, bottomY, fullH, safeInsets)
            val r = HIT_RADIUS
            return UiRect(centers.fireCenterX - r, centers.fireCenterY - r, r * 2f, r * 2f)
        }
    }

    object GutterControls {
        fun computeCenters(
            leftX: Float,
            worldW: Float,
            bottomY: Float = 0f,
            worldH: Float = WORLD_H,
            safeInsets: SafeAreaInsets = SafeAreaInsets.ZERO,
        ): GutterControlLayout {
            val safeLeftEdge = leftX + safeInsets.left.coerceAtLeast(0f)
            val leftGutterW = BOARD_X - safeLeftEdge
            val minDpadX = safeLeftEdge + DPad.RADIUS + 8f
            val maxDpadX = (BOARD_X - 58f).coerceAtLeast(minDpadX)
            val dpadCenterX = (safeLeftEdge + leftGutterW * 0.5f).coerceIn(minDpadX, maxDpadX)

            val boardRight = BOARD_X + BOARD_W
            val safeRightEdge = leftX + worldW - safeInsets.right.coerceAtLeast(0f)
            val rightGutterW = safeRightEdge - boardRight
            val maxFireX = safeRightEdge - FireButton.OUTER_RADIUS - 12f
            val minFireX = (boardRight + 52f).coerceAtMost(maxFireX)
            val fireCenterX = (boardRight + rightGutterW * 0.5f).coerceIn(minFireX, maxFireX)

            val baseCenterY = BOARD_Y + BOARD_H * 0.44f
            val minCenterY = bottomY + safeInsets.bottom.coerceAtLeast(0f) + DPad.RADIUS + 8f
            val maxCenterY = (
                bottomY + worldH - safeInsets.top.coerceAtLeast(0f) - HUD_HEIGHT - DPad.RADIUS - 8f
                ).coerceAtLeast(minCenterY)
            val centerY = baseCenterY.coerceIn(minCenterY, maxCenterY)

            return GutterControlLayout(
                dpadCenterX = dpadCenterX,
                dpadCenterY = centerY,
                fireCenterX = fireCenterX,
                fireCenterY = centerY,
            )
        }
    }

    object Ready {
        const val CARD_W: Float = 520f
        const val CARD_H: Float = 344f
        val card: UiRect = UiRect(WORLD_CX - CARD_W * 0.5f, 74f, CARD_W, CARD_H)
        val startBtn: UiRect = UiRect(WORLD_CX - 180f, card.y + 90f, 360f, 54f)
        val settingsBtn: UiRect = UiRect(WORLD_CX - 180f, card.y + 22f, 360f, 52f)
        val startBtnHit: UiRect = startBtn.expandedToMinTouch()
        val settingsBtnHit: UiRect = settingsBtn.expandedToMinTouch()

        val TITLE_Y: Float = card.y + 296f
        val TAGLINE_Y: Float = card.y + 248f
        val HINT_Y: Float = card.y + 212f
        val HIGH_SCORE_Y: Float = card.y + 174f

        const val TITLE_TEXT: String = "RETRO DIGGER"
        const val TAGLINE_TEXT: String = "CARVE TUNNELS. DROP BAGS. GUARD THE GOLD."
        const val HINT_ARCADE_PAD: String = "LEFT D-PAD TO DIG  |  RIGHT FIRE BUTTON TO BLAST"
        const val HINT_SWIPE_FIRE: String = "SWIPE ANYWHERE TO TURN  |  TAP FIRE TO BLAST"
        const val START_TEXT: String = "START DIGGING"
        const val SETTINGS_TEXT: String = "SETTINGS & ABOUT"
    }

    object Paused {
        const val CARD_W: Float = 440f
        const val CARD_H: Float = 336f
        val card: UiRect = UiRect(WORLD_CX - CARD_W * 0.5f, 76f, CARD_W, CARD_H)
        val resumeBtn: UiRect = UiRect(WORLD_CX - 176f, card.y + 156f, 352f, 54f)
        val settingsBtn: UiRect = UiRect(WORLD_CX - 176f, card.y + 88f, 352f, 52f)
        val restartBtn: UiRect = UiRect(WORLD_CX - 176f, card.y + 20f, 352f, 52f)
        val resumeBtnHit: UiRect = resumeBtn.expandedToMinTouch()
        val settingsBtnHit: UiRect = settingsBtn.expandedToMinTouch()
        val restartBtnHit: UiRect = restartBtn.expandedToMinTouch()

        val TITLE_Y: Float = card.y + 290f
        val STATS_Y: Float = card.y + 242f

        const val TITLE_TEXT: String = "MINE PAUSED"
        const val RESUME_TEXT: String = "RESUME"
        const val SETTINGS_TEXT: String = "SETTINGS"
        const val RESTART_TEXT: String = "RESTART"
    }

    object LevelComplete {
        const val CARD_W: Float = 440f
        const val CARD_H: Float = 172f
        val card: UiRect = UiRect(WORLD_CX - CARD_W * 0.5f, 158f, CARD_W, CARD_H)

        val TITLE_Y: Float = card.y + 118f
        val SUBTITLE_Y: Float = card.y + 58f

        const val SUBTITLE_TEXT: String = "DESCENDING DEEPER..."
    }

    object GameOver {
        const val CARD_W: Float = 456f
        const val CARD_H: Float = 344f
        val card: UiRect = UiRect(WORLD_CX - CARD_W * 0.5f, 72f, CARD_W, CARD_H)
        val playAgainBtn: UiRect = UiRect(WORLD_CX - 180f, card.y + 90f, 360f, 54f)
        val mainMenuBtn: UiRect = UiRect(WORLD_CX - 180f, card.y + 22f, 360f, 52f)
        val playAgainBtnHit: UiRect = playAgainBtn.expandedToMinTouch()
        val mainMenuBtnHit: UiRect = mainMenuBtn.expandedToMinTouch()

        val TITLE_Y: Float = card.y + 296f
        val SUBTITLE_Y: Float = card.y + 250f
        val FINAL_SCORE_Y: Float = card.y + 210f
        val HIGH_SCORE_Y: Float = card.y + 174f

        const val TITLE_TEXT: String = "GAME OVER"
        const val NEW_BEST_TEXT: String = "NEW HIGH SCORE!"
        const val PLAY_AGAIN_TEXT: String = "PLAY AGAIN"
        const val MAIN_MENU_TEXT: String = "MAIN MENU"
    }

    object Settings {
        const val CARD_W: Float = 704f
        const val CARD_H: Float = 448f
        const val ROW_ICON_OFFSET_X: Float = 24f
        const val ROW_TEXT_INSET_X: Float = 44f
        const val ROW_VALUE_INSET_X: Float = 16f
        const val COL_GAP: Float = 12f
        const val COL_W: Float = 324f
        const val FULL_ROW_W: Float = COL_W * 2f + COL_GAP // 660
        const val ROW_H: Float = 54f

        val card: UiRect = UiRect(WORLD_CX - CARD_W * 0.5f, 20f, CARD_W, CARD_H)
        private val leftColX: Float = WORLD_CX - FULL_ROW_W * 0.5f
        private val rightColX: Float = leftColX + COL_W + COL_GAP

        val closeBtn: UiRect = UiRect(card.right - 66f, card.top - 66f, 54f, 54f)
        val soundRow: UiRect = UiRect(leftColX, card.y + 288f, COL_W, ROW_H)
        val musicRow: UiRect = UiRect(rightColX, card.y + 288f, COL_W, ROW_H)
        val hapticsRow: UiRect = UiRect(leftColX, card.y + 220f, COL_W, ROW_H)
        val reducedMotionRow: UiRect = UiRect(rightColX, card.y + 220f, COL_W, ROW_H)
        val controlsRow: UiRect = UiRect(leftColX, card.y + 152f, FULL_ROW_W, ROW_H)
        val resetBestRow: UiRect = UiRect(leftColX, card.y + 84f, COL_W, ROW_H)
        val aboutRow: UiRect = UiRect(rightColX, card.y + 84f, COL_W, ROW_H)
        val doneBtn: UiRect = UiRect(WORLD_CX - 130f, card.y + 14f, 260f, 56f)

        val closeBtnHit: UiRect = closeBtn.expandedToMinTouch()
        val soundRowHit: UiRect = soundRow.expandedToMinTouch()
        val musicRowHit: UiRect = musicRow.expandedToMinTouch()
        val hapticsRowHit: UiRect = hapticsRow.expandedToMinTouch()
        val reducedMotionRowHit: UiRect = reducedMotionRow.expandedToMinTouch()
        val controlsRowHit: UiRect = controlsRow.expandedToMinTouch()
        val resetBestRowHit: UiRect = resetBestRow.expandedToMinTouch()
        val aboutRowHit: UiRect = aboutRow.expandedToMinTouch()
        val doneBtnHit: UiRect = doneBtn.expandedToMinTouch()

        val TITLE_Y: Float = closeBtn.centerY

        const val TITLE_TEXT: String = "SETTINGS"
        const val SOUND_LABEL: String = "SOUND EFFECTS"
        const val MUSIC_LABEL: String = "ARCADE MUSIC"
        const val HAPTICS_LABEL: String = "HAPTIC FEEDBACK"
        const val CONTROLS_LABEL: String = "TOUCH CONTROLS"
        const val REDUCED_MOTION_LABEL: String = "REDUCED MOTION"
        const val RESET_BEST_TEXT: String = "RESET HIGH SCORE"
        const val ABOUT_TEXT: String = "ABOUT GAME"
        const val DONE_TEXT: String = "DONE"
    }

    object About {
        const val CARD_W: Float = 588f
        const val CARD_H: Float = 432f
        const val LOGO_SIZE: Float = 72f
        const val TRUST_PILL_W: Float = 464f
        const val TRUST_PILL_H: Float = 34f
        const val TRUST_TEXT_MAX_W: Float = 432f

        val card: UiRect = UiRect(WORLD_CX - CARD_W * 0.5f, 28f, CARD_W, CARD_H)
        val closeBtn: UiRect = UiRect(card.right - 66f, card.top - 66f, 54f, 54f)
        val logoRect: UiRect = UiRect(WORLD_CX - LOGO_SIZE * 0.5f, card.y + 340f, LOGO_SIZE, LOGO_SIZE)
        val trustPillRect: UiRect = UiRect(WORLD_CX - TRUST_PILL_W * 0.5f, card.y + 216f, TRUST_PILL_W, TRUST_PILL_H)
        val privacyBtn: UiRect = UiRect(WORLD_CX - 262f, card.y + 95f, 254f, 52f)
        val rateBtn: UiRect = UiRect(WORLD_CX + 8f, card.y + 95f, 254f, 52f)
        val backBtn: UiRect = UiRect(WORLD_CX - 130f, card.y + 22f, 260f, 52f)

        val closeBtnHit: UiRect = closeBtn.expandedToMinTouch()
        val privacyBtnHit: UiRect = privacyBtn.expandedToMinTouch()
        val rateBtnHit: UiRect = rateBtn.expandedToMinTouch()
        val backBtnHit: UiRect = backBtn.expandedToMinTouch()

        val APP_NAME_Y: Float = card.y + 312f
        val VERSION_Y: Float = card.y + 272f
        val FOOTER_Y: Float = card.y + 188f

        const val APP_NAME_TEXT: String = "RETRO DIGGER"
        const val TRUST_TEXT: String = "OFFLINE - AD-FREE - NO DATA COLLECTED"
        const val FOOTER_TEXT: String = "16-BIT ARCADE TUNNELING ACTION - MIT LICENSE"
        const val PRIVACY_TEXT: String = "PRIVACY POLICY"
        const val RATE_TEXT: String = "RATE ON PLAY"
        const val BACK_TEXT: String = "BACK"
    }

    object ConfirmReset {
        const val CARD_W: Float = 468f
        const val CARD_H: Float = 236f
        val card: UiRect = UiRect(WORLD_CX - CARD_W * 0.5f, 126f, CARD_W, CARD_H)
        val cancelBtn: UiRect = UiRect(WORLD_CX - 204f, card.y + 24f, 196f, 52f)
        val resetBtn: UiRect = UiRect(WORLD_CX + 8f, card.y + 24f, 196f, 52f)
        val cancelBtnHit: UiRect = cancelBtn.expandedToMinTouch()
        val resetBtnHit: UiRect = resetBtn.expandedToMinTouch()

        val TITLE_Y: Float = card.y + 186f
        val BODY_Y: Float = card.y + 128f

        const val TITLE_TEXT: String = "RESET HIGH SCORE?"
        const val BODY_TEXT: String = "THIS CLEARS YOUR SAVED BEST SCORE."
        const val CANCEL_TEXT: String = "CANCEL"
        const val RESET_TEXT: String = "RESET"
    }

    object Splash {
        const val MASCOT_Y: Float = 412f
        const val MASCOT_DRAW_W: Float = 192f
        const val STUDIO_TITLE_Y: Float = 308f
        const val PRESENTS_Y: Float = 274f
        const val DIVIDER_Y: Float = 250f
        const val GAME_TITLE_Y: Float = 206f
        const val TAGLINE_Y: Float = 160f
        const val BAR_W: Float = 240f
        const val BAR_H: Float = 5f
        const val BAR_Y: Float = 104f
        const val SKIP_HINT_Y: Float = 66f

        const val STUDIO_TITLE_TEXT: String = "HAPPY PUPPY APPS"
        const val PRESENTS_TEXT: String = "PRESENTS"
        const val GAME_TITLE_TEXT: String = "RETRO DIGGER"
        const val TAGLINE_TEXT: String = "CARVE TUNNELS. DROP BAGS. GUARD THE GOLD."
        const val SKIP_HINT_TEXT: String = "TAP TO SKIP"
    }
}
