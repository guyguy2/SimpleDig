package com.happypuppy.simpledig.ui

import com.happypuppy.simpledig.sim.ControlMode
import com.happypuppy.simpledig.sim.DigConstants
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import kotlin.math.sqrt

/**
 * Glyph-accurate typography, containment, non-overlap, and >= 48 touch-target verification
 * against the real `arcade_ui.fnt` atlas for every Retro Digger screen, modal, HUD, and control.
 */
class DigUiTypographyAndLayoutTest {

    companion object {
        private lateinit var glyphAdvance: Map<Int, Int>

        @JvmStatic
        @BeforeClass
        fun loadArcadeFontMetrics() {
            val fnt = resolveFile("src/main/assets/fonts/arcade_ui.fnt")
            val charLine = Regex("""char id=(\d+).*?xadvance=(\d+)""")
            val map = HashMap<Int, Int>(128)
            fnt.forEachLine { line ->
                val m = charLine.find(line)
                if (m != null) {
                    map[m.groupValues[1].toInt()] = m.groupValues[2].toInt()
                }
            }
            assertTrue("Expected >= 95 ASCII glyphs in arcade_ui.fnt, got ${map.size}", map.size >= 95)
            glyphAdvance = map
        }

        private fun resolveFile(relPath: String): File {
            val candidates = listOf(File(relPath), File("app/$relPath"))
            return candidates.firstOrNull { it.exists() }
                ?: error("$relPath not found from ${File(".").absolutePath}")
        }
    }

    private fun textWidth(text: String, scale: Float): Float {
        if (text.isEmpty()) return 0f
        val atlasPx = text.sumOf { ch ->
            glyphAdvance[ch.code] ?: error("Glyph '$ch' (${ch.code}) missing from arcade_ui.fnt")
        } + DigUiTypography.ATLAS_GLYPH_OVERHANG.toInt()
        return atlasPx * scale
    }

    private fun emHeight(scale: Float): Float = DigUiTypography.ATLAS_EM_SIZE * scale

    private fun bandTop(centerY: Float, scale: Float): Float = centerY + emHeight(scale) * 0.5f

    private fun bandBottom(centerY: Float, scale: Float): Float = centerY - emHeight(scale) * 0.5f

    private fun assertFitsCentered(
        tag: String,
        text: String,
        scale: Float,
        containerW: Float,
        minPadEachSide: Float = 12f,
    ) {
        val w = textWidth(text, scale)
        assertTrue(
            "$tag: '$text' width ($w) exceeds container ($containerW) with ${minPadEachSide}u pad each side",
            w <= containerW - minPadEachSide * 2f,
        )
    }

    private fun assertFitsCenteredWithIcon(
        tag: String,
        text: String,
        scale: Float,
        containerW: Float,
        minPadEachSide: Float = 12f,
    ) {
        val w = DigUiTypography.BUTTON_ICON_W + DigUiTypography.BUTTON_ICON_GAP + textWidth(text, scale)
        assertTrue(
            "$tag: icon + '$text' width ($w) exceeds container ($containerW) with ${minPadEachSide}u pad each side",
            w <= containerW - minPadEachSide * 2f,
        )
    }

    private fun assertTouchTarget(tag: String, rect: UiRect) {
        assertTrue(
            "$tag width (${rect.w}) < ${DigUiTypography.MIN_TOUCH_TARGET}",
            rect.w >= DigUiTypography.MIN_TOUCH_TARGET,
        )
        assertTrue(
            "$tag height (${rect.h}) < ${DigUiTypography.MIN_TOUCH_TARGET}",
            rect.h >= DigUiTypography.MIN_TOUCH_TARGET,
        )
    }

    private fun assertContained(outer: UiRect, inner: UiRect, tag: String) {
        assertTrue(
            "$tag ($inner) must stay inside ($outer)",
            inner.x >= outer.x - 0.01f &&
                inner.y >= outer.y - 0.01f &&
                inner.right <= outer.right + 0.01f &&
                inner.top <= outer.top + 0.01f,
        )
    }

