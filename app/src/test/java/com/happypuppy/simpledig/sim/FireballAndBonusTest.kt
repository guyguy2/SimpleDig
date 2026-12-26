package com.happypuppy.simpledig.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FireballAndBonusTest {

    @Test
    fun `fireball enforces single active shot and scales recharge as levOf10 times 3 plus 60`() {
        val sim = DigSimulation()
        sim.startNewGame()
        sim.requestFire()
        sim.stepTick()

        assertTrue(sim.fireball.active)
        assertEquals(63, sim.fireRechargeTicksTotal)
        assertEquals(63, sim.fireRechargeRemaining)

        // Second fire request while active/recharging is ignored
        val oldX = sim.fireball.x
        sim.requestFire()
        sim.stepTick()
        assertEquals(62, sim.fireRechargeRemaining)
        assertTrue(sim.fireball.x > oldX || sim.fireball.exploding)

        // Level 10 recharge is 10 * 3 + 60 = 90
        sim.loadLevel(10)
        sim.requestFire()
        sim.stepTick()
        assertEquals(90, sim.fireRechargeTicksTotal)
    }

    @Test
    fun `fireball explodes on solid dirt and kills enemy for 250 points`() {
        val sim = DigSimulation()
        sim.startNewGame()
        sim.tunnelField.initFromLayout(
            listOf(
                "SHHH           ",
            ) + List(9) { "               " },
        )
        sim.bags.clear()
        sim.player.x = 0
        sim.player.y = 0
        sim.player.dir = Direction.RIGHT

        val enemy = sim.enemies[0].apply {
            active = true
            alive = true
            x = 2 * DigConstants.CELL_W
            y = 0
            dir = Direction.LEFT
            stime = 0
        }

        sim.requestFire()
        repeat(4) { sim.stepTick() }

        assertFalse(enemy.alive)
        assertEquals(DigConstants.ENEMY_KILL_POINTS, sim.score)

        // Shoot into solid dirt at (3, 0) -> (4, 0)
        sim.loadLevel(1)
        sim.tunnelField.initFromLayout(listOf("SH             ") + List(9) { "               " })
        sim.bags.clear()
        sim.player.x = 0
        sim.player.y = 0
        sim.player.dir = Direction.RIGHT
        sim.requestFire()
        repeat(10) { sim.stepTick() }
        assertFalse(sim.fireball.active)
    }

    @Test
    fun `bonus cherry spawns after final enemy, awards 1000, and eating enemies doubles 200 400 800`() {
        val sim = DigSimulation()
        sim.startNewGame()
        sim.tunnelField.initFromLayout(
            List(DigConstants.MHEIGHT) { "SHHHHHHHHHHHHHS" },
        )
        sim.bags.clear()

        // Move player safely while waves spawn and shoot them until bonus cherry appears
        sim.player.x = 0
        sim.player.y = 9 * DigConstants.CELL_H
        sim.player.invincibleTicks = 600
        var sawCherry = false
        for (t in 0 until 600) {
            if (sim.bonusCherryVisible) {
                sawCherry = true
                break
            }
            val target = sim.enemies.firstOrNull { it.active && it.alive }
            if (target != null && !sim.fireball.active && sim.fireRechargeRemaining == 0) {
                sim.player.x = (target.x - 2 * DigConstants.CELL_W).coerceAtLeast(0)
                sim.player.y = target.y
                sim.player.dir = Direction.RIGHT
                sim.requestFire()
            }
            sim.stepTick()
        }
        assertTrue("Expected bonus cherry to spawn after all monsters spawned", sawCherry)
        sim.player.invincibleTicks = 0
        // Wait for any in-flight fireball explosion to finish so scoreBeforeCherry is clean
        repeat(10) { if (sim.fireball.active) sim.stepTick() }

        // Collect bonus cherry at (14, 0)
        sim.player.x = 14 * DigConstants.CELL_W
        sim.player.y = 0
        sim.setMoveInput(Direction.NONE)
        val scoreBeforeCherry = sim.score
        sim.stepTick()

        assertTrue(sim.bonusActive)
        assertEquals(scoreBeforeCherry + DigConstants.BONUS_CHERRY_POINTS, sim.score)

        // Place 3 enemies on player in Bonus Mode -> 200 + 400 + 800, totalMonsters += 3
        val totalBeforeEats = sim.totalMonsters
        for (i in 0 until 3) {
            sim.enemies[i].apply {
                active = true
                alive = true
                x = sim.player.x
                y = sim.player.y
                stime = 0
            }
        }
        val scoreBeforeEats = sim.score
        sim.stepTick()
        assertEquals(scoreBeforeEats + 200 + 400 + 800, sim.score)
        assertEquals(totalBeforeEats + 3, sim.totalMonsters)
    }

    @Test
    fun `killing enemy with fireball during bonus mode still pays 250 points`() {
        val sim = DigSimulation()
        sim.startNewGame()
        sim.tunnelField.initFromLayout(List(DigConstants.MHEIGHT) { "SHHHHHHHHHHHHHS" })
        sim.bags.clear()
        sim.player.x = 0
        sim.player.y = 0

        // Run until bonus cherry spawns, then pick it up
        sim.player.invincibleTicks = 600
        for (t in 0 until 600) {
            if (sim.bonusCherryVisible) break
            val target = sim.enemies.firstOrNull { it.active && it.alive }
            if (target != null && !sim.fireball.active && sim.fireRechargeRemaining == 0) {
                sim.player.x = (target.x - 2 * DigConstants.CELL_W).coerceAtLeast(0)
                sim.player.y = target.y
                sim.player.dir = Direction.RIGHT
                sim.requestFire()
            }
            sim.stepTick()
        }
        sim.player.invincibleTicks = 0
        sim.player.x = 14 * DigConstants.CELL_W
        sim.player.y = 0
        sim.stepTick()
        assertTrue(sim.bonusActive)

        //Wait for fire recharge, then shoot enemy during bonus mode
        repeat(65) { sim.stepTick() }
        sim.player.x = 0
        sim.player.y = 0
        sim.player.dir = Direction.RIGHT
        val e = sim.enemies[0].apply {
            active = true
            alive = true
            x = 2 * DigConstants.CELL_W
            y = 0
            dir = Direction.RIGHT
            stime = 0
        }
        val before = sim.score
        sim.requestFire()
        repeat(9) { sim.stepTick() }
        assertFalse(e.alive)
        assertEquals(before + DigConstants.ENEMY_KILL_POINTS, sim.score)
    }

    @Test
    fun `enemies flee away from player during active bonus mode`() {
        val sim = DigSimulation()
        sim.startNewGame()
        sim.tunnelField.initFromLayout(List(DigConstants.MHEIGHT) { "SHHHHHHHHHHHHHS" })
        sim.bags.clear()

        sim.player.invincibleTicks = 600
        for (t in 0 until 600) {
            if (sim.bonusCherryVisible) break
            val target = sim.enemies.firstOrNull { it.active && it.alive }
            if (target != null && !sim.fireball.active && sim.fireRechargeRemaining == 0) {
                sim.player.x = (target.x - 2 * DigConstants.CELL_W).coerceAtLeast(0)
                sim.player.y = target.y
                sim.player.dir = Direction.RIGHT
                sim.requestFire()
            }
            sim.stepTick()
        }
        sim.player.invincibleTicks = 0
        sim.player.x = 14 * DigConstants.CELL_W
        sim.player.y = 0
        sim.stepTick()
        assertTrue(sim.bonusActive)

        // Move player to center and place enemy to the left -> enemy moves further LEFT (away)
        sim.player.x = 7 * DigConstants.CELL_W
        sim.player.y = 5 * DigConstants.CELL_H
        val f = sim.enemies[0].apply {
            active = true
            alive = true
            kind = EnemyKind.CRAWLER
            x = 5 * DigConstants.CELL_W
            y = 5 * DigConstants.CELL_H
            dir = Direction.LEFT
            stime = 0
            pauseTicks = 0
        }
        repeat(5) { sim.stepTick() }
        assertTrue(f.x < 5 * DigConstants.CELL_W)
    }

    @Test
    fun `shooting bonus cherry destroys it without respawning on the same tick`() {
        val sim = DigSimulation()
        sim.startNewGame()
        sim.tunnelField.initFromLayout(List(DigConstants.MHEIGHT) { "SHHHHHHHHHHHHHS" })
        sim.bags.clear()
        sim.player.invincibleTicks = 600

        var sawCherry = false
        for (t in 0 until 600) {
            if (sim.bonusCherryVisible) {
                sawCherry = true
                break
            }
            val target = sim.enemies.firstOrNull { it.active && it.alive }
            if (target != null && !sim.fireball.active && sim.fireRechargeRemaining == 0) {
                sim.player.x = (target.x - 2 * DigConstants.CELL_W).coerceAtLeast(0)
                sim.player.y = target.y
                sim.player.dir = Direction.RIGHT
                sim.requestFire()
            }
            sim.stepTick()
        }
        assertTrue("Expected bonus cherry to spawn", sawCherry)

        // Clear any stray in-flight fireball and keep one stunned enemy alive while fire recharges
        sim.fireball.reset()
        sim.player.x = 0
        sim.player.y = 9 * DigConstants.CELL_H
        sim.enemies[0].apply {
            active = true
            alive = true
            x = 0
            y = 5 * DigConstants.CELL_H
            stime = 200
            squashedByBagId = -1
        }
        repeat(100) {
            if (sim.fireRechargeRemaining > 0) sim.stepTick()
        }
        assertTrue(sim.bonusCherryVisible)

        val events = ArrayList<DigEvent>()
        sim.drainEvents(events)
        events.clear()

        // Shoot the bonus cherry at (14, 0) from (12, 0)
        sim.player.x = 12 * DigConstants.CELL_W
        sim.player.y = 0
        sim.player.dir = Direction.RIGHT
        sim.setMoveInput(Direction.NONE)
        sim.requestFire()

        repeat(10) {
            sim.stepTick()
            sim.drainEvents(events)
        }

        assertFalse("Bonus cherry must stay hidden after being shot", sim.bonusCherryVisible)
        assertTrue("Bonus cherry should be marked consumed for the level", sim.bonusCollectedThisLevel)
        assertFalse("Shooting cherry must not activate bonus mode", sim.bonusActive)
        assertFalse(
            "Shooting cherry must not emit a duplicate BonusCherrySpawned event",
            events.any { it is DigEvent.BonusCherrySpawned },
        )
    }
}
