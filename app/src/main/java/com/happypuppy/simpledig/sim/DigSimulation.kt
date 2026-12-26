package com.happypuppy.simpledig.sim

import kotlin.math.abs
import kotlin.random.Random

/**
 * 100% pure-Kotlin deterministic simulation of Simple Dig (1983 Digger parity).
 * Zero android.* or com.badlogic.gdx.* imports.
 */
class DigSimulation(
    initialHighScore: Int = 0,
    private val rng: Random = Random(1983),
) {
    val tunnelField: TunnelField = TunnelField()
    val player: PlayerEntity = PlayerEntity()
    val fireball: FireballEntity = FireballEntity()
    val bags: MutableList<BagEntity> = ArrayList(DigConstants.MAX_BAGS)
    val enemies: MutableList<EnemyEntity> = List(DigConstants.MAX_MONSTERS) { EnemyEntity(it) }.toMutableList()

    private val emeraldGrid: BooleanArray = BooleanArray(DigConstants.MWIDTH * DigConstants.MHEIGHT)
    private val eventQueue: ArrayList<DigEvent> = ArrayList(32)

    var phase: GamePhase = GamePhase.READY
        private set
    var deathStage: DeathStage = DeathStage.NONE
        private set

    var score: Int = 0
        private set
    var highScore: Int = initialHighScore.coerceAtLeast(0)
        private set
    var isNewBest: Boolean = false
        private set
    var level: Int = 1
        private set
    var lives: Int = DigConstants.STARTING_LIVES
        private set
    var emeraldsRemaining: Int = 0
        private set
    var soilTheme: SoilTheme = SoilTheme.SANDSTONE
        private set

    // Emerald 8-chain octave state
    var emOctTime: Int = 0
        private set
    var emChain: Int = 0
        private set

    // Fireball recharge state
    var fireRechargeTicksTotal: Int = LevelCatalog.fireRechargeTicks(1)
        private set
    var fireRechargeRemaining: Int = 0
        private set

    // Enemy spawning state
    var totalMonsters: Int = LevelCatalog.totalMonsters(1)
        private set
    var spawnedMonsters: Int = 0
        private set
    var nextMonTime: Int = 0
        private set

    // Bonus Mode (Ruby Cherry)
    var bonusCherryVisible: Boolean = false
        private set
    var bonusCollectedThisLevel: Boolean = false
        private set
    var bonusActive: Boolean = false
        private set
    var startBonusTimeLeft: Int = 0
        private set
    var bonusTimeLeft: Int = 0
        private set
    var bonusEatPoints: Int = DigConstants.BONUS_EAT_BASE_POINTS
        private set

    var tickCount: Long = 0L
        private set

    private var nextExtraLifeStep: Int = 0
    private var deathTicksRemaining: Int = 0
    private var levelCompleteTicksRemaining: Int = 0
    private var phaseBeforePause: GamePhase = GamePhase.PLAYING

    // Reusable scratch collections & cached HUD snapshot (allocation-free hot path)
    private val scratchRankedDirs: Array<Direction> = Array(4) { Direction.LEFT }
    private val scratchPushChain: ArrayList<BagEntity> = ArrayList(DigConstants.MAX_BAGS)
    private var cachedHudSnapshot: HudSnapshot? = null

    // Input state
    private var activeMoveInput: Direction = Direction.NONE
    private var queuedTurnInput: Direction = Direction.NONE
    private var fireRequested: Boolean = false

    init {
        loadLevel(1)
        phase = GamePhase.READY
    }

    fun startNewGame() {
        score = 0
        isNewBest = false
        level = 1
        lives = DigConstants.STARTING_LIVES
        nextExtraLifeStep = 0
        phaseBeforePause = GamePhase.PLAYING
        activeMoveInput = Direction.NONE
        queuedTurnInput = Direction.NONE
        fireRequested = false
        eventQueue.clear()
        loadLevel(1)
        phase = GamePhase.PLAYING
    }

    fun pauseGame() {
        if (phase == GamePhase.PLAYING || phase == GamePhase.PLAYER_DYING) {
            phaseBeforePause = phase
            phase = GamePhase.PAUSED
        }
    }

    fun resumeGame() {
        if (phase == GamePhase.PAUSED) {
            phase = phaseBeforePause
        }
    }

    fun returnToTitle() {
        activeMoveInput = Direction.NONE
        queuedTurnInput = Direction.NONE
        fireRequested = false
        score = 0
        isNewBest = false
        level = 1
        lives = DigConstants.STARTING_LIVES
        nextExtraLifeStep = 0
        phaseBeforePause = GamePhase.PLAYING
        loadLevel(1)
        phase = GamePhase.READY
    }

    fun resetHighScore() {
        highScore = 0
        isNewBest = false
    }

    fun setMoveInput(dir: Direction) {
        activeMoveInput = dir
        if (dir != Direction.NONE) {
            queuedTurnInput = dir
        }
    }

    fun clearQueuedTurn() {
        queuedTurnInput = Direction.NONE
    }

    fun requestFire() {
        if (phase == GamePhase.PLAYING && player.alive) {
            fireRequested = true
        }
    }

    fun hasEmeraldAt(h: Int, v: Int): Boolean =
        h in 0 until DigConstants.MWIDTH && v in 0 until DigConstants.MHEIGHT &&
            emeraldGrid[v * DigConstants.MWIDTH + h]

    fun activeEnemyCount(): Int {
        var count = 0
        for (i in 0 until enemies.size) {
            val e = enemies[i]
            if (e.active && e.alive) count++
        }
        return count
    }

    fun drainEvents(out: MutableList<DigEvent>) {
        if (eventQueue.isNotEmpty()) {
            out.addAll(eventQueue)
            eventQueue.clear()
        }
    }

    fun hudSnapshot(): HudSnapshot {
        val rechargeProgress = if (fireRechargeTicksTotal > 0) {
            1f - (fireRechargeRemaining.toFloat() / fireRechargeTicksTotal.toFloat()).coerceIn(0f, 1f)
        } else {
            1f
        }
        val fireReady = !fireball.active && fireRechargeRemaining == 0
        val cached = cachedHudSnapshot
        if (cached != null &&
            cached.phase == phase &&
            cached.score == score &&
            cached.highScore == highScore &&
            cached.level == level &&
            cached.lives == lives &&
            cached.emeraldsRemaining == emeraldsRemaining &&
            cached.bonusActive == bonusActive &&
            cached.bonusTimeLeft == bonusTimeLeft &&
            cached.fireRechargeProgress == rechargeProgress &&
            cached.fireReady == fireReady &&
            cached.isNewBest == isNewBest &&
            cached.soilTheme == soilTheme
        ) {
            return cached
        }
        val next = HudSnapshot(
            phase = phase,
            score = score,
            highScore = highScore,
            level = level,
            lives = lives,
            emeraldsRemaining = emeraldsRemaining,
            bonusActive = bonusActive,
            bonusTimeLeft = bonusTimeLeft,
            fireRechargeProgress = rechargeProgress,
            fireReady = fireReady,
            isNewBest = isNewBest,
            soilTheme = soilTheme,
        )
        cachedHudSnapshot = next
        return next
    }

    fun loadLevel(targetLevel: Int) {
        level = targetLevel.coerceAtLeast(1)
        val layoutIdx = LevelCatalog.layoutIndexForLevel(level)
        val rows = LevelCatalog.LAYOUTS[layoutIdx]
        soilTheme = LevelCatalog.soilThemeForLevel(level)

        tunnelField.initFromLayout(rows)
        bags.clear()
        emeraldGrid.fill(false)
        emeraldsRemaining = 0

        var bagId = 0
        for (v in 0 until DigConstants.MHEIGHT) {
            val row = rows[v]
            for (h in 0 until DigConstants.MWIDTH) {
                when (row[h]) {
                    'C' -> {
                        emeraldGrid[v * DigConstants.MWIDTH + h] = true
                        emeraldsRemaining++
                    }
                    'B' -> {
                        if (bags.size < DigConstants.MAX_BAGS) {
                            bags.add(BagEntity(bagId++, h * DigConstants.CELL_W, v * DigConstants.CELL_H))
                        }
                    }
                }
            }
        }

        player.resetForSpawn()
        player.invincibleTicks = 0
        tunnelField.carveAt(player.x, player.y, Direction.NONE)

        resetWaveAndBonusState()
        fireRechargeTicksTotal = LevelCatalog.fireRechargeTicks(level)
        fireRechargeRemaining = 0
        fireball.reset()
        deathStage = DeathStage.NONE
    }

    private fun resetWaveAndBonusState() {
        for (enemy in enemies) {
            enemy.active = false
            enemy.alive = false
            enemy.squashedByBagId = -1
            enemy.hnt = 0
            enemy.pauseTicks = 0
            enemy.stime = 0
            enemy.kind = EnemyKind.CRAWLER
        }
        totalMonsters = LevelCatalog.totalMonsters(level)
        spawnedMonsters = 0
        nextMonTime = 5

        bonusCherryVisible = false
        bonusCollectedThisLevel = false
        bonusActive = false
        startBonusTimeLeft = 0
        bonusTimeLeft = 0
        bonusEatPoints = DigConstants.BONUS_EAT_BASE_POINTS
        emOctTime = 0
        emChain = 0
    }

    /**
     * Advances the simulation by one authentic 12.5 Hz (80 ms) logical tick.
     */
    fun stepTick() {
        tickCount++
        snapshotAllPositions()

        when (phase) {
            GamePhase.READY, GamePhase.PAUSED, GamePhase.GAME_OVER -> return
            GamePhase.LEVEL_COMPLETE -> {
                levelCompleteTicksRemaining--
                if (levelCompleteTicksRemaining <= 0) {
                    loadLevel(level + 1)
                    phase = GamePhase.PLAYING
                }
                return
            }
            GamePhase.PLAYER_DYING -> {
                stepDeathSequence()
                return
            }
            GamePhase.PLAYING -> Unit
        }

        // Decrement timers
        if (emOctTime > 0) {
            emOctTime--
            if (emOctTime == 0) {
                emChain = 0
            }
        }
        if (player.invincibleTicks > 0) {
            player.invincibleTicks--
        }
        if (fireRechargeRemaining > 0) {
            fireRechargeRemaining--
        }
        if (bonusActive) {
            if (startBonusTimeLeft > 0) {
                startBonusTimeLeft--
            } else if (bonusTimeLeft > 0) {
                bonusTimeLeft--
                if (bonusTimeLeft == 0) {
                    bonusActive = false
                }
            }
        }

        // 1. Player update
        stepPlayer()
        if (phase != GamePhase.PLAYING) return

        // 2. Fireball discharge & update
        stepFireball()
        if (phase != GamePhase.PLAYING) return

        // 3. Bags wobble, fall, crushing & gold decay
        stepBags()
        if (phase != GamePhase.PLAYING) return

        // 4. Monster spawning, bonus cherry & AI
        stepSpawningAndCherry()
        stepEnemies()
        if (phase != GamePhase.PLAYING) return

        // 5. Level completion check
        checkLevelClear()
    }

    private fun snapshotAllPositions() {
        player.snapshotPrev()
        fireball.snapshotPrev()
        for (i in 0 until bags.size) bags[i].snapshotPrev()
        for (i in 0 until enemies.size) enemies[i].snapshotPrev()
    }

    private fun stepPlayer() {
        if (!player.alive) return

        if (player.bagTime > 0) {
            player.bagTime--
            return
        }

        val desired = resolveDesiredDirection()
        if (desired == Direction.NONE) {
            checkPlayerPickupsAndCollisions()
            return
        }

        // Apply turn only when aligned on the orthogonal grid axis
        val canTurn = when {
            desired == player.dir -> true
            desired == player.dir.reverse() -> true
            desired.isVertical() -> player.rx == 0
            desired.isHorizontal() -> player.ry == 0
            else -> false
        }

        val moveDir = if (canTurn) {
            player.dir = desired
            if (desired == queuedTurnInput) {
                queuedTurnInput = Direction.NONE
            }
            desired
        } else {
            // Continue in current direction until intersection alignment
            if (activeMoveInput == Direction.NONE) Direction.NONE else player.dir
        }

        if (moveDir == Direction.NONE) {
            checkPlayerPickupsAndCollisions()
            return
        }

        val oldX = player.x
        val oldY = player.y
        val step = if (moveDir.isHorizontal()) DigConstants.STEP_X else DigConstants.STEP_Y
        val nx = (player.x + moveDir.dx * step).coerceIn(0, DigConstants.MAX_X)
        val ny = (player.y + moveDir.dy * step).coerceIn(0, DigConstants.MAX_Y)

        if (nx == oldX && ny == oldY) {
            checkPlayerPickupsAndCollisions()
            return
        }

        player.x = nx
        player.y = ny
        player.animToggle = !player.animToggle

        // Check collision against intact/wobbling bags
        val collidingBag = findOverlappingSolidBag(player.x, player.y)
        if (collidingBag != null) {
            if (moveDir.isVertical()) {
                // Vertical push into bag fails, reverts step, reverses facing direction
                player.x = oldX
                player.y = oldY
                player.dir = moveDir.reverse()
                checkPlayerPickupsAndCollisions()
                return
            } else {
                // Horizontal bag push
                if (pushBagChain(collidingBag, moveDir, isPlayer = true)) {
                    player.bagTime = 1
                } else {
                    player.x = oldX
                    player.y = oldY
                    checkPlayerPickupsAndCollisions()
                    return
                }
            }
        }

        tunnelField.carveAt(player.x, player.y, moveDir)
        checkPlayerPickupsAndCollisions()
    }

    private fun resolveDesiredDirection(): Direction {
        val queued = queuedTurnInput
        if (queued != Direction.NONE && queued != player.dir) {
            val aligned = if (queued.isVertical()) player.rx == 0 else player.ry == 0
            if (aligned || queued == player.dir.reverse()) {
                return queued
            }
        }
        return activeMoveInput
    }

    private fun checkPlayerPickupsAndCollisions() {
        // Emerald pickup when centered or overlapping cell
        if (player.rx <= 4 && player.ry <= 3) {
            val h = player.h
            val v = player.v
            if (hasEmeraldAt(h, v)) {
                collectEmerald(h, v)
            }
        }

        // Broken gold pickup
        for (i in 0 until bags.size) {
            val bag = bags[i]
            if (bag.state == BagState.BROKEN_GOLD &&
                abs(player.x - bag.x) < 12 &&
                abs(player.y - bag.y) < 12
            ) {
                bag.state = BagState.GONE
                awardScore(DigConstants.GOLD_NUGGET_POINTS)
                eventQueue.add(DigEvent.GoldCollected(bag.h, bag.v, DigConstants.GOLD_NUGGET_POINTS))
            }
        }

        // Bonus cherry pickup
        if (bonusCherryVisible &&
            abs(player.x - DigConstants.MONSTER_SPAWN_H * DigConstants.CELL_W) < 12 &&
            abs(player.y - DigConstants.MONSTER_SPAWN_V * DigConstants.CELL_H) < 12
        ) {
            activateBonusMode()
        }

        // Enemy contact (eat in bonus mode, else die if not invincible)
        for (i in 0 until enemies.size) {
            val enemy = enemies[i]
            if (!enemy.active || !enemy.alive || enemy.squashedByBagId >= 0) continue
            if (abs(player.x - enemy.x) < 12 && abs(player.y - enemy.y) < 12) {
                if (bonusActive) {
                    eatEnemyInBonusMode(enemy)
                } else if (player.invincibleTicks == 0) {
                    triggerPlayerDeath(byBag = false)
                    return
                }
            }
        }
    }

    private fun collectEmerald(h: Int, v: Int) {
        emeraldGrid[v * DigConstants.MWIDTH + h] = false
        emeraldsRemaining = (emeraldsRemaining - 1).coerceAtLeast(0)
        awardScore(DigConstants.EMERALD_POINTS)

        if (emOctTime > 0) {
            emChain++
        } else {
            emChain = 0
        }
        val completedOctave = emChain >= 7
        val emittedChain = emChain.coerceIn(0, 7)
        eventQueue.add(DigEvent.EmeraldCollected(h, v, emittedChain, completedOctave))

        if (completedOctave) {
            awardScore(DigConstants.OCTAVE_BONUS_POINTS)
            emChain = 0
            emOctTime = 0
        } else {
            emOctTime = DigConstants.EMERALD_OCTAVE_WINDOW_TICKS
        }
    }

    private fun activateBonusMode() {
        bonusCherryVisible = false
        bonusCollectedThisLevel = true
        bonusActive = true
        startBonusTimeLeft = DigConstants.BONUS_STROBE_TICKS
        bonusTimeLeft = LevelCatalog.bonusDurationTicks(level)
        bonusEatPoints = DigConstants.BONUS_EAT_BASE_POINTS
        awardScore(DigConstants.BONUS_CHERRY_POINTS)
        eventQueue.add(DigEvent.BonusActivated)
    }

    private fun eatEnemyInBonusMode(enemy: EnemyEntity) {
        val pts = bonusEatPoints
        bonusEatPoints *= 2
        enemy.active = false
        enemy.alive = false
        totalMonsters++
        awardScore(pts)
        eventQueue.add(DigEvent.EnemyEatenBonus(enemy.x, enemy.y, pts))
    }

    private fun stepFireball() {
        if (fireRequested) {
            fireRequested = false
            if (!fireball.active && fireRechargeRemaining == 0 && player.alive) {
                val dir = if (player.dir == Direction.NONE) Direction.RIGHT else player.dir
                fireball.active = true
                fireball.exploding = false
                fireball.expsn = 0
                fireball.dir = dir
                fireball.x = player.x
                fireball.y = player.y
                fireball.prevX = player.x
                fireball.prevY = player.y
                fireRechargeTicksTotal = LevelCatalog.fireRechargeTicks(level)
                fireRechargeRemaining = fireRechargeTicksTotal
                eventQueue.add(DigEvent.FireShot(fireball.x, fireball.y, dir))
            }
        }

        if (!fireball.active) return

        if (fireball.exploding) {
            fireball.expsn++
            if (fireball.expsn > DigConstants.FIRE_EXPLODE_TICKS) {
                fireball.reset()
            }
            return
        }

        // Advance in 2 sub-steps to prevent tunneling past entities or thin walls
        val totalDx = fireball.dir.dx * DigConstants.FIRE_DX
        val totalDy = fireball.dir.dy * DigConstants.FIRE_DY
        for (sub in 1..2) {
            val nextX = fireball.x + (totalDx / 2 + if (sub == 1) totalDx % 2 else 0)
            val nextY = fireball.y + (totalDy / 2 + if (sub == 1) totalDy % 2 else 0)

            if (nextX < 0 || nextX > DigConstants.MAX_X || nextY < 0 || nextY > DigConstants.MAX_Y) {
                fireball.x = nextX.coerceIn(0, DigConstants.MAX_X)
                fireball.y = nextY.coerceIn(0, DigConstants.MAX_Y)
                explodeFireball()
                return
            }

            fireball.x = nextX
            fireball.y = nextY

            // Hit live enemy
            var hitEnemy: EnemyEntity? = null
            for (i in 0 until enemies.size) {
                val e = enemies[i]
                if (e.active && e.alive && e.squashedByBagId < 0 &&
                    abs(fireball.x - e.x) < 14 && abs(fireball.y - e.y) < 13
                ) {
                    hitEnemy = e
                    break
                }
            }
            if (hitEnemy != null) {
                hitEnemy.active = false
                hitEnemy.alive = false
                awardScore(DigConstants.ENEMY_KILL_POINTS)
                eventQueue.add(
                    DigEvent.EnemyKilled(hitEnemy.x, hitEnemy.y, byBag = false, points = DigConstants.ENEMY_KILL_POINTS),
                )
                explodeFireball()
                return
            }

            // Hit bag
            var hitBag: BagEntity? = null
            for (i in 0 until bags.size) {
                val b = bags[i]
                if (b.isSolidForBlocking && abs(fireball.x - b.x) < 14 && abs(fireball.y - b.y) < 13) {
                    hitBag = b
                    break
                }
            }
            if (hitBag != null) {
                explodeFireball()
                return
            }

            // Hit bonus cherry
            if (bonusCherryVisible &&
                abs(fireball.x - DigConstants.MONSTER_SPAWN_H * DigConstants.CELL_W) < 12 &&
                abs(fireball.y - DigConstants.MONSTER_SPAWN_V * DigConstants.CELL_H) < 12
            ) {
                bonusCherryVisible = false
                bonusCollectedThisLevel = true
                explodeFireball()
                return
            }

            // Hit uncarved solid dirt
            if (tunnelField.hitsSolidDirt(fireball.x, fireball.y, fireball.dir)) {
                explodeFireball()
                return
            }
        }
    }

    private fun explodeFireball() {
        fireball.exploding = true
        fireball.expsn = 1
        eventQueue.add(DigEvent.FireExplode(fireball.x, fireball.y))
    }

    private fun stepBags() {
        val goldLife = LevelCatalog.goldTimeTicks(level)

        for (i in 0 until bags.size) {
            val bag = bags[i]
            when (bag.state) {
                BagState.GONE -> continue
                BagState.BROKEN_GOLD -> {
                    bag.gt++
                    // Undercutting dirt under broken gold accelerates collapse to 10 remaining ticks
                    if (tunnelField.isDugBelowGold(bag.h, bag.v) && bag.gt < goldLife - 10) {
                        bag.gt = goldLife - 10
                    }
                    if (bag.gt >= goldLife) {
                        bag.state = BagState.GONE
                    }
                }
                BagState.INTACT -> {
                    if (bag.xr == 0 && bag.v < DigConstants.MHEIGHT - 1 &&
                        !tunnelField.hasBagSupport(bag.h, bag.v) &&
                        !isDiggerUnderBag(bag)
                    ) {
                        bag.state = BagState.WOBBLING
                        bag.wt = DigConstants.BAG_WOBBLE_TICKS
                        eventQueue.add(DigEvent.BagWobble(bag.h, bag.v))
                    }
                }
                BagState.WOBBLING -> {
                    if (isDiggerUnderBag(bag)) {
                        // Hold wobble while player continues vertically directly under bag
                        continue
                    }
                    bag.wt--
                    if (bag.wt <= 0) {
                        bag.state = BagState.FALLING
                        bag.dir = Direction.DOWN
                        bag.fallh = 0
                        bag.unfallen = false
                        eventQueue.add(DigEvent.BagFall(bag.h, bag.v))
                    }
                }
                BagState.FALLING -> {
                    stepFallingBag(bag)
                    if (phase != GamePhase.PLAYING) return
                }
            }
        }
    }

    private fun stepFallingBag(bag: BagEntity) {
        bag.y = (bag.y + DigConstants.BAG_FALL_DY).coerceAtMost(DigConstants.MAX_Y)
        tunnelField.carveAt(bag.x, bag.y, Direction.DOWN)

        // Destroy emerald in bag's cell
        if (bag.yr <= 6 && hasEmeraldAt(bag.h, bag.v)) {
            emeraldGrid[bag.v * DigConstants.MWIDTH + bag.h] = false
            emeraldsRemaining = (emeraldsRemaining - 1).coerceAtLeast(0)
        }

        // Scare upward-moving enemies in the same column
        for (i in 0 until enemies.size) {
            val enemy = enemies[i]
            if (!enemy.active || !enemy.alive || enemy.squashedByBagId >= 0) continue
            if (enemy.h == bag.h && enemy.v >= bag.v && enemy.dir == Direction.UP) {
                enemy.dir = Direction.DOWN
            }
            // Catch/drag collided enemies
            if (abs(enemy.x - bag.x) < 16 && abs(enemy.y - bag.y) < 15) {
                enemy.squashedByBagId = bag.id
            }
        }

        // Drag squashed enemies downward with the bag
        for (i in 0 until enemies.size) {
            val enemy = enemies[i]
            if (enemy.active && enemy.alive && enemy.squashedByBagId == bag.id) {
                enemy.x = bag.x
                enemy.y = bag.y
            }
        }

        // Crush player if player.y >= bag.y and overlapping
        if (player.alive && player.invincibleTicks == 0 &&
            abs(player.x - bag.x) < 14 && abs(player.y - bag.y) < 14 &&
            player.y >= bag.y
        ) {
            triggerPlayerDeath(byBag = true)
            return
        }

        // Track full rows fallen & check landing at cell boundary
        if (bag.yr == 0) {
            bag.fallh++
            val hitBottomOrDirt = bag.v >= DigConstants.MHEIGHT - 1 || tunnelField.hasBagSupport(bag.h, bag.v)
            if (hitBottomOrDirt) {
                landFallingBag(bag)
            }
        }
    }

    private fun killEnemiesSquashedBy(bagId: Int) {
        for (i in 0 until enemies.size) {
            val enemy = enemies[i]
            if (enemy.active && enemy.alive && enemy.squashedByBagId == bagId) {
                enemy.active = false
                enemy.alive = false
                enemy.squashedByBagId = -1
                awardScore(DigConstants.ENEMY_KILL_POINTS)
                eventQueue.add(
                    DigEvent.EnemyKilled(enemy.x, enemy.y, byBag = true, points = DigConstants.ENEMY_KILL_POINTS),
                )
            }
        }
    }

    private fun landFallingBag(bag: BagEntity) {
        // Squash any dragged enemies
        killEnemiesSquashedBy(bag.id)

        // Remove any underlying bag at the landing cell
        for (i in 0 until bags.size) {
            val other = bags[i]
            if (other.id != bag.id && other.state != BagState.GONE &&
                other.h == bag.h && other.v == bag.v
            ) {
                killEnemiesSquashedBy(other.id)
                other.state = BagState.GONE
            }
        }

        bag.dir = Direction.NONE
        if (bag.fallh > 1) {
            bag.state = BagState.BROKEN_GOLD
            bag.gt = 1
            eventQueue.add(DigEvent.BagBreak(bag.h, bag.v))
        } else {
            bag.state = BagState.INTACT
            bag.fallh = 0
        }
    }

    private fun isDiggerUnderBag(bag: BagEntity): Boolean {
        if (!player.alive || player.h != bag.h) return false
        val verticallyUnder = player.y > bag.y && player.y <= bag.y + DigConstants.CELL_H + 15
        return verticallyUnder && player.dir.isVertical() && activeMoveInput.isVertical()
    }

    private fun findOverlappingSolidBag(ex: Int, ey: Int): BagEntity? {
        for (i in 0 until bags.size) {
            val b = bags[i]
            if (b.isSolidForBlocking && abs(ex - b.x) < DigConstants.CELL_W && abs(ey - b.y) < DigConstants.CELL_H) {
                return b
            }
        }
        return null
    }

    /**
     * Attempts to push [headBag] (and any adjacent resting bags ahead of it) horizontally in [dir].
     */
    private fun pushBagChain(headBag: BagEntity, dir: Direction, isPlayer: Boolean): Boolean {
        if (!dir.isHorizontal()) return false
        if (headBag.state == BagState.FALLING || headBag.yr != 0) return false

        val chain = scratchPushChain
        chain.clear()
        var current: BagEntity? = headBag
        val dx = dir.dx * DigConstants.STEP_X

        while (current != null) {
            if (current.state == BagState.FALLING || current.yr != 0) return false
            val targetX = current.x + dx
            if (targetX < 0 || targetX > DigConstants.MAX_X) return false
            if (!isPlayer && player.alive && abs(targetX - player.x) < DigConstants.CELL_W &&
                abs(current.y - player.y) < DigConstants.CELL_H
            ) {
                return false
            }
            for (i in 0 until enemies.size) {
                val enemy = enemies[i]
                if (enemy.active && enemy.alive && enemy.squashedByBagId < 0 &&
                    abs(targetX - enemy.x) < DigConstants.CELL_W &&
                    abs(current.y - enemy.y) < DigConstants.CELL_H
                ) {
                    return false
                }
            }
            chain.add(current)
            val currY = current.y
            var nextBag: BagEntity? = null
            for (i in 0 until bags.size) {
                val b = bags[i]
                if (b.isSolidForBlocking &&
                    abs(targetX - b.x) < DigConstants.CELL_W &&
                    abs(currY - b.y) < DigConstants.CELL_H &&
                    !chain.contains(b)
                ) {
                    nextBag = b
                    break
                }
            }
            current = nextBag
        }

        for (i in 0 until chain.size) {
            val b = chain[i]
            b.x += dx
            tunnelField.carveAt(b.x, b.y, dir)
            if (b.xr == 0 && b.v < DigConstants.MHEIGHT - 1 && !tunnelField.hasBagSupport(b.h, b.v)) {
                // Pushing a bag into an open shaft triggers an immediate drop (wt = 0)
                b.state = BagState.FALLING
                b.dir = Direction.DOWN
                b.wt = 0
                b.fallh = 0
                b.unfallen = false
                eventQueue.add(DigEvent.BagFall(b.h, b.v))
            }
        }
        return true
    }

    private fun stepSpawningAndCherry() {
        val maxOnScreen = LevelCatalog.maxOnScreen(level)
        if (nextMonTime > 0) {
            nextMonTime--
        }

        if (nextMonTime == 0 && spawnedMonsters < totalMonsters && activeEnemyCount() < maxOnScreen) {
            var slot: EnemyEntity? = null
            for (i in 0 until enemies.size) {
                val e = enemies[i]
                if (!e.active) {
                    slot = e
                    break
                }
            }
            if (slot != null) {
                slot.active = true
                slot.alive = true
                slot.kind = EnemyKind.CRAWLER
                slot.x = DigConstants.MONSTER_SPAWN_H * DigConstants.CELL_W
                slot.y = DigConstants.MONSTER_SPAWN_V * DigConstants.CELL_H
                slot.prevX = slot.x
                slot.prevY = slot.y
                slot.dir = Direction.LEFT
                slot.stime = DigConstants.MONSTER_SPAWN_STUN_TICKS
                slot.pauseTicks = 0
                slot.hnt = 0
                slot.squashedByBagId = -1
                slot.animToggle = false

                spawnedMonsters++
                nextMonTime = LevelCatalog.spawnGapTicks(level)
            }
        }

        if (spawnedMonsters >= totalMonsters && nextMonTime == 0 &&
            !bonusCherryVisible && !bonusCollectedThisLevel && !bonusActive
        ) {
            bonusCherryVisible = true
            eventQueue.add(DigEvent.BonusCherrySpawned)
        }
    }

    private fun stepEnemies() {
        val lev10 = LevelCatalog.levOf10(level)
        val frustrationLimit = LevelCatalog.frustrationThreshold(level)
        val revertLimit = LevelCatalog.burrowerRevertThreshold(level)

        for (i in 0 until enemies.size) {
            val enemy = enemies[i]
            if (!enemy.active || !enemy.alive || enemy.squashedByBagId >= 0) continue

            if (enemy.stime > 0) {
                enemy.stime--
                continue
            }
            if (enemy.pauseTicks > 0) {
                enemy.pauseTicks--
                continue
            }

            // Classic Crawler random double-step probability 1 / (15 - L)
            val stepsToMove = if (enemy.kind == EnemyKind.CRAWLER &&
                rng.nextInt(15 - lev10) == 0
            ) 2 else 1

            for (stepIter in 0 until stepsToMove) {
                if (!enemy.active || !enemy.alive || enemy.squashedByBagId >= 0) break
                moveEnemyOneStep(enemy, lev10, frustrationLimit, revertLimit)
                if (phase != GamePhase.PLAYING) return
                if (enemy.pauseTicks > 0) break
            }
        }
    }

    private fun moveEnemyOneStep(
        enemy: EnemyEntity,
        lev10: Int,
        frustrationLimit: Int,
        revertLimit: Int,
    ) {
        if (enemy.xr == 0 && enemy.yr == 0) {
            val prevDir = enemy.dir
            val chosen = chooseEnemyDirection(enemy, lev10)
            if (chosen != prevDir && enemy.kind == EnemyKind.CRAWLER) {
                enemy.dir = chosen
                enemy.pauseTicks++
                return
            }
            enemy.dir = chosen
        }

        val dir = enemy.dir
        if (dir == Direction.NONE) return

        val oldX = enemy.x
        val oldY = enemy.y
        val delta = if (dir.isHorizontal()) DigConstants.STEP_X else DigConstants.STEP_Y
        val nx = (enemy.x + dir.dx * delta).coerceIn(0, DigConstants.MAX_X)
        val ny = (enemy.y + dir.dy * delta).coerceIn(0, DigConstants.MAX_Y)

        if (nx == oldX && ny == oldY) {
            enemy.dir = dir.reverse()
            return
        }

        enemy.x = nx
        enemy.y = ny
        enemy.animToggle = !enemy.animToggle

        // Monster-monster collision
        var collidedPeer: EnemyEntity? = null
        for (i in 0 until enemies.size) {
            val e = enemies[i]
            if (e.slot != enemy.slot && e.active && e.alive && e.squashedByBagId < 0 &&
                abs(e.x - enemy.x) < 14 && abs(e.y - enemy.y) < 13
            ) {
                collidedPeer = e
                break
            }
        }
        if (collidedPeer != null) {
            enemy.pauseTicks++
            if (collidedPeer.dir == enemy.dir) {
                enemy.dir = enemy.dir.reverse()
            }
            if (enemy.kind == EnemyKind.CRAWLER) {
                enemy.hnt++
                if (enemy.hnt > frustrationLimit) {
                    enemy.kind = EnemyKind.BURROWER
                    enemy.hnt = 0
                }
            }
        }

        // Bag interaction
        val hitBag = findOverlappingSolidBag(enemy.x, enemy.y)
        if (hitBag != null) {
            if (enemy.kind == EnemyKind.BURROWER && enemy.hnt > 1 && hitBag.state != BagState.FALLING) {
                // Burrower destroys resting/wobbling bags once active (hnt > 1), never falling bags
                killEnemiesSquashedBy(hitBag.id)
                hitBag.state = BagState.GONE
            } else if (dir.isHorizontal()) {
                val pushed = pushBagChain(hitBag, dir, isPlayer = false)
                if (!pushed) {
                    enemy.x = oldX
                    enemy.y = oldY
                    enemy.dir = dir.reverse()
                    if (enemy.kind == EnemyKind.CRAWLER) {
                        enemy.hnt++
                        if (enemy.hnt > frustrationLimit) {
                            enemy.kind = EnemyKind.BURROWER
                            enemy.hnt = 0
                        }
                    }
                }
            } else {
                enemy.x = oldX
                enemy.y = oldY
                enemy.dir = dir.reverse()
                if (enemy.kind == EnemyKind.CRAWLER) {
                    enemy.hnt++
                    if (enemy.hnt > frustrationLimit) {
                        enemy.kind = EnemyKind.BURROWER
                        enemy.hnt = 0
                    }
                }
            }
        }

        // Broken gold eaten by enemy (0 pts)
        for (i in 0 until bags.size) {
            val bag = bags[i]
            if (bag.state == BagState.BROKEN_GOLD &&
                abs(enemy.x - bag.x) < 12 && abs(enemy.y - bag.y) < 12
            ) {
                bag.state = BagState.GONE
            }
        }

        // Burrower carves dirt, eats emeralds (0 pts), and eventually reverts to Crawler
        if (enemy.kind == EnemyKind.BURROWER) {
            tunnelField.carveAt(enemy.x, enemy.y, dir)
            if (enemy.xr <= 4 && enemy.yr <= 3 && hasEmeraldAt(enemy.h, enemy.v)) {
                emeraldGrid[enemy.v * DigConstants.MWIDTH + enemy.h] = false
                emeraldsRemaining = (emeraldsRemaining - 1).coerceAtLeast(0)
            }
            if (enemy.hnt < 100) {
                enemy.hnt++
            }
            if (enemy.hnt > revertLimit) {
                enemy.kind = EnemyKind.CRAWLER
                enemy.hnt = 0
            }
        }

        // Player-enemy collision
        if (player.alive && abs(player.x - enemy.x) < 12 && abs(player.y - enemy.y) < 12) {
            if (bonusActive) {
                eatEnemyInBonusMode(enemy)
            } else if (player.invincibleTicks == 0) {
                triggerPlayerDeath(byBag = false)
            }
        }
    }

    private fun chooseEnemyDirection(enemy: EnemyEntity, lev10: Int): Direction {
        val dx = player.x - enemy.x
        val dy = player.y - enemy.y
        val horizPrimary = if (dx >= 0) Direction.RIGHT else Direction.LEFT
        val vertPrimary = if (dy >= 0) Direction.DOWN else Direction.UP

        val ranked = scratchRankedDirs
        if (abs(dy) > abs(dx)) {
            ranked[0] = vertPrimary
            ranked[1] = horizPrimary
            ranked[2] = horizPrimary.reverse()
            ranked[3] = vertPrimary.reverse()
        } else {
            ranked[0] = horizPrimary
            ranked[1] = vertPrimary
            ranked[2] = vertPrimary.reverse()
            ranked[3] = horizPrimary.reverse()
        }

        // During Bonus Mode, invert priorities so enemies flee away from player
        if (bonusActive) {
            val t0 = ranked[0]
            ranked[0] = ranked[3]
            ranked[3] = t0
            val t1 = ranked[1]
            ranked[1] = ranked[2]
            ranked[2] = t1
        }

        // Demote reverse(currentDir) to p4 unless forced into a dead end
        val rev = enemy.dir.reverse()
        if (rev != Direction.NONE) {
            var revIdx = -1
            for (i in 0 until 4) {
                if (ranked[i] == rev) {
                    revIdx = i
                    break
                }
            }
            if (revIdx in 0..2) {
                for (i in revIdx until 3) {
                    ranked[i] = ranked[i + 1]
                }
                ranked[3] = rev
            }
        }

        // On levels < 6, occasionally swap p1 and p3 with probability 1 / (L + 5)
        if (level < 6 && rng.nextInt(lev10 + 5) == 0) {
            val tmp = ranked[0]
            ranked[0] = ranked[2]
            ranked[2] = tmp
        }

        if (enemy.kind == EnemyKind.BURROWER) {
            // Keep inside playfield bounds
            for (i in 0 until 4) {
                val d = ranked[i]
                if (canMoveInsideBounds(d, enemy.h, enemy.v)) {
                    return d
                }
            }
            return ranked[0]
        }

        // Crawler picks first priority direction with clear tunnel
        for (i in 0 until 4) {
            val d = ranked[i]
            if (tunnelField.isFieldClear(d, enemy.h, enemy.v)) {
                return d
            }
        }
        val fallback = enemy.dir.reverse()
        return if (tunnelField.isFieldClear(fallback, enemy.h, enemy.v)) fallback else enemy.dir
    }

    private fun canMoveInsideBounds(dir: Direction, h: Int, v: Int): Boolean = when (dir) {
        Direction.LEFT -> h > 0
        Direction.RIGHT -> h < DigConstants.MWIDTH - 1
        Direction.UP -> v > 0
        Direction.DOWN -> v < DigConstants.MHEIGHT - 1
        Direction.NONE -> false
    }

    private fun checkLevelClear() {
        val noEmeralds = emeraldsRemaining <= 0
        val allMonstersDefeated = spawnedMonsters >= totalMonsters && activeEnemyCount() == 0
        if (noEmeralds || allMonstersDefeated) {
            bonusActive = false
            bonusCherryVisible = false
            fireball.reset()
            phase = GamePhase.LEVEL_COMPLETE
            levelCompleteTicksRemaining = DigConstants.LEVEL_COMPLETE_TICKS
            eventQueue.add(DigEvent.StageCleared(level))
        }
    }

    private fun triggerPlayerDeath(byBag: Boolean) {
        if (!player.alive || phase == GamePhase.PLAYER_DYING) return
        player.alive = false
        bonusActive = false
        startBonusTimeLeft = 0
        bonusTimeLeft = 0
        bonusCherryVisible = false
        fireball.reset()
        phase = GamePhase.PLAYER_DYING
        deathStage = if (byBag) DeathStage.BAG_CRUSH else DeathStage.ANIM
        deathTicksRemaining = DigConstants.DEATH_ANIM_TICKS + DigConstants.DEATH_TOMBSTONE_TICKS
        eventQueue.add(DigEvent.PlayerDied(player.x, player.y, byBag))
    }

    private fun stepDeathSequence() {
        deathTicksRemaining--
        if (deathTicksRemaining <= DigConstants.DEATH_TOMBSTONE_TICKS) {
            deathStage = DeathStage.TOMBSTONE
        }
        if (deathTicksRemaining > 0) return

        deathStage = DeathStage.NONE
        lives = (lives - 1).coerceAtLeast(0)
        if (lives <= 0) {
            phase = GamePhase.GAME_OVER
            eventQueue.add(DigEvent.GameOver)
            return
        }

        // Respawn preserving carved tunnels and remaining emeralds
        for (bag in bags) {
            val onSpawn = bag.h == DigConstants.PLAYER_START_H && bag.v == DigConstants.PLAYER_START_V
            if (bag.state == BagState.WOBBLING ||
                bag.state == BagState.FALLING ||
                bag.state == BagState.BROKEN_GOLD ||
                onSpawn
            ) {
                bag.state = BagState.GONE
            }
        }
        resetWaveAndBonusState()
        player.resetForSpawn()
        player.invincibleTicks = DigConstants.RESPAWN_INVINCIBILITY_TICKS
        tunnelField.carveAt(player.x, player.y, Direction.NONE)
        fireRechargeTicksTotal = LevelCatalog.fireRechargeTicks(level)
        fireRechargeRemaining = 0
        fireball.reset()
        activeMoveInput = Direction.NONE
        queuedTurnInput = Direction.NONE
        fireRequested = false
        phase = GamePhase.PLAYING
    }

    private fun awardScore(points: Int) {
        if (points <= 0) return
        score += points
        if (score > highScore) {
            highScore = score
            isNewBest = true
        }
        val step = score / DigConstants.EXTRA_LIFE_SCORE
        while (step > nextExtraLifeStep) {
            nextExtraLifeStep++
            if (lives < DigConstants.MAX_LIVES) {
                lives++
                eventQueue.add(DigEvent.ExtraLifeAwarded)
            }
        }
    }
}
