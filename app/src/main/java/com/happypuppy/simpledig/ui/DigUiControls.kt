package com.happypuppy.simpledig.ui

/**
 * Pure-Kotlin registry of Retro Digger (Simple Dig) icon controls per common_ui/STANDARDS.md Section 2.4.
 * Zero android.* or com.badlogic.gdx.* imports so JVM tests verify touch targets, gaps,
 * non-overlap, and contentDescriptions deterministically.
 */
enum class DigControlTier {
    ICON_ONLY,
    ICON_AND_LABEL,
}

enum class DigControlScreen {
    HUD,
    READY,
    PAUSED,
    GAME_OVER,
    SETTINGS,
    ABOUT,
}

data class DigIconControlSpec(
    val id: String,
    val screen: DigControlScreen,
    val contentDescription: String,
    val tier: DigControlTier,
    val bounds: UiRect,
    val hasToggleVisualState: Boolean = false,
)

object DigUiControls {
    const val MIN_TOUCH_TARGET: Float = DigUiTypography.MIN_TOUCH_TARGET
    const val MIN_GAP: Float = 8f

    fun controlsForViewport(
        leftX: Float = 0f,
        bottomY: Float = 0f,
        fullW: Float = DigUiLayout.WORLD_W,
        fullH: Float = DigUiLayout.WORLD_H,
    ): List<DigIconControlSpec> = listOf(
        // HUD / gameplay (Tier 1 icon-only pause bars and fireball blast button)
        DigIconControlSpec(
            id = "hud_pause",
            screen = DigControlScreen.HUD,
            contentDescription = "Pause mine",
            tier = DigControlTier.ICON_ONLY,
            bounds = DigUiLayout.Hud.pauseRect(leftX, bottomY, fullW, fullH),
        ),
        DigIconControlSpec(
            id = "gameplay_fire",
            screen = DigControlScreen.HUD,
            contentDescription = "Fire blast",
            tier = DigControlTier.ICON_ONLY,
            bounds = DigUiLayout.FireButton.fireRect(leftX, bottomY, fullW, fullH),
        ),

        // Ready / Title modal
        DigIconControlSpec(
            id = "ready_settings",
            screen = DigControlScreen.READY,
            contentDescription = "Open settings and about",
            tier = DigControlTier.ICON_AND_LABEL,
            bounds = DigUiLayout.Ready.settingsBtn,
        ),

        // Paused modal
        DigIconControlSpec(
            id = "paused_settings",
            screen = DigControlScreen.PAUSED,
            contentDescription = "Open settings",
            tier = DigControlTier.ICON_AND_LABEL,
            bounds = DigUiLayout.Paused.settingsBtn,
        ),
        DigIconControlSpec(
            id = "paused_restart",
            screen = DigControlScreen.PAUSED,
            contentDescription = "Restart game",
            tier = DigControlTier.ICON_AND_LABEL,
            bounds = DigUiLayout.Paused.restartBtn,
        ),

        // Game Over modal
        DigIconControlSpec(
            id = "gameover_main_menu",
            screen = DigControlScreen.GAME_OVER,
            contentDescription = "Return to main menu",
            tier = DigControlTier.ICON_AND_LABEL,
            bounds = DigUiLayout.GameOver.mainMenuBtn,
        ),

        // Settings modal
        DigIconControlSpec(
            id = "settings_close",
            screen = DigControlScreen.SETTINGS,
            contentDescription = "Close settings",
            tier = DigControlTier.ICON_ONLY,
            bounds = DigUiLayout.Settings.closeBtn,
        ),
        DigIconControlSpec(
            id = "settings_sound",
            screen = DigControlScreen.SETTINGS,
            contentDescription = "Toggle sound effects",
            tier = DigControlTier.ICON_AND_LABEL,
            bounds = DigUiLayout.Settings.soundRow,
            hasToggleVisualState = true,
        ),
        DigIconControlSpec(
            id = "settings_music",
            screen = DigControlScreen.SETTINGS,
            contentDescription = "Toggle arcade music",
            tier = DigControlTier.ICON_AND_LABEL,
            bounds = DigUiLayout.Settings.musicRow,
            hasToggleVisualState = true,
        ),
        DigIconControlSpec(
            id = "settings_haptics",
            screen = DigControlScreen.SETTINGS,
            contentDescription = "Toggle haptic feedback",
            tier = DigControlTier.ICON_AND_LABEL,
            bounds = DigUiLayout.Settings.hapticsRow,
            hasToggleVisualState = true,
        ),
        DigIconControlSpec(
            id = "settings_reduced_motion",
            screen = DigControlScreen.SETTINGS,
            contentDescription = "Toggle reduced motion",
            tier = DigControlTier.ICON_AND_LABEL,
            bounds = DigUiLayout.Settings.reducedMotionRow,
            hasToggleVisualState = true,
        ),
        DigIconControlSpec(
            id = "settings_controls",
            screen = DigControlScreen.SETTINGS,
            contentDescription = "Switch touch controls mode",
            tier = DigControlTier.ICON_AND_LABEL,
            bounds = DigUiLayout.Settings.controlsRow,
        ),
        DigIconControlSpec(
            id = "settings_about",
            screen = DigControlScreen.SETTINGS,
            contentDescription = "About Retro Digger",
            tier = DigControlTier.ICON_AND_LABEL,
            bounds = DigUiLayout.Settings.aboutRow,
        ),

        // About modal
        DigIconControlSpec(
            id = "about_close",
            screen = DigControlScreen.ABOUT,
            contentDescription = "Close about modal",
            tier = DigControlTier.ICON_ONLY,
            bounds = DigUiLayout.About.closeBtn,
        ),
        DigIconControlSpec(
            id = "about_privacy",
            screen = DigControlScreen.ABOUT,
            contentDescription = "Open privacy policy",
            tier = DigControlTier.ICON_AND_LABEL,
            bounds = DigUiLayout.About.privacyBtn,
        ),
        DigIconControlSpec(
            id = "about_rate",
            screen = DigControlScreen.ABOUT,
            contentDescription = "Rate Retro Digger on Google Play",
            tier = DigControlTier.ICON_AND_LABEL,
            bounds = DigUiLayout.About.rateBtn,
        ),
        DigIconControlSpec(
            id = "about_back",
            screen = DigControlScreen.ABOUT,
            contentDescription = "Back to settings",
            tier = DigControlTier.ICON_AND_LABEL,
            bounds = DigUiLayout.About.backBtn,
        ),
    )
}
