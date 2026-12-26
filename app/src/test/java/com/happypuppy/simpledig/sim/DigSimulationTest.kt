package com.happypuppy.simpledig.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DigSimulationTest {

    @Test
    fun `player intersection locked turning queues turn until grid center alignment`() {
        val sim = DigSimulation()
        sim.startNewGame()
        // Player spawns at (7, 9) -> x = 140, y = 162
        assertEquals(140, sim.player.x)
        assertEquals(162, sim.player.y)

        sim.setMoveInput(Direction.RIGHT)
        sim.stepTick()
        assertEquals(144, sim.player.x)
        assertEquals(4, sim.player.rx)

        // Request UP while rx = 4 -> stays moving RIGHT until rx = 0 at x = 160, then turns UP
        sim.setMoveInput(Direction.UP)
        sim.stepTick()
        assertEquals(Direction.RIGHT, sim.player.dir)
        assertEquals(148, sim.player.x)

        repeat(3) { sim.stepTick() }
        assertEquals(160, sim.player.x)
        assertEquals(Direction.RIGHT, sim.player.dir)

        sim.stepTick()
        assertEquals(Direction.UP, sim.player.dir)
        assertEquals(162 - DigConstants.STEP_Y, sim.player.y)
    }

    @Test
    fun `emerald awards 25 pts and 8 consecutive emeralds within window award 250 octave bonus`() {
        val sim = DigSimulation()
        sim.startNewGame()
        // Build a row of 9 emeralds along row 9 left/right from (7, 9)
        sim.loadLevel(1)
        sim.tunnelField.initFromLayout(
            List(9) { "               " } + listOf("       SCCCCCCC"),
        )
        // Re-init level emeralds cleanly using LevelCatalog? Instead put 8 emeralds manually via row 9
        // Place player at (0, 9) and use Stage 1 row 7 " CCCCC  CCCCC V"
        sim.player.x = 0
        sim.player.y = 7 * DigConstants.CELL_H
        sim.setMoveInput(Direction.RIGHT)

        // Collect the 5 emeralds at cols 1..5 in row 7 (each cell is 5 ticks apart < 9 ticks window)
        repeat(26) { sim.stepTick() }
        assertEquals(5 * DigConstants.EMERALD_POINTS, sim.score)
        assertEquals(4, sim.emChain)

        // Verify octave window expires after 9 ticks without emerald
        sim.setMoveInput(Direction.NONE)
        repeat(10) { sim.stepTick() }
        assertEquals(0, sim.emChain)

        // Test full 8-emerald chain on Stage 4 loop: (10,4)->(11,4)->(12,4)->(12,5)->(12,6)->(11,6)->(10,6)->(10,5)
        val events = ArrayList<DigEvent>()
        val simOct = DigSimulation()
        simOct.startNewGame()
        simOct.loadLevel(4)
        simOct.bags.clear()
        simOct.player.invincibleTicks = 200
        simOct.player.x = 10 * DigConstants.CELL_W
        simOct.player.y = 4 * DigConstants.CELL_H
        simOct.setMoveInput(Direction.NONE)
        simOct.stepTick() // collects (10,4)
        simOct.drainEvents(events)

        simOct.setMoveInput(Direction.RIGHT)
        repeat(10) {
            simOct.stepTick()
            simOct.drainEvents(events)
        }
        simOct.setMoveInput(Direction.DOWN)
        repeat(12) {
            simOct.stepTick()
            simOct.drainEvents(events)
        }
        simOct.setMoveInput(Direction.LEFT)
        repeat(10) {
            simOct.stepTick()
            simOct.drainEvents(events)
        }
        simOct.setMoveInput(Direction.UP)
        repeat(6) {
            simOct.stepTick()
            simOct.drainEvents(events)
        }
        val emeraldEvents = events.filterIsInstance<DigEvent.EmeraldCollected>()
        assertEquals(8, emeraldEvents.size)
        assertTrue(emeraldEvents.any { it.octaveBonus })
        assertEquals(8 * DigConstants.EMERALD_POINTS + DigConstants.OCTAVE_BONUS_POINTS, simOct.score)
    }

    @Test
    fun `extra life is awarded every 20000 points and capped at 5 lives`() {
        val sim = DigSimulation()
        sim.startNewGame()
        sim.player.invincibleTicks = 500
        assertEquals(3, sim.lives)

        // Collect 40 broken gold bags (40 * 500 = 20,000) -> 4 lives
        for (step in 1..3) {
            repeat(40) {
                sim.bags.clear()
                sim.bags.add(
                    BagEntity(0, sim.player.x, sim.player.y).apply {
                        state = BagState.BROKEN_GOLD
                    },
                )
                sim.stepTick()
            }
        }
        // 60,000 pts -> +3 lives capped at 5
        assertEquals(60_000, sim.score)
        assertEquals(DigConstants.MAX_LIVES, sim.lives)
    }

    @Test
    fun `death preserves carved tunnels and remaining emeralds and grants 50 tick invincibility`() {
        val sim = DigSimulation()
        sim.startNewGame()
        val initialEmeralds = sim.emeraldsRemaining
        // Carve a custom tunnel cell (5, 9) and collect an emerald
        sim.player.x = 2 * DigConstants.CELL_W
        sim.player.y = 7 * DigConstants.CELL_H
        sim.tunnelField.carveAt(2 * DigConstants.CELL_W, 7 * DigConstants.CELL_H, Direction.RIGHT)
        sim.stepTick() // collects emerald at (2, 7)
        val afterCollectEmeralds = sim.emeraldsRemaining
        assertEquals(initialEmeralds - 1, afterCollectEmeralds)

        // Put unstable wobbling bag + enemy to kill player
        val wobblingBag = BagEntity(99, 1 * DigConstants.CELL_W, 1 * DigConstants.CELL_H).apply {
            state = BagState.WOBBLING
            wt = 10
        }
        sim.bags.add(wobblingBag)
        sim.enemies[0].apply {
            active = true
            alive = true
            x = sim.player.x
            y = sim.player.y
            stime = 0
        }
        sim.stepTick()
        assertEquals(GamePhase.PLAYER_DYING, sim.phase)

        // Advance through death animation + tombstone
        repeat(DigConstants.DEATH_ANIM_TICKS + DigConstants.DEATH_TOMBSTONE_TICKS) {
            sim.stepTick()
        }
        assertEquals(GamePhase.PLAYING, sim.phase)
        assertEquals(2, sim.lives)
        assertEquals(DigConstants.RESPAWN_INVINCIBILITY_TICKS, sim.player.invincibleTicks)
        // Tunnel carved at (2, 7) and reduced emerald count are preserved
        assertFalse(sim.tunnelField.isCenterSolid(2, 7))
        assertEquals(afterCollectEmeralds, sim.emeraldsRemaining)
        // Unstable wobbling bag was cleared on respawn
        assertEquals(BagState.GONE, wobblingBag.state)
    }

    @Test
    fun `game transitions to GAME_OVER when final life is lost`() {
        val sim = DigSimulation()
        sim.startNewGame()

        repeat(DigConstants.STARTING_LIVES) {
            sim.player.invincibleTicks = 0
            sim.enemies[0].apply {
                active = true
                alive = true
                x = sim.player.x
                y = sim.player.y
                stime = 0
            }
            sim.stepTick()
            assertEquals(GamePhase.PLAYER_DYING, sim.phase)
            repeat(DigConstants.DEATH_ANIM_TICKS + DigConstants.DEATH_TOMBSTONE_TICKS) {
                sim.stepTick()
            }
        }
        assertEquals(0, sim.lives)
        assertEquals(GamePhase.GAME_OVER, sim.phase)
    }

    @Test
    fun `DigEngine steps deterministically at 12_5 Hz and computes interpolation alpha`() {
        val sim = DigSimulation()
        sim.startNewGame()
        val engine = DigEngine(sim)

        // 0.08s = 1 logical tick (5 frames of 1/60 = 0.0833s)
        repeat(5) {
            engine.update(DigEngine.FIXED_STEP)
        }
        assertEquals(1L, sim.tickCount)
        assertTrue(engine.renderAlpha in 0f..1f)

        // Clamped large dt (e.g. 2.0s) caps at 4 substeps (4/60s = 0.0667s)
        engine.resetTiming()
        val before = sim.tickCount
        engine.update(2.0f)
        assertTrue(sim.tickCount - before <= 1L)
    }

    @Test
    fun `DigEngine advances renderAlpha smoothly on sub-frame dt steps without stalls`() {
        val sim = DigSimulation()
        sim.startNewGame()
        val engine = DigEngine(sim)

        engine.update(0.008f)
        val alpha1 = engine.renderAlpha
        assertTrue(alpha1 > 0f)

        engine.update(0.012f)
        val alpha2 = engine.renderAlpha
        assertTrue(alpha2 > alpha1)
        assertEquals(0L, sim.tickCount)
    }

    @Test
    fun `PLAYER_DYING sequence lasts long enough for full RIP dirge to play`() {
        val totalDeathSec =
            (DigConstants.DEATH_ANIM_TICKS + DigConstants.DEATH_TOMBSTONE_TICKS) * DigConstants.LOGICAL_TICK_SEC
        assertTrue("Expected death sequence >= 5.60s, was $totalDeathSec", totalDeathSec >= 5.60f)
    }

    @Test
    fun `pauseGame freezes PLAYER_DYING sequence and resumeGame restores PLAYER_DYING`() {
        val sim = DigSimulation()
        sim.startNewGame()
        sim.player.invincibleTicks = 0
        sim.enemies[0].apply {
            active = true
            alive = true
            x = sim.player.x
            y = sim.player.y
            stime = 0
        }
        sim.stepTick()
        assertEquals(GamePhase.PLAYER_DYING, sim.phase)

        sim.pauseGame()
        assertEquals(GamePhase.PAUSED, sim.phase)

        // Stepping while paused must freeze the death countdown
        repeat(DigConstants.DEATH_ANIM_TICKS + DigConstants.DEATH_TOMBSTONE_TICKS) {
            sim.stepTick()
        }
        assertEquals(GamePhase.PAUSED, sim.phase)
        assertEquals(DigConstants.STARTING_LIVES, sim.lives)

        // Resuming returns to PLAYER_DYING and finishes respawn cleanly
        sim.resumeGame()
        assertEquals(GamePhase.PLAYER_DYING, sim.phase)
        repeat(DigConstants.DEATH_ANIM_TICKS + DigConstants.DEATH_TOMBSTONE_TICKS) {
            sim.stepTick()
        }
        assertEquals(GamePhase.PLAYING, sim.phase)
        assertEquals(DigConstants.STARTING_LIVES - 1, sim.lives)

        // Starting a new game after pausing during PLAYER_DYING resets phaseBeforePause to PLAYING
        sim.player.invincibleTicks = 0
        sim.enemies[0].apply {
            active = true
            alive = true
            x = sim.player.x
            y = sim.player.y
            stime = 0
        }
        sim.stepTick()
        assertEquals(GamePhase.PLAYER_DYING, sim.phase)
        sim.pauseGame()
        sim.startNewGame()
        assertEquals(GamePhase.PLAYING, sim.phase)
        sim.pauseGame()
        sim.resumeGame()
        assertEquals(GamePhase.PLAYING, sim.phase)
    }

    @Test
    fun `hudSnapshot returns cached instance when scalar fields are unchanged`() {
        val sim = DigSimulation()
        val snapReady1 = sim.hudSnapshot()
        val snapReady2 = sim.hudSnapshot()
        assertSame(snapReady1, snapReady2)

        sim.startNewGame()
        val snapPlay1 = sim.hudSnapshot()
        assertNotSame(snapReady1, snapPlay1)
        assertSame(snapPlay1, sim.hudSnapshot())

        // Fireball changes fireReady and fireRechargeProgress -> refreshed snapshot
        sim.requestFire()
        sim.stepTick()
        val snapFired = sim.hudSnapshot()
        assertNotSame(snapPlay1, snapFired)
        assertSame(snapFired, sim.hudSnapshot())
    }
}
