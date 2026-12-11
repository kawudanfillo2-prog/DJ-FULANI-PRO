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

    /**
     * Smooth phase correction. Positive wrapped error means the target deck
     * is ahead of the master and should slow down; the trim is capped at 2%.
     */
    fun phaseCorrection(previous: Float, targetPhase: Double, masterPhase: Double): Float {
        if (!previous.isFinite() || !targetPhase.isFinite() || !masterPhase.isFinite()) {
            return 1f
        }
        var phaseError = targetPhase - masterPhase
        if (phaseError > 0.5) phaseError -= 1.0
        if (phaseError < -0.5) phaseError += 1.0
        // Ignore sub-frame noise around exact alignment, but recover more
        // decisively from audible phase offsets before they accumulate.
        if (kotlin.math.abs(phaseError) < 0.005) phaseError = 0.0
        val desired = (1.0 - phaseError * 0.12).coerceIn(0.98, 1.02).toFloat()
        return (previous * 0.75f + desired * 0.25f).coerceIn(0.98f, 1.02f)
    }
}