    private fun assertDisjoint(rects: List<Pair<String, UiRect>>, screenTag: String, minGap: Float = 8f) {
        for (i in rects.indices) {
            for (j in i + 1 until rects.size) {
                val (n1, r1) = rects[i]
                val (n2, r2) = rects[j]
                val gapX = maxOf(r2.x - r1.right, r1.x - r2.right)
                val gapY = maxOf(r2.y - r1.top, r1.y - r2.top)
                assertTrue(
                    "$screenTag: $n1 ($r1) and $n2 ($r2) must be separated by >= ${minGap}u (gapX=$gapX, gapY=$gapY)",
                    gapX >= minGap - 0.01f || gapY >= minGap - 0.01f,
                )
            }
        }
    }

    private fun assertVerticalOrder(
        tag: String,
        bands: List<Triple<String, Float, Float>>,
        minGap: Float = 8f,
    ) {
        for (i in 0 until bands.size - 1) {
            val (upperName, _, upperBottom) = bands[i]
            val (lowerName, lowerTop, _) = bands[i + 1]
            val gap = upperBottom - lowerTop
            assertTrue(
                "$tag: $upperName bottom ($upperBottom) crowds $lowerName top ($lowerTop), gap=$gap < $minGap",
                gap >= minGap - 0.01f,
            )
        }
    }

    @Test
    fun typographyTokensMeetTargetRangesAndStayCrisp() {
        for ((name, scale) in DigUiTypography.allScaleTokens) {
            assertTrue(
                "$name ($scale) must stay <= ${DigUiTypography.MAX_CRISP_SCALE}",
                scale <= DigUiTypography.MAX_CRISP_SCALE,
            )
            assertTrue("$name ($scale) must be >= 0.44", scale >= 0.44f)
        }

        // Settings rows & secondary/About/Reset buttons: 0.52-0.56 (14.3-15.4 sp)
        assertTrue("SETTINGS_ROW out of 0.52..0.56", DigUiTypography.SETTINGS_ROW in 0.52f..0.56f)
        assertTrue("SECONDARY_CTA out of 0.52..0.56", DigUiTypography.SECONDARY_CTA in 0.52f..0.56f)
        assertTrue("CONFIRM_CTA out of 0.52..0.56", DigUiTypography.CONFIRM_CTA in 0.52f..0.56f)

        // Primary CTAs: 0.56-0.62 (15.4-17.0 sp)
        assertTrue("PRIMARY_CTA out of 0.56..0.62", DigUiTypography.PRIMARY_CTA in 0.56f..0.62f)

        // Taglines/hints/About version+trust+footer/Splash skip: 0.44-0.48 (12.1-13.2 sp)
        assertTrue("BODY_SUBTITLE out of 0.44..0.48", DigUiTypography.BODY_SUBTITLE in 0.44f..0.48f)
        assertTrue("HINT_CAPTION out of 0.44..0.48", DigUiTypography.HINT_CAPTION in 0.44f..0.48f)

        // HUD Pause & Fire button bumped above legacy 0.42/0.44
        assertTrue("HUD_PAUSE must be >= 0.50", DigUiTypography.HUD_PAUSE >= 0.50f)
        assertTrue("FIRE_BUTTON must be >= 0.50", DigUiTypography.FIRE_BUTTON >= 0.50f)
    }

