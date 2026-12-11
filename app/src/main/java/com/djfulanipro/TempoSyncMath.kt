package com.djfulanipro

import kotlin.math.floor

/**
 * Pure tempo-sync calculations shared by the DJ UI and local unit tests.
 * BPM values are the original track tempos; master pitch is applied only
 * to the effective master tempo.
 */
internal object TempoSyncMath {
    fun speedRatio(masterBpm: Float, masterPitchPercent: Float, targetBpm: Float): Float? {
        if (!masterBpm.isFinite() || !masterPitchPercent.isFinite() ||
            !targetBpm.isFinite() || masterBpm <= 0f || targetBpm <= 0f) return null
        val effectiveMaster = masterBpm * (1f + masterPitchPercent / 100f)
        if (!effectiveMaster.isFinite() || effectiveMaster <= 0f) return null
        val ratio = effectiveMaster / targetBpm
        return ratio.takeIf { it.isFinite() && it in 0.5f..2.0f }
    }

    /**
     * Align target to the master's fractional beat phase without jumping
     * to another musical bar/section. Both positions use source milliseconds.
     */
    fun alignedTargetPositionMs(
        masterPositionMs: Long,
        masterBeatZeroMs: Long,
        masterBpm: Float,
        targetPositionMs: Long,
        targetBeatZeroMs: Long,
        targetBpm: Float
    ): Long? {
        if (!masterBpm.isFinite() || !targetBpm.isFinite() ||
            masterBpm <= 0f || targetBpm <= 0f) return null
        val masterBeatMs = 60_000.0 / masterBpm.toDouble()
        val targetBeatMs = 60_000.0 / targetBpm.toDouble()
        val masterRaw = (masterPositionMs - masterBeatZeroMs).toDouble() / masterBeatMs
        val targetRaw = (targetPositionMs - targetBeatZeroMs).toDouble() / targetBeatMs
        if (!masterRaw.isFinite() || !targetRaw.isFinite()) return null
        val phase = masterRaw - floor(masterRaw)
        val targetBeat = floor(targetRaw)
        val aligned = targetBeatZeroMs + ((targetBeat + phase) * targetBeatMs).toLong()
        return aligned.coerceAtLeast(0L)
    }
}
