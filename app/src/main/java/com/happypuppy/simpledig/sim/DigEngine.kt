package com.happypuppy.simpledig.sim

/**
 * Fixed-timestep 60 Hz frame accumulator driving 12.5 Hz (80 ms) logical simulation ticks.
 * Exposes [renderAlpha] in [0f, 1f) for smooth 60 FPS position interpolation.
 */
class DigEngine(
    val simulation: DigSimulation,
) {
    private var frameAccumulator: Float = 0f
    private var tickAccumulator: Float = 0f

    var renderAlpha: Float = 0f
        private set

    fun resetTiming() {
        frameAccumulator = 0f
        tickAccumulator = 0f
        renderAlpha = 0f
    }

    fun update(rawDt: Float) {
        val clampedDt = rawDt.coerceIn(0f, MAX_FRAME_DT)
        frameAccumulator += clampedDt

        var substeps = 0
        while (frameAccumulator >= FIXED_STEP && substeps < MAX_SUBSTEPS) {
            frameAccumulator -= FIXED_STEP
            tickAccumulator += FIXED_STEP
            while (tickAccumulator >= DigConstants.LOGICAL_TICK_SEC) {
                tickAccumulator -= DigConstants.LOGICAL_TICK_SEC
                simulation.stepTick()
            }
            substeps++
        }
        if (substeps == MAX_SUBSTEPS) {
            frameAccumulator = 0f
        }
        renderAlpha = (tickAccumulator / DigConstants.LOGICAL_TICK_SEC).coerceIn(0f, 1f)
    }

    companion object {
        const val FIXED_STEP: Float = 1f / 60f
        const val MAX_FRAME_DT: Float = 0.05f
        const val MAX_SUBSTEPS: Int = 4
    }
}