    @Test
    fun settingsModalTouchTargetsRowsAndGlyphsFitCleanly() {
        val s = DigUiLayout.Settings
        val playArea = UiRect(0f, 0f, DigUiLayout.WORLD_W, DigUiLayout.PLAY_AREA_H)
        assertContained(playArea, s.card, "Settings card")

        val controls = listOf(
            "closeBtn" to s.closeBtn,
            "soundRow" to s.soundRow,
            "musicRow" to s.musicRow,
            "hapticsRow" to s.hapticsRow,
            "reducedMotionRow" to s.reducedMotionRow,
            "controlsRow" to s.controlsRow,
            "resetBestRow" to s.resetBestRow,
            "aboutRow" to s.aboutRow,
            "doneBtn" to s.doneBtn,
        )
        controls.forEach { (name, rect) ->
            assertTouchTarget("Settings $name", rect)
            assertContained(s.card, rect, "Settings $name")
        }
        assertDisjoint(controls, "Settings", minGap = 8f)

        // Every toggle row leading icon + label + worst-case value must fit with generous separation
        val toggleRows = listOf(
            Triple(s.SOUND_LABEL, listOf("ON", "OFF"), s.soundRow),
            Triple(s.MUSIC_LABEL, listOf("ON", "OFF"), s.musicRow),
            Triple(s.HAPTICS_LABEL, listOf("ON", "OFF"), s.hapticsRow),
            Triple(s.REDUCED_MOTION_LABEL, listOf("ON", "OFF"), s.reducedMotionRow),
            Triple(s.CONTROLS_LABEL, ControlMode.entries.map { it.label }, s.controlsRow),
        )
        for ((label, values, rect) in toggleRows) {
            val innerW = rect.w - s.ROW_TEXT_INSET_X - s.ROW_VALUE_INSET_X
            for (value in values) {
                val combined = textWidth(label, DigUiTypography.SETTINGS_ROW) +
                    textWidth(value, DigUiTypography.SETTINGS_ROW)
                assertTrue(
                    "Settings '$label' / '$value' combined=$combined crowds innerW=$innerW",
                    combined <= innerW - 20f,
                )
            }
            assertTrue(
                "Settings '$label' text height fits row height (${rect.h})",
                emHeight(DigUiTypography.SETTINGS_ROW) <= rect.h - 16f,
            )
        }

        assertFitsCentered("Settings title", s.TITLE_TEXT, DigUiTypography.MODAL_TITLE, s.card.w)
        assertFitsCentered("Settings reset", s.RESET_BEST_TEXT, DigUiTypography.SECONDARY_CTA, s.resetBestRow.w)
        assertFitsCenteredWithIcon("Settings about", s.ABOUT_TEXT, DigUiTypography.SECONDARY_CTA, s.aboutRow.w)
        assertFitsCentered("Settings done", s.DONE_TEXT, DigUiTypography.PRIMARY_CTA, s.doneBtn.w)

        assertVerticalOrder(
            "Settings stack",
            listOf(
                Triple("cardTop", s.card.top, s.card.top),
                Triple("title", bandTop(s.TITLE_Y, DigUiTypography.MODAL_TITLE), bandBottom(s.TITLE_Y, DigUiTypography.MODAL_TITLE)),
                Triple("audioRow", s.soundRow.top, s.soundRow.y),
                Triple("a11yRow", s.hapticsRow.top, s.hapticsRow.y),
                Triple("controlsRow", s.controlsRow.top, s.controlsRow.y),
                Triple("actionsRow", s.resetBestRow.top, s.resetBestRow.y),
                Triple("doneBtn", s.doneBtn.top, s.doneBtn.y),
                Triple("cardBottom", s.card.y, s.card.y),
            ),
            minGap = 10f,
        )
    }

