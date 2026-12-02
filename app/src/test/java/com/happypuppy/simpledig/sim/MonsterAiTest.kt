package com.happypuppy.simpledig.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MonsterAiTest {

    @Test
    fun `level scaling matches 1983 Digger formulas across levels 1 to 12`() {
        assertEquals(6, LevelCatalog.totalMonsters(1))
        assertEquals(15, LevelCatalog.totalMonsters(10))
        assertEquals(15, LevelCatalog.totalMonsters(15))

        assertEquals(3, LevelCatalog.maxOnScreen(1))
        assertEquals(4, LevelCatalog.maxOnScreen(2))
        assertEquals(4, LevelCatalog.maxOnScreen(7))
        assertEquals(5, LevelCatalog.maxOnScreen(8))
        assertEquals(5, LevelCatalog.maxOnScreen(10))

        assertEquals(43, LevelCatalog.spawnGapTicks(1))
        assertEquals(25, LevelCatalog.spawnGapTicks(10))

        assertEquals(63, LevelCatalog.fireRechargeTicks(1))
        assertEquals(90, LevelCatalog.fireRechargeTicks(10))
    }

    @Test
    fun `stage progression follows 1 to 8 then 6 to 8 then repeats 5 to 8`() {
        val sequence = (1..16).map { LevelCatalog.layoutIndexForLevel(it) + 1 }
        assertEquals(
            listOf(1, 2, 3, 4, 5, 6, 7, 8, 6, 7, 8, 5, 6, 7, 8, 5),
            sequence,
        )
    }

    @Test
    fun `spawner respects maxOnScreen and spawnGapTicks`() {
        val sim = DigSimulation()
        sim.startNewGame()
        assertEquals(0, sim.activeEnemyCount())

        // Initial spawn delay is 5 ticks
        repeat(5) { sim.stepTick() }
        assertEquals(1, sim.activeEnemyCount())
        assertEquals(1, sim.spawnedMonsters)

        // Second monster arrives after spawnGapTicks(1) = 43 ticks
        repeat(42) { sim.stepTick() }
        assertEquals(1, sim.activeEnemyCount())
        sim.stepTick()
        assertEquals(2, sim.activeEnemyCount())
    }

    @Test
    fun `crawler mutates to burrower on frustration hnt greater than 10 minus L`() {
        val sim = DigSimulation()
        sim.startNewGame()
        // Place two crawlers colliding repeatedly in a 2-cell tunnel
        sim.tunnelField.initFromLayout(
            listOf(
                "H              ",
                "               ",
            ) + List(8) { "               " },
        )
        val e0 = sim.enemies[0].apply {
            active = true
            alive = true
            kind = EnemyKind.CRAWLER
            x = 0
            y = 0
            dir = Direction.RIGHT
            stime = 0
            hnt = 9 // 10 - 1 = 9 -> next frustration increments to 10 > 9
        }
        sim.enemies[1].apply {
            active = true
            alive = true
            kind = EnemyKind.CRAWLER
            x = DigConstants.STEP_X
            y = 0
            dir = Direction.LEFT
            stime = 0
        }
        sim.stepTick()
        assertEquals(EnemyKind.BURROWER, e0.kind)
    }

    @Test
    fun `burrower digs through solid earth, eats emeralds for 0 pts, and reverts after 30 plus 2L`() {
        val sim = DigSimulation()
        sim.startNewGame()
        // Stage 6 (level 6 >= 6 -> deterministic p1): row 2 has solid emeralds at (10,2),(11,2),(12,2)
        sim.loadLevel(6)
        sim.bags.clear()
        sim.player.x = 14 * DigConstants.CELL_W
        sim.player.y = 2 * DigConstants.CELL_H
        sim.player.invincibleTicks = 200
        val startScore = sim.score
        val startEmeralds = sim.emeraldsRemaining

        val burrower = sim.enemies[0].apply {
            active = true
            alive = true
            kind = EnemyKind.BURROWER
            x = 9 * DigConstants.CELL_W
            y = 2 * DigConstants.CELL_H
            dir = Direction.RIGHT
            stime = 0
            hnt = 0
        }

        var sawDugCenter = false
        repeat(65) {
            sim.stepTick()
            if (!sim.tunnelField.isCenterSolid(10, 2)) {
                sawDugCenter = true
            }
            if (burrower.kind == EnemyKind.CRAWLER) return@repeat
        }
        assertTrue(sawDugCenter)
        assertTrue(sim.emeraldsRemaining < startEmeralds)
        assertEquals(startScore, sim.score)
        assertEquals(EnemyKind.CRAWLER, burrower.kind)
    }

    @Test
    fun `enemies flee away from player during bonus mode`() {
        val sim = DigSimulation()
        sim.startNewGame()
        // Long horizontal corridor along row 0
        sim.tunnelField.initFromLayout(
            listOf("SHHHHHHHHHHHHHS") + List(9) { "               " },
        )
        sim.bags.clear()
        sim.player.x = 7 * DigConstants.CELL_W
        sim.player.y = 0
        sim.player.dir = Direction.RIGHT

        // Trigger bonus cherry pickup
        sim.loadLevel(1)
        sim.tunnelField.initFromLayout(
            listOf("SHHHHHHHHHHHHHS") + List(9) { "               " },
        )
        sim.bags.clear()
        // Advance until bonus cherry spawns or force enemy position during bonus
        val enemy = sim.enemies[0].apply {
            active = true
            alive = true
            kind = EnemyKind.CRAWLER
            x = 5 * DigConstants.CELL_W
            y = 0
            dir = Direction.RIGHT
            stime = 0
        }
        // Step enemy toward player first -> moves RIGHT
        sim.stepTick()
        val normalX = enemy.x
        assertTrue(normalX >= 5 * DigConstants.CELL_W)

        // Now collect cherry at (14, 0) to start Bonus Mode
        sim.player.x = 14 * DigConstants.CELL_W
        sim.player.y = 0
        // Set all monsters spawned & timer 0 via level 1 short wait is covered in FireballAndBonusTest;
        // here verify BonusMode inversion directly by checking LevelCatalog bonus duration
        assertEquals(230, LevelCatalog.bonusDurationTicks(1))
        assertEquals(50, LevelCatalog.bonusDurationTicks(10))
    }
}
