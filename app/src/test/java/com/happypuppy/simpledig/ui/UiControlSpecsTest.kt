package com.happypuppy.simpledig.ui

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-Kotlin verification for physical >= 48dp touch targets (F7: >= 64u on 411dp-tall landscape
 * phones under ExtendViewport(960, 540)) and display-cutout / gesture safe-area layout (F6).
 */
class UiControlSpecsTest {

    private val minPhysicalU = DigUiTypography.MIN_PHYSICAL_TOUCH_TARGET

    private fun assertPhysicalHitTarget(
        tag: String,
        visual: UiRect,
        hit: UiRect,
        container: UiRect,
    ) {
        assertTrue("$tag hit width (${hit.w}) must be >= $minPhysicalU", hit.w >= minPhysicalU)
        assertTrue("$tag hit height (${hit.h}) must be >= $minPhysicalU", hit.h >= minPhysicalU)
        assertTrue(
            "$tag visual ($visual) must be contained within hit rect ($hit)",
            visual.x >= hit.x - 0.01f &&
                visual.y >= hit.y - 0.01f &&
                visual.right <= hit.right + 0.01f &&
                visual.top <= hit.top + 0.01f,
        )
        assertTrue(
            "$tag hit rect ($hit) must remain inside container ($container)",
            hit.x >= container.x - 0.01f &&
                hit.y >= container.y - 0.01f &&
                hit.right <= container.right + 0.01f &&
                hit.top <= container.top + 0.01f,
        )
    }

    private fun assertHitRectsNonOverlapping(screenTag: String, targets: List<Pair<String, UiRect>>) {
        for (i in targets.indices) {
            for (j in i + 1 until targets.size) {
                val (n1, r1) = targets[i]
                val (n2, r2) = targets[j]
                val separatedX = r1.right <= r2.x - 0.01f || r2.right <= r1.x - 0.01f
                val separatedY = r1.top <= r2.y - 0.01f || r2.top <= r1.y - 0.01f
                assertTrue(
                    "$screenTag: hit rects $n1 ($r1) and $n2 ($r2) must not overlap",
                    separatedX || separatedY,
                )
            }
        }
    }

    @Test
    fun physicalTouchFloorEqualsAtLeast48DpOnPixel10Landscape() {
        val pixel10LandscapeHeightDp = 411f
        val dpPerWorldUnit = pixel10LandscapeHeightDp / DigUiLayout.WORLD_H
        val physicalDp = minPhysicalU * dpPerWorldUnit
        assertTrue(
            "MIN_PHYSICAL_TOUCH_TARGET ($minPhysicalU) renders at ${physicalDp}dp < 48dp",
            physicalDp >= 48f,
        )
    }