    @Test
    fun aboutModalWidenedCardTrustPillAndButtonsFitCleanly() {
        val a = DigUiLayout.About
        val playArea = UiRect(0f, 0f, DigUiLayout.WORLD_W, DigUiLayout.PLAY_AREA_H)
        assertContained(playArea, a.card, "About card")
        assertTrue("About card width (${a.card.w}) must be >= 540", a.card.w >= 540f)
        assertTrue("About trust pill width (${a.trustPillRect.w}) must be >= 460", a.trustPillRect.w >= 460f)

        val controls = listOf(
            "closeBtn" to a.closeBtn,
            "privacyBtn" to a.privacyBtn,
            "rateBtn" to a.rateBtn,
            "backBtn" to a.backBtn,
        )
        controls.forEach { (name, rect) ->
            assertTouchTarget("About $name", rect)
            assertContained(a.card, rect, "About $name")
        }
        assertDisjoint(controls, "About", minGap = 8f)
        assertContained(a.card, a.logoRect, "About logo")
        assertContained(a.card, a.trustPillRect, "About trustPill")

        assertFitsCentered("About app name", a.APP_NAME_TEXT, DigUiTypography.ABOUT_APP_NAME, a.card.w)
        assertFitsCentered(
            "About version",
            "v10.10.10 (1000) - HAPPY PUPPY APPS",
            DigUiTypography.BODY_SUBTITLE,
            a.card.w,
            minPadEachSide = 16f,
        )
        val trustW = textWidth(a.TRUST_TEXT, DigUiTypography.BODY_SUBTITLE)
        assertTrue(
            "About trust text ($trustW) must fit unclamped inside TRUST_TEXT_MAX_W (${a.TRUST_TEXT_MAX_W})",
            trustW <= a.TRUST_TEXT_MAX_W,
        )
        assertFitsCentered("About trust pill", a.TRUST_TEXT, DigUiTypography.BODY_SUBTITLE, a.trustPillRect.w, minPadEachSide = 24f)
        assertTrue(
            "About trust text height fits pill (${a.trustPillRect.h})",
            emHeight(DigUiTypography.BODY_SUBTITLE) <= a.trustPillRect.h - 12f,
        )
        assertFitsCentered("About footer", a.FOOTER_TEXT, DigUiTypography.HINT_CAPTION, a.card.w, minPadEachSide = 16f)
        assertFitsCenteredWithIcon("About privacy", a.PRIVACY_TEXT, DigUiTypography.SECONDARY_CTA, a.privacyBtn.w)
        assertFitsCenteredWithIcon("About rate", a.RATE_TEXT, DigUiTypography.SECONDARY_CTA, a.rateBtn.w)
        assertFitsCenteredWithIcon("About back", a.BACK_TEXT, DigUiTypography.PRIMARY_CTA, a.backBtn.w)

        assertVerticalOrder(
            "About stack",
            listOf(
                Triple("cardTop", a.card.top, a.card.top),
                Triple("logo", a.logoRect.top, a.logoRect.y),
                Triple("appName", bandTop(a.APP_NAME_Y, DigUiTypography.ABOUT_APP_NAME), bandBottom(a.APP_NAME_Y, DigUiTypography.ABOUT_APP_NAME)),
                Triple("version", bandTop(a.VERSION_Y, DigUiTypography.BODY_SUBTITLE), bandBottom(a.VERSION_Y, DigUiTypography.BODY_SUBTITLE)),
                Triple("trustPill", a.trustPillRect.top, a.trustPillRect.y),
                Triple("footer", bandTop(a.FOOTER_Y, DigUiTypography.HINT_CAPTION), bandBottom(a.FOOTER_Y, DigUiTypography.HINT_CAPTION)),
                Triple("actionBtns", a.privacyBtn.top, a.privacyBtn.y),
                Triple("backBtn", a.backBtn.top, a.backBtn.y),
                Triple("cardBottom", a.card.y, a.card.y),
            ),
            minGap = 10f,
        )
    }

