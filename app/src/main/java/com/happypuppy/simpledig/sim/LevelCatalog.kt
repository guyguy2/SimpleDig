package com.happypuppy.simpledig.sim

/**
 * 8 original handcrafted 15x10 mine layouts designed specifically for Simple Dig.
 * Markers:
 * - 'S': pre-carved junction (horizontal + vertical)
 * - 'V': pre-carved vertical shaft
 * - 'H': pre-carved horizontal tunnel
 * - 'C': solid earth with emerald
 * - 'B': solid earth with gold bag
 * - ' ': solid earth without pickup
 */
object LevelCatalog {

    val LAYOUTS: List<List<String>> = listOf(
        // Stage 1 (Sandstone): Central shaft, side emerald pockets, balanced overhanging bags
        listOf(
            "S  B  SHHHHHHHS",
            "V  C  V   B   V",
            "V CCC V  CCC  V",
            "V     V  C C  V",
            "SHHHHHS  CCC  S",
            " C B C        V",
            " C   C  B   B V",
            " CCCCC  CCCCC V",
            "       V      V",
            "HHHHHHHSHHHHHHS",
        ),
        // Stage 2 (Sandstone): Twin vertical chambers with bag traps over main corridors
        listOf(
            "   B   SHHHHHHS",
            "  CCC  V  B   V",
            "  C C  V CCC  V",
            "SHHHHHHS C C  V",
            "V     C  CCC  S",
            "V B C C   B   V",
            "V C C C       V",
            "V CCC C  CCCC V",
            "V      V      V",
            "SHHHHHHSHHHHHHS",
        ),
        // Stage 3 (Copper): Winding upper gallery and deep emerald vaults
        listOf(
            "SHHHHHHS  B  HS",
            "V B   BV CCC  V",
            "V CCC  V C C  V",
            "V C C  SHHHHHHS",
            "V CCC  V   B  V",
            "S      V  CCC V",
            "  B  B V  C C V",
            " CCCCC V  CCC V",
            "       V      V",
            "HHHHHHHSHHHHHHS",
        ),
        // Stage 4 (Copper): Multi-tier bag shelves and twin outer shafts
        listOf(
            "S   B  SHHHHHHS",
            "V  CCC V  B B V",
            "V  C C V  CCC V",
            "SHHHHHHS      V",
            " C  B  C  CCC S",
            " C CCC C  C C V",
            " C  C  C  CCC V",
            " B     B      V",
            " CCC   V CCCC V",
            "HHHHHHHSHHHHHHS",
        ),
        // Stage 5 (Amethyst): Tight central fortress with diagonal emerald clusters
        listOf(
            "   B  SHHHHHHHS",
            "  CCC V B   B V",
            "  CCC V  CCC  V",
            "SHHHHHS  C C  V",
            "V  B  V  CCC  V",
            "V CCC V       S",
            "V C C SHHHHHHHS",
            "V CCC  B   B  V",
            "V     V CCC   V",
            "SHHHHHHSHHHHHHS",
        ),
        // Stage 6 (Amethyst): Staggered vertical shafts and high-value bag chains
        listOf(
            "S B S  SHHHHHHS",
            "V C V B V  B  V",
            "V C V C V CCC V",
            "V C SHHHS C C V",
            "S   V B V CCC S",
            "  B V C V     V",
            " CCCV C V B   V",
            " CCCV C V CCC V",
            "    V   V     V",
            "HHHHSHHHSHHHHHS",
        ),
        // Stage 7 (Basalt): Deep volcanic pockets with perilous top-row bags
        listOf(
            " B  S  B SHHHHS",
            "CCC V CCCV B  V",
            "C C V C CV CC V",
            "SHHHS SHHS CC S",
            "V B V V  V    V",
            "V C V V  V B  V",
            "V C V V  V CC V",
            "V C V V  V CC V",
            "V   V V  V    V",
            "SHHHSHSHHSHHHHS",
        ),
        // Stage 8 (Basalt): Grand cavern gauntlet with dense emerald ribbons
        listOf(
            "S B   B SHHHHHS",
            "VCCC CCCV B   V",
            "VC C C CV CCC V",
            "SHHHHHHHS C C V",
            "  B   B V CCC S",
            " CCC CCCV     V",
            " C C C CSHHHHHS",
            " CCC CCCV  B  V",
            "       VV CCC V",
            "HHHHHHHSSHHHHHS",
        ),
    )

    init {
        for ((idx, rows) in LAYOUTS.withIndex()) {
            require(rows.size == DigConstants.MHEIGHT) { "Layout $idx must have 10 rows" }
            for ((r, row) in rows.withIndex()) {
                require(row.length == DigConstants.MWIDTH) {
                    "Layout $idx row $r must have 15 columns, was ${row.length}"
                }
            }
        }
    }

    /**
     * Classic progression: 1..8 -> 6..8 -> repeats 5..8 indefinitely.
     */
    fun layoutIndexForLevel(level: Int): Int {
        val lvl = level.coerceAtLeast(1)
        return when {
            lvl <= 8 -> lvl - 1
            lvl <= 11 -> 5 + (lvl - 9) // stages 6, 7, 8 (indices 5, 6, 7)
            else -> 4 + ((lvl - 12) % 4) // repeats stages 5, 6, 7, 8 (indices 4..7)
        }
    }

    fun soilThemeForLevel(level: Int): SoilTheme =
        when (layoutIndexForLevel(level)) {
            0, 1 -> SoilTheme.SANDSTONE
            2, 3 -> SoilTheme.COPPER
            4, 5 -> SoilTheme.AMETHYST
            else -> SoilTheme.BASALT
        }

    fun levOf10(level: Int): Int = level.coerceIn(1, 10)

    fun totalMonsters(level: Int): Int = levOf10(level) + 5

    fun maxOnScreen(level: Int): Int {
        val l = levOf10(level)
        return when {
            l == 1 -> 3
            l <= 7 -> 4
            else -> 5
        }
    }

    fun spawnGapTicks(level: Int): Int = 45 - 2 * levOf10(level)

    fun fireRechargeTicks(level: Int): Int = levOf10(level) * 3 + 60

    fun goldTimeTicks(level: Int): Int = 150 - levOf10(level) * 10

    fun bonusDurationTicks(level: Int): Int = 250 - 20 * levOf10(level)

    fun frustrationThreshold(level: Int): Int = 10 - levOf10(level)

    fun burrowerRevertThreshold(level: Int): Int = 30 + 2 * levOf10(level)
}
