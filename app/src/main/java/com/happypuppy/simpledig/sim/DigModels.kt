package com.happypuppy.simpledig.sim

object DigConstants {
    const val MWIDTH: Int = 15
    const val MHEIGHT: Int = 10
    const val CELL_W: Int = 20
    const val CELL_H: Int = 18
    const val MAX_X: Int = (MWIDTH - 1) * CELL_W // 280
    const val MAX_Y: Int = (MHEIGHT - 1) * CELL_H // 162

    const val STEP_X: Int = 4
    const val STEP_Y: Int = 3
    const val BAG_FALL_DY: Int = 6
    const val FIRE_DX: Int = 8
    const val FIRE_DY: Int = 7

    const val LOGICAL_TICK_HZ: Float = 12.5f
    const val LOGICAL_TICK_SEC: Float = 0.08f

    const val STARTING_LIVES: Int = 3
    const val MAX_LIVES: Int = 5
    const val EXTRA_LIFE_SCORE: Int = 20_000

    const val MAX_BAGS: Int = 7
    const val MAX_MONSTERS: Int = 6

    const val PLAYER_START_H: Int = 7
    const val PLAYER_START_V: Int = 9
    const val MONSTER_SPAWN_H: Int = 14
    const val MONSTER_SPAWN_V: Int = 0

    const val EMERALD_POINTS: Int = 25
    const val OCTAVE_BONUS_POINTS: Int = 250
    const val EMERALD_OCTAVE_WINDOW_TICKS: Int = 9

    const val GOLD_NUGGET_POINTS: Int = 500
    const val ENEMY_KILL_POINTS: Int = 250
    const val BONUS_CHERRY_POINTS: Int = 1_000
    const val BONUS_EAT_BASE_POINTS: Int = 200

    const val BAG_WOBBLE_TICKS: Int = 15
    const val MONSTER_SPAWN_STUN_TICKS: Int = 5
    const val FIRE_EXPLODE_TICKS: Int = 4
    const val RESPAWN_INVINCIBILITY_TICKS: Int = 50
    const val BONUS_STROBE_TICKS: Int = 20

    const val DEATH_ANIM_TICKS: Int = 12
    const val DEATH_TOMBSTONE_TICKS: Int = 60
    const val LEVEL_COMPLETE_TICKS: Int = 25
}

enum class Direction(val dx: Int, val dy: Int) {
    NONE(0, 0),
    RIGHT(1, 0),
    UP(0, -1),
    LEFT(-1, 0),
    DOWN(0, 1);

    fun reverse(): Direction = when (this) {
        RIGHT -> LEFT
        LEFT -> RIGHT
        UP -> DOWN
        DOWN -> UP
        NONE -> NONE
    }

    fun isHorizontal(): Boolean = this == LEFT || this == RIGHT
    fun isVertical(): Boolean = this == UP || this == DOWN
}

enum class ControlMode(val label: String) {
    ARCADE_PAD("ARCADE PAD"),
    SWIPE_FIRE("SWIPE + FIRE"),
}

enum class GamePhase {
    READY,
    PLAYING,
    PAUSED,
    PLAYER_DYING,
    LEVEL_COMPLETE,
    GAME_OVER,
}

enum class DeathStage {
    NONE,
    BAG_CRUSH,
    ANIM,
    TOMBSTONE,
}

enum class BagState {
    INTACT,
    WOBBLING,
    FALLING,
    BROKEN_GOLD,
    GONE,
}

enum class EnemyKind {
    CRAWLER,
    BURROWER,
}

enum class SoilTheme {
    SANDSTONE,
    COPPER,
    AMETHYST,
    BASALT,
}

class PlayerEntity {
    var x: Int = DigConstants.PLAYER_START_H * DigConstants.CELL_W
    var y: Int = DigConstants.PLAYER_START_V * DigConstants.CELL_H
    var prevX: Int = x
    var prevY: Int = y
    var dir: Direction = Direction.RIGHT
    var alive: Boolean = true
    var bagTime: Int = 0
    var invincibleTicks: Int = 0
    var animToggle: Boolean = false

    val h: Int get() = x / DigConstants.CELL_W
    val v: Int get() = y / DigConstants.CELL_H
    val rx: Int get() = x % DigConstants.CELL_W
    val ry: Int get() = y % DigConstants.CELL_H