    @Test
    fun readyPausedLevelCompleteGameOverAndConfirmResetModalsFitCleanly() {
        val playArea = UiRect(0f, 0f, DigUiLayout.WORLD_W, DigUiLayout.PLAY_AREA_H)

        // Ready modal
        val r = DigUiLayout.Ready
        assertContained(playArea, r.card, "Ready card")
        val readyBtns = listOf("start" to r.startBtn, "settings" to r.settingsBtn)
        readyBtns.forEach { (n, b) ->
            assertTouchTarget("Ready $n", b)
            assertContained(r.card, b, "Ready $n")
        }
        assertDisjoint(readyBtns, "Ready")
        assertFitsCentered("Ready title", r.TITLE_TEXT, DigUiTypography.TITLE_HERO, r.card.w)
        assertFitsCentered("Ready tagline", r.TAGLINE_TEXT, DigUiTypography.BODY_SUBTITLE, r.card.w, minPadEachSide = 16f)
        assertFitsCentered("Ready arcade hint", r.HINT_ARCADE_PAD, DigUiTypography.HINT_CAPTION, r.card.w, minPadEachSide = 16f)
        assertFitsCentered("Ready swipe hint", r.HINT_SWIPE_FIRE, DigUiTypography.HINT_CAPTION, r.card.w, minPadEachSide = 16f)
        assertFitsCentered("Ready hi", "HIGH SCORE: 999999", DigUiTypography.MODAL_STAT, r.card.w)
        assertFitsCentered("Ready start", r.START_TEXT, DigUiTypography.PRIMARY_CTA, r.startBtn.w)
        assertFitsCenteredWithIcon("Ready settings", r.SETTINGS_TEXT, DigUiTypography.SECONDARY_CTA, r.settingsBtn.w)
        assertVerticalOrder(
            "Ready stack",
            listOf(
                Triple("top", r.card.top, r.card.top),
                Triple("title", bandTop(r.TITLE_Y, DigUiTypography.TITLE_HERO), bandBottom(r.TITLE_Y, DigUiTypography.TITLE_HERO)),
                Triple("tagline", bandTop(r.TAGLINE_Y, DigUiTypography.BODY_SUBTITLE), bandBottom(r.TAGLINE_Y, DigUiTypography.BODY_SUBTITLE)),
                Triple("hint", bandTop(r.HINT_Y, DigUiTypography.HINT_CAPTION), bandBottom(r.HINT_Y, DigUiTypography.HINT_CAPTION)),
                Triple("hi", bandTop(r.HIGH_SCORE_Y, DigUiTypography.MODAL_STAT), bandBottom(r.HIGH_SCORE_Y, DigUiTypography.MODAL_STAT)),
                Triple("start", r.startBtn.top, r.startBtn.y),
                Triple("settings", r.settingsBtn.top, r.settingsBtn.y),
                Triple("bottom", r.card.y, r.card.y),
            ),
            minGap = 10f,
        )

        // Paused modal
        val p = DigUiLayout.Paused
        assertContained(playArea, p.card, "Paused card")
        val pausedBtns = listOf("resume" to p.resumeBtn, "settings" to p.settingsBtn, "restart" to p.restartBtn)
        pausedBtns.forEach { (n, b) ->
            assertTouchTarget("Paused $n", b)
            assertContained(p.card, b, "Paused $n")
        }
        assertDisjoint(pausedBtns, "Paused")
        assertFitsCentered("Paused title", p.TITLE_TEXT, DigUiTypography.MODAL_TITLE, p.card.w)
        assertFitsCentered("Paused stats", "SCORE 999999   |   LEVEL 99", DigUiTypography.MODAL_STAT, p.card.w)
        assertFitsCentered("Paused resume", p.RESUME_TEXT, DigUiTypography.PRIMARY_CTA, p.resumeBtn.w)
        assertFitsCenteredWithIcon("Paused settings", p.SETTINGS_TEXT, DigUiTypography.SECONDARY_CTA, p.settingsBtn.w)
        assertFitsCenteredWithIcon("Paused restart", p.RESTART_TEXT, DigUiTypography.SECONDARY_CTA, p.restartBtn.w)
        assertVerticalOrder(
            "Paused stack",
            listOf(
                Triple("top", p.card.top, p.card.top),
                Triple("title", bandTop(p.TITLE_Y, DigUiTypography.MODAL_TITLE), bandBottom(p.TITLE_Y, DigUiTypography.MODAL_TITLE)),
                Triple("stats", bandTop(p.STATS_Y, DigUiTypography.MODAL_STAT), bandBottom(p.STATS_Y, DigUiTypography.MODAL_STAT)),
                Triple("resume", p.resumeBtn.top, p.resumeBtn.y),
                Triple("settings", p.settingsBtn.top, p.settingsBtn.y),
                Triple("restart", p.restartBtn.top, p.restartBtn.y),
                Triple("bottom", p.card.y, p.card.y),
            ),
            minGap = 10f,
        )

        // Level Complete banner
        val lc = DigUiLayout.LevelComplete
        assertContained(playArea, lc.card, "LevelComplete card")
        assertFitsCentered("Stage title", "STAGE 99 CLEAR!", DigUiTypography.STAGE_CLEAR_TITLE, lc.card.w)
        assertFitsCentered("Stage sub", lc.SUBTITLE_TEXT, DigUiTypography.STAGE_CLEAR_SUB, lc.card.w)
        assertVerticalOrder(
            "LevelComplete stack",
            listOf(
                Triple("top", lc.card.top, lc.card.top),
                Triple("title", bandTop(lc.TITLE_Y, DigUiTypography.STAGE_CLEAR_TITLE), bandBottom(lc.TITLE_Y, DigUiTypography.STAGE_CLEAR_TITLE)),
                Triple("sub", bandTop(lc.SUBTITLE_Y, DigUiTypography.STAGE_CLEAR_SUB), bandBottom(lc.SUBTITLE_Y, DigUiTypography.STAGE_CLEAR_SUB)),
                Triple("bottom", lc.card.y, lc.card.y),
            ),
            minGap = 16f,
        )

        // Game Over modal
        val g = DigUiLayout.GameOver
        assertContained(playArea, g.card, "GameOver card")
        val goBtns = listOf("playAgain" to g.playAgainBtn, "mainMenu" to g.mainMenuBtn)
        goBtns.forEach { (n, b) ->
            assertTouchTarget("GameOver $n", b)
            assertContained(g.card, b, "GameOver $n")
        }
        assertDisjoint(goBtns, "GameOver")
        assertFitsCentered("GameOver title", g.TITLE_TEXT, DigUiTypography.GAME_OVER_TITLE, g.card.w)
        assertFitsCentered("GameOver best", g.NEW_BEST_TEXT, DigUiTypography.MODAL_STAT, g.card.w)
        assertFitsCentered("GameOver reached", "REACHED LEVEL 99", DigUiTypography.BODY_SUBTITLE, g.card.w)
        assertFitsCentered("GameOver final", "FINAL SCORE: 999999", DigUiTypography.STAT_HIGHLIGHT, g.card.w)
        assertFitsCentered("GameOver hi", "HIGH SCORE: 999999", DigUiTypography.BODY_SUBTITLE, g.card.w)
        assertFitsCentered("GameOver playAgain", g.PLAY_AGAIN_TEXT, DigUiTypography.PRIMARY_CTA, g.playAgainBtn.w)
        assertFitsCenteredWithIcon("GameOver mainMenu", g.MAIN_MENU_TEXT, DigUiTypography.SECONDARY_CTA, g.mainMenuBtn.w)
        assertVerticalOrder(
            "GameOver stack",
            listOf(
                Triple("top", g.card.top, g.card.top),
                Triple("title", bandTop(g.TITLE_Y, DigUiTypography.GAME_OVER_TITLE), bandBottom(g.TITLE_Y, DigUiTypography.GAME_OVER_TITLE)),
                Triple("sub", bandTop(g.SUBTITLE_Y, DigUiTypography.MODAL_STAT), bandBottom(g.SUBTITLE_Y, DigUiTypography.MODAL_STAT)),
                Triple("final", bandTop(g.FINAL_SCORE_Y, DigUiTypography.STAT_HIGHLIGHT), bandBottom(g.FINAL_SCORE_Y, DigUiTypography.STAT_HIGHLIGHT)),
                Triple("hi", bandTop(g.HIGH_SCORE_Y, DigUiTypography.BODY_SUBTITLE), bandBottom(g.HIGH_SCORE_Y, DigUiTypography.BODY_SUBTITLE)),
                Triple("playAgain", g.playAgainBtn.top, g.playAgainBtn.y),
                Triple("mainMenu", g.mainMenuBtn.top, g.mainMenuBtn.y),
                Triple("bottom", g.card.y, g.card.y),
            ),
            minGap = 10f,
        )

        // Confirm Reset modal
        val c = DigUiLayout.ConfirmReset
        assertContained(playArea, c.card, "ConfirmReset card")
        val confirmBtns = listOf("cancel" to c.cancelBtn, "reset" to c.resetBtn)
        confirmBtns.forEach { (n, b) ->
            assertTouchTarget("ConfirmReset $n", b)
            assertContained(c.card, b, "ConfirmReset $n")
        }
        assertDisjoint(confirmBtns, "ConfirmReset")
        assertFitsCentered("Confirm title", c.TITLE_TEXT, DigUiTypography.CONFIRM_TITLE, c.card.w)
        assertFitsCentered("Confirm body", c.BODY_TEXT, DigUiTypography.BODY_SUBTITLE, c.card.w, minPadEachSide = 16f)
        assertFitsCentered("Confirm cancel", c.CANCEL_TEXT, DigUiTypography.CONFIRM_CTA, c.cancelBtn.w)
        assertFitsCentered("Confirm reset", c.RESET_TEXT, DigUiTypography.CONFIRM_CTA, c.resetBtn.w)
        assertVerticalOrder(
            "ConfirmReset stack",
            listOf(
                Triple("top", c.card.top, c.card.top),
                Triple("title", bandTop(c.TITLE_Y, DigUiTypography.CONFIRM_TITLE), bandBottom(c.TITLE_Y, DigUiTypography.CONFIRM_TITLE)),
                Triple("body", bandTop(c.BODY_Y, DigUiTypography.BODY_SUBTITLE), bandBottom(c.BODY_Y, DigUiTypography.BODY_SUBTITLE)),
                Triple("btns", c.cancelBtn.top, c.cancelBtn.y),
                Triple("bottom", c.card.y, c.card.y),
            ),
            minGap = 12f,
        )
    }

