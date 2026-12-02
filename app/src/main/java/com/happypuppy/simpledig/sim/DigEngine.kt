package com.happypuppy.simpledig.sim

/**
 * Direct-dt frame accumulator driving 12.5 Hz (80 ms) logical simulation ticks.
 * Exposes [renderAlpha] in [0f, 1f) for smooth interpolation at any display refresh rate.
 */
class DigEngine(
    val simulation: DigSimulation,
) {
    private var tickAccumulator: Float = 0f

    var renderAlpha: Float = 0f
        private set

    fun resetTiming() {
        tickAccumulator = 0f
        renderAlpha = 0f
    }

    fun update(rawDt: Float) {
        val clampedDt = rawDt.coerceIn(0f, MAX_FRAME_DT)
        tickAccumulator += clampedDt

        var ticks = 0
        while (tickAccumulator >= DigConstants.LOGICAL_TICK_SEC && ticks < MAX_TICKS_PER_FRAME) {
            tickAccumulator -= DigConstants.LOGICAL_TICK_SEC
            simulation.stepTick()
            ticks++
        }
        if (ticks == MAX_TICKS_PER_FRAME && tickAccumulator >= DigConstants.LOGICAL_TICK_SEC) {
            tickAccumulator = DigConstants.LOGICAL_TICK_SEC * 0.99f
        }
        renderAlpha = (tickAccumulator / DigConstants.LOGICAL_TICK_SEC).coerceIn(0f, 1f)
    }

    companion object {
        const val FIXED_STEP: Float = 1f / 60f
        const val MAX_FRAME_DT: Float = 0.05f
        const val MAX_SUBSTEPS: Int = 4
        const val MAX_TICKS_PER_FRAME: Int = 2
    }
}
