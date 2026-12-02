package com.happypuppy.simpledig.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Texture
import com.happypuppy.simpledig.sim.SoilTheme

/**
 * Loads and owns all 16-bit arcade textures in assets/sprites/.
 */
class DigSprites {
    val bgCavern: Texture? = load("sprites/bg_cavern.png")

    val drillRigCharged: Texture? = load("sprites/drill_rig_charged.png")
    val drillRigRecharging: Texture? = load("sprites/drill_rig_recharging.png")
    val drillRigTread2: Texture? = load("sprites/drill_rig_tread2.png")
    val drillRigRechargingTread2: Texture? = load("sprites/drill_rig_recharging_tread2.png")
    val gravestoneRip: Texture? = load("sprites/gravestone_rip.png")

    val crawler1: Texture? = load("sprites/crawler_1.png")
    val crawler2: Texture? = load("sprites/crawler_2.png")
    val burrower1: Texture? = load("sprites/burrower_1.png")
    val burrower2: Texture? = load("sprites/burrower_2.png")
    val enemyScared1: Texture? = load("sprites/enemy_scared_1.png")
    val enemyScared2: Texture? = load("sprites/enemy_scared_2.png")
    val enemySquashed: Texture? = load("sprites/enemy_squashed.png")

    val bagIntact: Texture? = load("sprites/bag_intact.png")
    val bagWobbleL: Texture? = load("sprites/bag_wobble_l.png")
    val bagWobbleR: Texture? = load("sprites/bag_wobble_r.png")
    val bagFalling: Texture? = load("sprites/bag_falling.png")
    val goldNuggets: Texture? = load("sprites/gold_nuggets.png")

    val emeraldGem: Texture? = load("sprites/emerald_gem.png")
    val bonusCherry: Texture? = load("sprites/bonus_cherry.png")
    val fireball1: Texture? = load("sprites/fireball_1.png")
    val fireball2: Texture? = load("sprites/fireball_2.png")
    val explosion1: Texture? = load("sprites/explosion_1.png")

    fun soilPathFor(theme: SoilTheme): String = when (theme) {
        SoilTheme.SANDSTONE -> "sprites/soil_sandstone.png"
        SoilTheme.COPPER -> "sprites/soil_copper.png"
        SoilTheme.AMETHYST -> "sprites/soil_amethyst.png"
        SoilTheme.BASALT -> "sprites/soil_basalt.png"
    }

    private fun load(path: String): Texture? {
        val file = Gdx.files.internal(path)
        if (!file.exists()) return null
        return Texture(file).apply {
            setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        }
    }

    fun dispose() {
        bgCavern?.dispose()
        drillRigCharged?.dispose()
        drillRigRecharging?.dispose()
        drillRigTread2?.dispose()
        drillRigRechargingTread2?.dispose()
        gravestoneRip?.dispose()
        crawler1?.dispose()
        crawler2?.dispose()
        burrower1?.dispose()
        burrower2?.dispose()
        enemyScared1?.dispose()
        enemyScared2?.dispose()
        enemySquashed?.dispose()
        bagIntact?.dispose()
        bagWobbleL?.dispose()
        bagWobbleR?.dispose()
        bagFalling?.dispose()
        goldNuggets?.dispose()
        emeraldGem?.dispose()
        bonusCherry?.dispose()
        fireball1?.dispose()
        fireball2?.dispose()
        explosion1?.dispose()
    }
}