    @Test
    fun topHudAndFireButtonFitWithoutOverlapAcrossViewports() {
        val viewports = listOf(
            Triple(0f, 960f, "16:9"),
            Triple(-108f, 1176f, "20:9"),
            Triple(-120f, 1200f, "20.5:9"),
        )
        for ((leftX, worldW, tag) in viewports) {
            val hudY = DigUiLayout.WORLD_H - DigUiLayout.HUD_HEIGHT
            val hudRect = UiRect(leftX, hudY, worldW, DigUiLayout.HUD_HEIGHT)
            val pauseRect = DigUiLayout.Hud.pauseRect(leftX, 0f, worldW, DigUiLayout.WORLD_H)
            assertTouchTarget("HUD@$tag pause", pauseRect)
            assertContained(hudRect, pauseRect, "HUD@$tag pause")

            val safeLeft = leftX + DigUiLayout.Hud.SAFE_INSET_X
            val scoreRight = safeLeft + textWidth("SCORE 999999", DigUiTypography.HUD_SCORE)
            val hiX = safeLeft + DigUiLayout.Hud.HI_SCORE_OFFSET_X
            val hiRight = hiX + textWidth("HI 999999", DigUiTypography.HUD_META)
            val levelRight = DigUiLayout.Hud.LEVEL_X + textWidth("LEVEL 99", DigUiTypography.HUD_META)
            val livesRight = DigUiLayout.Hud.LIVES_START_X +
                (DigConstants.MAX_LIVES - 1) * DigUiLayout.Hud.LIVES_STEP_X +
                DigUiLayout.Hud.LIFE_BADGE_W
            val bonusRight = DigUiLayout.Hud.BONUS_X + textWidth("BONUS!", DigUiTypography.HUD_META)

            assertTrue("HUD@$tag SCORE clears HI", scoreRight <= hiX - 16f)
            assertTrue("HUD@$tag HI clears LEVEL", hiRight <= DigUiLayout.Hud.LEVEL_X - 16f)
            assertTrue("HUD@$tag LEVEL clears lives", levelRight <= DigUiLayout.Hud.LIVES_START_X - 16f)
            assertTrue("HUD@$tag lives clear BONUS!", livesRight <= DigUiLayout.Hud.BONUS_X - 16f)
            assertTrue("HUD@$tag BONUS! clears PAUSE", bonusRight <= pauseRect.x - 16f)

            val textY = hudY + DigUiLayout.Hud.TEXT_OFFSET_Y
            assertTrue(
                "HUD@$tag score text fits vertically inside HUD",
                bandTop(textY, DigUiTypography.HUD_SCORE) <= hudRect.top - 6f &&
                    bandBottom(textY, DigUiTypography.HUD_SCORE) >= hudRect.y + 6f,
            )
        }

        // Fire / Wait circular control fits label inside inner circle chord and meets >= 48 touch diameter
        val fb = DigUiLayout.FireButton
        assertTrue("Fire hit diameter >= 48", fb.HIT_RADIUS * 2f >= DigUiTypography.MIN_TOUCH_TARGET)
        val halfCap = emHeight(DigUiTypography.FIRE_BUTTON) * 0.5f
        val innerChord = 2f * sqrt(fb.INNER_RADIUS * fb.INNER_RADIUS - halfCap * halfCap)
        for (label in listOf(fb.READY_TEXT, fb.WAIT_TEXT)) {
            val w = textWidth(label, DigUiTypography.FIRE_BUTTON)
            assertTrue(
                "Fire button '$label' width ($w) exceeds inner circle chord ($innerChord) with 16u total pad",
                w <= innerChord - 16f,
            )
        }
    }