    fun resetForSpawn() {
        x = DigConstants.PLAYER_START_H * DigConstants.CELL_W
        y = DigConstants.PLAYER_START_V * DigConstants.CELL_H
        prevX = x
        prevY = y
        dir = Direction.RIGHT
        alive = true
        bagTime = 0
        animToggle = false
    }

    fun snapshotPrev() {
        prevX = x
        prevY = y
    }
}

class BagEntity(
    val id: Int,
    var x: Int,
    var y: Int,
) {
    var prevX: Int = x
    var prevY: Int = y
    var state: BagState = BagState.INTACT
    var dir: Direction = Direction.NONE
    var wt: Int = 0
    var gt: Int = 0
    var fallh: Int = 0
    var unfallen: Boolean = true

    val h: Int get() = x / DigConstants.CELL_W
    val v: Int get() = y / DigConstants.CELL_H
    val xr: Int get() = x % DigConstants.CELL_W
    val yr: Int get() = y % DigConstants.CELL_H

    val isSolidForBlocking: Boolean
        get() = state == BagState.INTACT || state == BagState.WOBBLING || state == BagState.FALLING

    fun snapshotPrev() {
        prevX = x
        prevY = y
    }
}

class EnemyEntity(
    val slot: Int,
    var x: Int = DigConstants.MONSTER_SPAWN_H * DigConstants.CELL_W,
    var y: Int = DigConstants.MONSTER_SPAWN_V * DigConstants.CELL_H,
) {
    var prevX: Int = x
    var prevY: Int = y
    var active: Boolean = false
    var alive: Boolean = true
    var kind: EnemyKind = EnemyKind.CRAWLER
    var dir: Direction = Direction.LEFT
    var stime: Int = 0
    var pauseTicks: Int = 0
    var hnt: Int = 0
    var deathTimer: Int = 0
    var squashedByBagId: Int = -1
    var animToggle: Boolean = false

    val h: Int get() = x / DigConstants.CELL_W
    val v: Int get() = y / DigConstants.CELL_H
    val xr: Int get() = x % DigConstants.CELL_W
    val yr: Int get() = y % DigConstants.CELL_H

    fun snapshotPrev() {
        prevX = x
        prevY = y
    }
}

class FireballEntity {
    var active: Boolean = false
    var exploding: Boolean = false
    var expsn: Int = 0
    var x: Int = 0
    var y: Int = 0
    var prevX: Int = 0
    var prevY: Int = 0
    var dir: Direction = Direction.RIGHT

    fun reset() {
        active = false
        exploding = false
        expsn = 0
        x = 0
        y = 0
        prevX = 0
        prevY = 0
        dir = Direction.RIGHT
    }

    fun snapshotPrev() {
        prevX = x
        prevY = y
    }
}

data class HudSnapshot(
    val phase: GamePhase,
    val score: Int,
    val highScore: Int,
    val level: Int,
    val lives: Int,
    val emeraldsRemaining: Int,
    val bonusActive: Boolean,
    val bonusTimeLeft: Int,
    val fireRechargeProgress: Float,
    val fireReady: Boolean,
    val isNewBest: Boolean,
    val soilTheme: SoilTheme,
)

sealed class DigEvent {
    data class EmeraldCollected(val h: Int, val v: Int, val chainIndex: Int, val octaveBonus: Boolean) : DigEvent()
    data class GoldCollected(val h: Int, val v: Int, val points: Int) : DigEvent()
    data class BagWobble(val h: Int, val v: Int) : DigEvent()
    data class BagFall(val h: Int, val v: Int) : DigEvent()
    data class BagBreak(val h: Int, val v: Int) : DigEvent()
    data class FireShot(val x: Int, val y: Int, val dir: Direction) : DigEvent()
    data class FireExplode(val x: Int, val y: Int) : DigEvent()
    data class EnemyKilled(val x: Int, val y: Int, val byBag: Boolean, val points: Int) : DigEvent()
    data class EnemyEatenBonus(val x: Int, val y: Int, val points: Int) : DigEvent()
    data object BonusCherrySpawned : DigEvent()
    data object BonusActivated : DigEvent()
    data class StageCleared(val level: Int) : DigEvent()
    data object ExtraLifeAwarded : DigEvent()
    data class PlayerDied(val x: Int, val y: Int, val byBag: Boolean) : DigEvent()
    data object GameOver : DigEvent()
}