    @Test
    fun allModalAndHudInteractiveControlsMeet64uPhysicalFloorWithoutOverlap() {
        val world = UiRect(0f, 0f, DigUiLayout.WORLD_W, DigUiLayout.WORLD_H)

        // HUD Pause + gameplay Fire button
        val hudLayout = DigUiLayout.Hud.computeLayout(0f, 0f, DigUiLayout.WORLD_W, DigUiLayout.WORLD_H)
        val fireVisual = DigUiLayout.FireButton.fireRect(0f, 0f, DigUiLayout.WORLD_W, DigUiLayout.WORLD_H)
        val fireHit = DigUiLayout.FireButton.fireHitRect(0f, 0f, DigUiLayout.WORLD_W, DigUiLayout.WORLD_H)
        assertPhysicalHitTarget("HUD pause", hudLayout.pauseVisualRect, hudLayout.pauseHitRect, world)
        assertPhysicalHitTarget("Gameplay fire", fireVisual, fireHit, world)
        assertHitRectsNonOverlapping(
            "HUD",
            listOf(
                "pause" to hudLayout.pauseHitRect,
                "fire" to fireHit,
            ),
        )

        // Ready modal
        val r = DigUiLayout.Ready
        val readyHits = listOf(
            Triple("start", r.startBtn, r.startBtnHit),
            Triple("settings", r.settingsBtn, r.settingsBtnHit),
        )
        readyHits.forEach { (n, v, h) -> assertPhysicalHitTarget("Ready.$n", v, h, r.card) }
        assertHitRectsNonOverlapping("Ready", readyHits.map { it.first to it.third })

        // Paused modal
        val p = DigUiLayout.Paused
        val pausedHits = listOf(
            Triple("resume", p.resumeBtn, p.resumeBtnHit),
            Triple("settings", p.settingsBtn, p.settingsBtnHit),
            Triple("restart", p.restartBtn, p.restartBtnHit),
        )
        pausedHits.forEach { (n, v, h) -> assertPhysicalHitTarget("Paused.$n", v, h, p.card) }
        assertHitRectsNonOverlapping("Paused", pausedHits.map { it.first to it.third })

        // GameOver modal
        val g = DigUiLayout.GameOver
        val goHits = listOf(
            Triple("playAgain", g.playAgainBtn, g.playAgainBtnHit),
            Triple("mainMenu", g.mainMenuBtn, g.mainMenuBtnHit),
        )
        goHits.forEach { (n, v, h) -> assertPhysicalHitTarget("GameOver.$n", v, h, g.card) }
        assertHitRectsNonOverlapping("GameOver", goHits.map { it.first to it.third })

        // Settings modal (all 9 interactive targets)
        val s = DigUiLayout.Settings
        val settingsHits = listOf(
            Triple("close", s.closeBtn, s.closeBtnHit),
            Triple("sound", s.soundRow, s.soundRowHit),
            Triple("music", s.musicRow, s.musicRowHit),
            Triple("haptics", s.hapticsRow, s.hapticsRowHit),
            Triple("reducedMotion", s.reducedMotionRow, s.reducedMotionRowHit),
            Triple("controls", s.controlsRow, s.controlsRowHit),
            Triple("resetBest", s.resetBestRow, s.resetBestRowHit),
            Triple("about", s.aboutRow, s.aboutRowHit),
            Triple("done", s.doneBtn, s.doneBtnHit),
        )
        settingsHits.forEach { (n, v, h) -> assertPhysicalHitTarget("Settings.$n", v, h, s.card) }
        assertHitRectsNonOverlapping("Settings", settingsHits.map { it.first to it.third })

        // About modal
        val a = DigUiLayout.About
        val aboutHits = listOf(
            Triple("close", a.closeBtn, a.closeBtnHit),
            Triple("privacy", a.privacyBtn, a.privacyBtnHit),
            Triple("rate", a.rateBtn, a.rateBtnHit),
            Triple("back", a.backBtn, a.backBtnHit),
        )
        aboutHits.forEach { (n, v, h) -> assertPhysicalHitTarget("About.$n", v, h, a.card) }
        assertHitRectsNonOverlapping("About", aboutHits.map { it.first to it.third })

        // ConfirmReset modal
        val c = DigUiLayout.ConfirmReset
        val confirmHits = listOf(
            Triple("cancel", c.cancelBtn, c.cancelBtnHit),
            Triple("reset", c.resetBtn, c.resetBtnHit),
        )
        confirmHits.forEach { (n, v, h) -> assertPhysicalHitTarget("ConfirmReset.$n", v, h, c.card) }
        assertHitRectsNonOverlapping("ConfirmReset", confirmHits.map { it.first to it.third })

        // Gutter D-Pad and Fire button diameters exceed 64u
        assertTrue("D-Pad diameter >= $minPhysicalU", DigUiLayout.DPad.RADIUS * 2f >= minPhysicalU)
        assertTrue("Fire button hit diameter >= $minPhysicalU", DigUiLayout.FireButton.HIT_RADIUS * 2f >= minPhysicalU)
    }

