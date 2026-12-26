package com.happypuppy.simpledig.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BagPhysicsTest {

    private fun setupCustomBagSim(
        bagH: Int,
        bagV: Int,
        rowsOverride: List<String>? = null,
    ): Pair<DigSimulation, BagEntity> {
        val sim = DigSimulation()
        sim.startNewGame()
        val rows = rowsOverride ?: List(DigConstants.MHEIGHT) { v ->
            buildString {
                for (h in 0 until DigConstants.MWIDTH) {
                    append(
                        when {
                            h == bagH && v == bagV -> 'B'
                            h == DigConstants.PLAYER_START_H && v == DigConstants.PLAYER_START_V -> 'S'
                            else -> ' '
                        },
                    )
                }
            }
        }
        sim.tunnelField.initFromLayout(rows)
        sim.bags.clear()
        val bag = BagEntity(0, bagH * DigConstants.CELL_W, bagV * DigConstants.CELL_H)
        sim.bags.add(bag)
        return sim to bag
    }

    @Test
    fun `bag wobbles for 15 ticks before falling when dirt below is carved`() {
        val (sim, bag) = setupCustomBagSim(3, 2)
        // Carve directly under bag at (3, 3)
        sim.tunnelField.carveAt(3 * DigConstants.CELL_W, 3 * DigConstants.CELL_H, Direction.RIGHT)

        sim.stepTick()
        assertEquals(BagState.WOBBLING, bag.state)
        assertEquals(DigConstants.BAG_WOBBLE_TICKS, bag.wt)

        repeat(DigConstants.BAG_WOBBLE_TICKS - 1) {
            sim.stepTick()
            assertEquals(BagState.WOBBLING, bag.state)
        }
        sim.stepTick()
        assertEquals(BagState.FALLING, bag.state)
    }

    @Test
    fun `player digging vertically under bag suppresses wobble until player stops or leaves`() {
        val (sim, bag) = setupCustomBagSim(7, 7)
        // Put player directly below bag at (7, 8) moving UP
        sim.player.x = 7 * DigConstants.CELL_W
        sim.player.y = 8 * DigConstants.CELL_H
        sim.player.dir = Direction.UP
        sim.tunnelField.carveAt(7 * DigConstants.CELL_W, 8 * DigConstants.CELL_H, Direction.UP)
        sim.setMoveInput(Direction.UP)

        sim.stepTick()
        assertEquals(BagState.INTACT, bag.state)

        // Stop vertical motion -> wobble begins immediately
        sim.setMoveInput(Direction.NONE)
        sim.stepTick()
        assertEquals(BagState.WOBBLING, bag.state)
    }

    @Test
    fun `pushing bag horizontally into open shaft skips wobble and drops immediately`() {
        val (sim, bag) = setupCustomBagSim(5, 5)
        // Carve (6, 5) and (6, 6) so pushing bag right from (5,5) to (6,5) puts it over empty shaft
        sim.tunnelField.carveAt(6 * DigConstants.CELL_W, 5 * DigConstants.CELL_H, Direction.RIGHT)
        sim.tunnelField.carveAt(6 * DigConstants.CELL_W, 6 * DigConstants.CELL_H, Direction.DOWN)
        sim.tunnelField.carveAt(4 * DigConstants.CELL_W, 5 * DigConstants.CELL_H, Direction.RIGHT)

        sim.player.x = 4 * DigConstants.CELL_W
        sim.player.y = 5 * DigConstants.CELL_H
        sim.player.dir = Direction.RIGHT
        sim.setMoveInput(Direction.RIGHT)

        // Move 5 steps (plus 1 bagTime pause ticks) to push bag one full cell to h=6
        repeat(12) {
            if (bag.state != BagState.FALLING) sim.stepTick()
        }
        assertEquals(BagState.FALLING, bag.state)
        assertEquals(0, bag.wt)
    }

    @Test
    fun `one row drop keeps bag intact while two or more rows break into gold nuggets`() {
        // 1-row drop: (3,2) -> (3,3)
        val (sim1, bag1) = setupCustomBagSim(3, 2)
        sim1.tunnelField.carveAt(3 * DigConstants.CELL_W, 3 * DigConstants.CELL_H, Direction.RIGHT)
        repeat(DigConstants.BAG_WOBBLE_TICKS + 6) { sim1.stepTick() }
        assertEquals(BagState.INTACT, bag1.state)
        assertEquals(3, bag1.v)
        assertEquals(0, bag1.fallh)

        // 2-row drop: (3,2) -> (3,4)
        val (sim2, bag2) = setupCustomBagSim(3, 2)
        sim2.tunnelField.carveAt(3 * DigConstants.CELL_W, 3 * DigConstants.CELL_H, Direction.DOWN)
        sim2.tunnelField.carveAt(3 * DigConstants.CELL_W, 4 * DigConstants.CELL_H, Direction.DOWN)
        repeat(DigConstants.BAG_WOBBLE_TICKS + 10) { sim2.stepTick() }
        assertEquals(BagState.BROKEN_GOLD, bag2.state)
        assertEquals(4, bag2.v)
    }

    @Test
    fun `player pushing vertically into intact bag reverts step and reverses facing direction`() {
        val (sim, _) = setupCustomBagSim(7, 7)
        sim.player.x = 7 * DigConstants.CELL_W
        sim.player.y = 8 * DigConstants.CELL_H
        sim.player.dir = Direction.UP
        sim.setMoveInput(Direction.UP)

        // Move up until hitting bag at y = 7 * 18 = 126
        repeat(8) {
            if (sim.player.dir == Direction.UP) sim.stepTick()
        }
        assertEquals(Direction.DOWN, sim.player.dir)
        assertTrue(sim.player.y >= 8 * DigConstants.CELL_H - DigConstants.STEP_Y)
    }

    @Test
    fun `falling bag scares upward enemy, crushes enemy for 250 pts, and crushes player`() {
        val (sim, bag) = setupCustomBagSim(4, 1)
        // Dig shaft down column 4 through rows 2..5
        for (v in 2..5) {
            sim.tunnelField.carveAt(4 * DigConstants.CELL_W, v * DigConstants.CELL_H, Direction.DOWN)
        }
        val enemy = sim.enemies[0].apply {
            active = true
            alive = true
            x = 4 * DigConstants.CELL_W
            y = 4 * DigConstants.CELL_H
            dir = Direction.UP
            stime = 0
        }
        // Trigger wobble -> fall
        repeat(DigConstants.BAG_WOBBLE_TICKS + 1) { sim.stepTick() }
        assertEquals(BagState.FALLING, bag.state)
        // Enemy moving UP in same column gets scared to DOWN
        assertEquals(Direction.DOWN, enemy.dir)

        // Finish drop so bag lands at row 5 and squashes enemy
        repeat(20) { sim.stepTick() }
        assertEquals(BagState.BROKEN_GOLD, bag.state)
        assertEquals(false, enemy.alive)
        assertEquals(DigConstants.ENEMY_KILL_POINTS, sim.score)

        // Verify player crush by falling bag
        val (simCrush, _) = setupCustomBagSim(7, 5)
        for (v in 6..9) {
            simCrush.tunnelField.carveAt(7 * DigConstants.CELL_W, v * DigConstants.CELL_H, Direction.DOWN)
        }
        simCrush.player.x = 7 * DigConstants.CELL_W
        simCrush.player.y = 8 * DigConstants.CELL_H
        simCrush.setMoveInput(Direction.NONE)
        repeat(35) {
            if (simCrush.phase != GamePhase.PLAYER_DYING) simCrush.stepTick()
        }
        assertEquals(GamePhase.PLAYER_DYING, simCrush.phase)
        assertEquals(DeathStage.BAG_CRUSH, simCrush.deathStage)
    }

    @Test
    fun `broken gold expires at 150 minus 10L ticks and snaps when dug beneath`() {
        val (sim, bag) = setupCustomBagSim(4, 2)
        sim.tunnelField.carveAt(4 * DigConstants.CELL_W, 3 * DigConstants.CELL_H, Direction.DOWN)
        sim.tunnelField.carveAt(4 * DigConstants.CELL_W, 4 * DigConstants.CELL_H, Direction.DOWN)

        repeat(DigConstants.BAG_WOBBLE_TICKS + 10) { sim.stepTick() }
        assertEquals(BagState.BROKEN_GOLD, bag.state)

        // Carve underneath broken gold at (4, 5) -> gt snaps to goldTime - 10 = 130
        sim.tunnelField.carveAt(4 * DigConstants.CELL_W, 5 * DigConstants.CELL_H, Direction.RIGHT)
        sim.stepTick()
        assertEquals(LevelCatalog.goldTimeTicks(1) - 10, bag.gt)

        repeat(10) { sim.stepTick() }
        assertEquals(BagState.GONE, bag.state)
    }

    @Test
    fun `chain push shifts two adjacent resting bags and broken gold pays 500 to player`() {
        val sim = DigSimulation()
        sim.startNewGame()
        sim.tunnelField.initFromLayout(List(DigConstants.MHEIGHT) { "               " })
        sim.bags.clear()
        val b1 = BagEntity(0, 5 * DigConstants.CELL_W, 5 * DigConstants.CELL_H)
        val b2 = BagEntity(1, 6 * DigConstants.CELL_W, 5 * DigConstants.CELL_H)
        sim.bags.add(b1)
        sim.bags.add(b2)
        sim.tunnelField.carveAt(4 * DigConstants.CELL_W, 5 * DigConstants.CELL_H, Direction.RIGHT)

        sim.player.x = 4 * DigConstants.CELL_W
        sim.player.y = 5 * DigConstants.CELL_H
        sim.player.dir = Direction.RIGHT
        sim.setMoveInput(Direction.RIGHT)

        repeat(12) { sim.stepTick() }
        assertTrue(b1.x > 5 * DigConstants.CELL_W)
        assertTrue(b2.x > 6 * DigConstants.CELL_W)

        // Test broken gold pickup awards 500
        b1.state = BagState.BROKEN_GOLD
        b1.x = sim.player.x
        b1.y = sim.player.y
        val before = sim.score
        sim.setMoveInput(Direction.NONE)
        sim.stepTick()
        assertEquals(before + DigConstants.GOLD_NUGGET_POINTS, sim.score)
        assertEquals(BagState.GONE, b1.state)
    }

    @Test
    fun `burrower cannot destroy a falling bag and squashed enemy is killed cleanly upon landing`() {
        val (sim, bag) = setupCustomBagSim(4, 1)
        for (v in 2..6) {
            sim.tunnelField.carveAt(4 * DigConstants.CELL_W, v * DigConstants.CELL_H, Direction.DOWN)
        }
        // Keep player away from column 4
        sim.player.x = 0
        sim.player.y = 9 * DigConstants.CELL_H
        sim.player.invincibleTicks = 200

        // Crawler at (4, 3) will be caught by the falling bag
        val crawler = sim.enemies[0].apply {
            active = true
            alive = true
            kind = EnemyKind.CRAWLER
            x = 4 * DigConstants.CELL_W
            y = 3 * DigConstants.CELL_H
            dir = Direction.DOWN
            stime = 50
            squashedByBagId = -1
        }

        // Advance until bag is FALLING and has caught crawler
        for (t in 0 until 40) {
            sim.stepTick()
            if (bag.state == BagState.FALLING && crawler.squashedByBagId == bag.id) break
        }
        assertEquals(BagState.FALLING, bag.state)
        assertEquals(bag.id, crawler.squashedByBagId)

        // Position an active Burrower (hnt = 5) at x = bag.x - 16 so stepFallingBag does not
        // catch it (abs(dx) == 16 is not < 16), then Burrower steps RIGHT by 4 into bag's
        // blocking box (abs(dx) == 12 < CELL_W=20) on the very same tick.
        val burrower = sim.enemies[1].apply {
            active = true
            alive = true
            kind = EnemyKind.BURROWER
            hnt = 5
            x = bag.x - 16
            y = bag.y + DigConstants.BAG_FALL_DY
            dir = Direction.RIGHT
            stime = 0
            pauseTicks = 0
            squashedByBagId = -1
        }

        sim.stepTick()
        assertNotEquals("Burrower must not destroy a FALLING bag", BagState.GONE, bag.state)

        // Finish the drop and verify no enemy is left orphaned with squashedByBagId >= 0
        repeat(25) { sim.stepTick() }
        assertFalse("Squashed crawler must be dead after landing", crawler.alive)
        assertFalse("Squashed crawler must be inactive after landing", crawler.active)
        assertEquals(-1, crawler.squashedByBagId)
        for (e in sim.enemies) {
            if (e.active) {
                assertEquals("No active enemy may remain orphaned under a bag", -1, e.squashedByBagId)
            }
        }
        assertTrue("Burrower slot remains valid", burrower.slot == 1)
    }

    @Test
    fun `landing bag destroying an underlying bag also kills enemies squashed by that underlying bag`() {
        val (sim, topBag) = setupCustomBagSim(4, 1)
        for (v in 2..4) {
            sim.tunnelField.carveAt(4 * DigConstants.CELL_W, v * DigConstants.CELL_H, Direction.DOWN)
        }
        sim.player.x = 0
        sim.player.y = 9 * DigConstants.CELL_H
        sim.player.invincibleTicks = 200

        // Underlying bag at landing cell (4, 4) with an enemy bound to it
        val bottomBag = BagEntity(1, 4 * DigConstants.CELL_W, 4 * DigConstants.CELL_H).apply {
            state = BagState.INTACT
        }
        sim.bags.add(bottomBag)

        val boundEnemy = sim.enemies[0].apply {
            active = true
            alive = true
            x = bottomBag.x
            y = bottomBag.y
            squashedByBagId = bottomBag.id
            stime = 0
        }

        // Drop topBag from (4, 1) onto (4, 4)
        topBag.state = BagState.FALLING
        topBag.fallh = 0
        repeat(15) { sim.stepTick() }

        assertEquals(BagState.GONE, bottomBag.state)
        assertFalse("Enemy bound to destroyed underlying bag must be killed", boundEnemy.alive)
        assertFalse("Enemy bound to destroyed underlying bag must be inactive", boundEnemy.active)
        assertEquals(-1, boundEnemy.squashedByBagId)
    }
}
