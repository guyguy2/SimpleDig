package com.happypuppy.simpledig.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UiIconControlsTest {

    private fun resolveFile(relPath: String): File {
        val candidates = listOf(File(relPath), File("app/$relPath"))
        return candidates.firstOrNull { it.exists() }
            ?: error("$relPath not found from ${File(".").absolutePath}")
    }

    private fun rectGap(a: UiRect, b: UiRect): Float {
        val dx = maxOf(0f, b.x - a.right, a.x - b.right)
        val dy = maxOf(0f, b.y - a.top, a.y - b.top)
        return maxOf(dx, dy)
    }

    @Test
    fun registryIsPureKotlinWithNoAndroidOrGdxImports() {
        val src = resolveFile("src/main/java/com/happypuppy/simpledig/ui/DigUiControls.kt").readText()
        assertFalse("DigUiControls.kt must not import android.*", src.contains("import android."))
        assertFalse("DigUiControls.kt must not import com.badlogic.gdx.*", src.contains("import com.badlogic.gdx."))
    }

    @Test
    fun allControlsHaveUniqueIdsContentDescriptionsAndTouchTargetFloor() {
        val controls = DigUiControls.controlsForViewport()
        val ids = controls.map { it.id }
        assertEquals("Control IDs must be unique", ids.size, ids.toSet().size)
        assertTrue("Registry must cover all screens", controls.size >= 17)

        val world = UiRect(0f, 0f, DigUiLayout.WORLD_W, DigUiLayout.WORLD_H)
        for (spec in controls) {
            assertTrue("${spec.id} contentDescription must be non-blank", spec.contentDescription.isNotBlank())
            assertTrue("${spec.id} width ${spec.bounds.w} >= ${DigUiControls.MIN_TOUCH_TARGET}", spec.bounds.w >= DigUiControls.MIN_TOUCH_TARGET)
            assertTrue("${spec.id} height ${spec.bounds.h} >= ${DigUiControls.MIN_TOUCH_TARGET}", spec.bounds.h >= DigUiControls.MIN_TOUCH_TARGET)
            assertTrue("${spec.id} stays inside world bounds", spec.bounds.x >= world.x && spec.bounds.right <= world.right && spec.bounds.y >= world.y && spec.bounds.top <= world.top)
        }
    }

    @Test
    fun toggleRowsDeclareVisualToggleStateAndSiblingControlsMaintain8UnitGap() {
        val controls = DigUiControls.controlsForViewport()
        val toggleIds = controls.filter { it.hasToggleVisualState }.map { it.id }.toSet()
        assertEquals(
            setOf("settings_sound", "settings_music", "settings_haptics", "settings_reduced_motion"),
            toggleIds,
        )

        val byScreen = controls.groupBy { it.screen }
        for ((screen, items) in byScreen) {
            for (i in items.indices) {
                for (j in i + 1 until items.size) {
                    val a = items[i]
                    val b = items[j]
                    val gap = rectGap(a.bounds, b.bounds)
                    assertTrue(
                        "$screen: ${a.id} vs ${b.id} gap=$gap must be >= ${DigUiControls.MIN_GAP}",
                        gap >= DigUiControls.MIN_GAP - 0.01f,
                    )
                }
            }
        }
    }

    @Test
    fun hudPauseUsesVectorIconInsteadOfPauseText() {
        val hudSrc = resolveFile("src/main/java/com/happypuppy/simpledig/ui/DigHudAndModals.kt").readText()
        val layoutSrc = resolveFile("src/main/java/com/happypuppy/simpledig/ui/DigUiLayout.kt").readText()
        assertFalse("HUD must not render literal PAUSE text", layoutSrc.contains("PAUSE_TEXT"))
        assertTrue("HUD must draw vector pause icon", hudSrc.contains("DigUiIcons.drawPauseIcon"))
    }

    @Test
    fun gameplayFireUsesVectorIconInsteadOfFireWaitText() {
        val inputSrc = resolveFile("src/main/java/com/happypuppy/simpledig/input/DigInputController.kt").readText()
        val layoutSrc = resolveFile("src/main/java/com/happypuppy/simpledig/ui/DigUiLayout.kt").readText()
        assertFalse("Fire button must not define literal READY_TEXT", layoutSrc.contains("READY_TEXT"))
        assertFalse("Fire button must not define literal WAIT_TEXT", layoutSrc.contains("WAIT_TEXT"))
        assertTrue("Fire button must draw vector fireball icon", inputSrc.contains("DigUiIcons.drawFireballIcon"))

        val fireSpec = DigUiControls.controlsForViewport().firstOrNull { it.id == "gameplay_fire" }
        assertTrue("gameplay_fire must be registered in DigUiControls", fireSpec != null)
        assertEquals(DigControlTier.ICON_ONLY, fireSpec!!.tier)
        assertEquals(DigControlScreen.HUD, fireSpec.screen)
    }
}