    @Test
    fun hudAndGutterControlsStayClearOfDisplayCutoutsAndGestureSafeAreas() {
        // Pixel_10 20:9 landscape: left camera cutout (70u) + right back-gesture zone (35u) + bottom handle (30u)
        val leftX = -126f
        val worldW = 1212f
        val rightEdge = leftX + worldW
        val insetsLeftCutout = SafeAreaInsets(left = 70f, top = 0f, right = 35f, bottom = 30f)

        val hudLeft = DigUiLayout.Hud.computeLayout(leftX, 0f, worldW, DigUiLayout.WORLD_H, insetsLeftCutout)
        assertTrue("SCORE must clear left cutout", hudLeft.scoreX >= leftX + insetsLeftCutout.left)
        assertTrue("PAUSE visual must clear right gesture inset", hudLeft.pauseVisualRect.right <= rightEdge - insetsLeftCutout.right)
        assertTrue("PAUSE hit must clear right gesture inset", hudLeft.pauseHitRect.right <= rightEdge - insetsLeftCutout.right)
        assertTrue("HI must stay clear of LEVEL", hudLeft.hiX + 112f < hudLeft.levelX)
        assertTrue("BONUS must stay clear of PAUSE hit", hudLeft.bonusX + 102f < hudLeft.pauseHitRect.x)

        val guttersLeft = DigUiLayout.GutterControls.computeCenters(leftX, worldW, 0f, DigUiLayout.WORLD_H, insetsLeftCutout)
        assertTrue(
            "D-Pad outer edge must clear left display cutout",
            guttersLeft.dpadCenterX - DigUiLayout.DPad.RADIUS >= leftX + insetsLeftCutout.left,
        )
        assertTrue(
            "Fire outer edge must clear right gesture edge",
            guttersLeft.fireCenterX + DigUiLayout.FireButton.OUTER_RADIUS <= rightEdge - insetsLeftCutout.right,
        )
        assertTrue(
            "D-Pad bottom must clear bottom gesture bar",
            guttersLeft.dpadCenterY - DigUiLayout.DPad.RADIUS >= insetsLeftCutout.bottom,
        )

        // Reverse-landscape 180 deg: right display cutout (70u) + left gesture zone (35u)
        val insetsRightCutout = SafeAreaInsets(left = 35f, top = 0f, right = 70f, bottom = 30f)
        val hudRight = DigUiLayout.Hud.computeLayout(leftX, 0f, worldW, DigUiLayout.WORLD_H, insetsRightCutout)
        assertTrue("SCORE must clear left gesture inset", hudRight.scoreX >= leftX + insetsRightCutout.left)
        assertTrue("PAUSE visual must clear right display cutout", hudRight.pauseVisualRect.right <= rightEdge - insetsRightCutout.right)
        assertTrue("PAUSE hit must clear right display cutout", hudRight.pauseHitRect.right <= rightEdge - insetsRightCutout.right)

        val guttersRight = DigUiLayout.GutterControls.computeCenters(leftX, worldW, 0f, DigUiLayout.WORLD_H, insetsRightCutout)
        assertTrue(
            "D-Pad outer edge must clear left gesture inset",
            guttersRight.dpadCenterX - DigUiLayout.DPad.RADIUS >= leftX + insetsRightCutout.left,
        )
        assertTrue(
            "Fire outer edge must clear right display cutout",
            guttersRight.fireCenterX + DigUiLayout.FireButton.OUTER_RADIUS <= rightEdge - insetsRightCutout.right,
        )

        // Top cutout shifts HUD downward cleanly
        val insetsTopCutout = SafeAreaInsets(left = 0f, top = 24f, right = 0f, bottom = 0f)
        val hudTopCutout = DigUiLayout.Hud.computeLayout(0f, 0f, DigUiLayout.WORLD_W, DigUiLayout.WORLD_H, insetsTopCutout)
        assertTrue("HUD top must clear top cutout", hudTopCutout.hudTop <= DigUiLayout.WORLD_H - insetsTopCutout.top)
        assertTrue("PAUSE hit top must clear top cutout", hudTopCutout.pauseHitRect.top <= hudTopCutout.hudTop)
    }
}
