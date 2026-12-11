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

    /** Fractional phase inside the observed beat interval at a source timestamp. */
    fun phaseAtPosition(positionMs: Long, beatTimesMs: LongArray): Double? {
        if (beatTimesMs.size < 2 || positionMs < beatTimesMs.first() || positionMs > beatTimesMs.last()) return null
        val index = beatTimesMs.indexOfLast { it <= positionMs }.coerceIn(0, beatTimesMs.size - 2)
        val start = beatTimesMs[index]
        val end = beatTimesMs[index + 1]
        if (end <= start) return null
        return ((positionMs - start).toDouble() / (end - start)).coerceIn(0.0, 1.0)
    }

    /**
     * Match the master's measured beat phase to the target's nearest local beat interval.
     * This uses analyzed beat timestamps instead of assuming a perfectly straight BPM grid.
     */
    fun alignUsingBeatGrids(
        masterPositionMs: Long,
        masterBeatTimesMs: LongArray,
        targetPositionMs: Long,
        targetBeatTimesMs: LongArray,
    ): Long? {
        val phase = phaseAtPosition(masterPositionMs, masterBeatTimesMs) ?: return null
        if (targetBeatTimesMs.size < 2) return null
        val targetIndex = targetBeatTimesMs.indexOfLast { it <= targetPositionMs }
            .coerceIn(0, targetBeatTimesMs.size - 2)
        val start = targetBeatTimesMs[targetIndex]
        val end = targetBeatTimesMs[targetIndex + 1]
        if (end <= start) return null
        return (start + phase * (end - start)).toLong().coerceAtLeast(0L)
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
        val desired = (1.0 - phaseError * 0.08).coerceIn(0.98, 1.02).toFloat()
        return (previous * 0.85f + desired * 0.15f).coerceIn(0.98f, 1.02f)
    }
}