    @Test
    fun startupSplashTextFitsWithoutOverlap() {
        val sp = DigUiLayout.Splash
        assertFitsCentered("Splash studio", sp.STUDIO_TITLE_TEXT, DigUiTypography.STUDIO_TITLE, DigUiLayout.WORLD_W)
        assertFitsCentered("Splash presents", sp.PRESENTS_TEXT, DigUiTypography.BODY_SUBTITLE, DigUiLayout.WORLD_W)
        assertFitsCentered("Splash title", sp.GAME_TITLE_TEXT, DigUiTypography.TITLE_HERO, DigUiLayout.WORLD_W)
        assertFitsCentered("Splash tagline", sp.TAGLINE_TEXT, DigUiTypography.BODY_SUBTITLE, DigUiLayout.WORLD_W)
        assertFitsCentered("Splash skip", sp.SKIP_HINT_TEXT, DigUiTypography.HINT_CAPTION, DigUiLayout.WORLD_W)

        // happy_puppy_mascot.png is 512x341 -> drawH = 192 * 341 / 512 = 127.875
        val mascotHalfH = (sp.MASCOT_DRAW_W * (341f / 512f)) * 0.5f
        assertVerticalOrder(
            "StartupSplash stack",
            listOf(
                Triple("top", DigUiLayout.WORLD_H, DigUiLayout.WORLD_H),
                Triple("mascot", sp.MASCOT_Y + mascotHalfH, sp.MASCOT_Y - mascotHalfH),
                Triple("studio", bandTop(sp.STUDIO_TITLE_Y, DigUiTypography.STUDIO_TITLE), bandBottom(sp.STUDIO_TITLE_Y, DigUiTypography.STUDIO_TITLE)),
                Triple("presents", bandTop(sp.PRESENTS_Y, DigUiTypography.BODY_SUBTITLE), bandBottom(sp.PRESENTS_Y, DigUiTypography.BODY_SUBTITLE)),
                Triple("divider", sp.DIVIDER_Y + 1.5f, sp.DIVIDER_Y - 1.5f),
                Triple("title", bandTop(sp.GAME_TITLE_Y, DigUiTypography.TITLE_HERO), bandBottom(sp.GAME_TITLE_Y, DigUiTypography.TITLE_HERO)),
                Triple("tagline", bandTop(sp.TAGLINE_Y, DigUiTypography.BODY_SUBTITLE), bandBottom(sp.TAGLINE_Y, DigUiTypography.BODY_SUBTITLE)),
                Triple("bar", sp.BAR_Y + sp.BAR_H, sp.BAR_Y),
                Triple("skip", bandTop(sp.SKIP_HINT_Y, DigUiTypography.HINT_CAPTION), bandBottom(sp.SKIP_HINT_Y, DigUiTypography.HINT_CAPTION)),
                Triple("bottom", 0f, 0f),
            ),
            minGap = 12f,
        )
    }

    @Test
    fun digUiLayoutRemainsPureKotlinWithZeroFrameworkImports() {
        val src = resolveFile("src/main/java/com/happypuppy/simpledig/ui/DigUiLayout.kt").readText()
        assertFalse("DigUiLayout must not import com.badlogic.gdx", src.contains("import com.badlogic.gdx"))
        assertFalse("DigUiLayout must not import android.", src.contains("import android."))
    }
}
