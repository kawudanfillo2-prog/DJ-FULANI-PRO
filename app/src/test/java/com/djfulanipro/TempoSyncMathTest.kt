package com.djfulanipro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TempoSyncMathTest {
    @Test fun matches110BpmTrackTo140BpmMaster() {
        val ratio = TempoSyncMath.speedRatio(140f, 0f, 110f)
        assertEquals(140f / 110f, ratio!!, 0.0001f)
    }

    @Test fun includesMasterPitchInEffectiveTempo() {
        val ratio = TempoSyncMath.speedRatio(120f, 5f, 100f)
        assertEquals(1.26f, ratio!!, 0.0001f)
    }

    @Test fun rejectsUnsafeOrInvalidTempoRatios() {
        assertNull(TempoSyncMath.speedRatio(240f, 0f, 50f))
        assertNull(TempoSyncMath.speedRatio(Float.NaN, 0f, 120f))
        assertNull(TempoSyncMath.speedRatio(120f, 0f, 0f))
    }

    @Test fun alignsFractionalBeatPhaseAndPreservesTargetSection() {
        // Master is 1.5 beats after its marker; target is 8.25 beats in.
        // Sync should retain target beat 8 and move it to phase 0.5.
        val aligned = TempoSyncMath.alignedTargetPositionMs(
            masterPositionMs = 750L,
            masterBeatZeroMs = 0L,
            masterBpm = 120f,
            targetPositionMs = 4_125L,
            targetBeatZeroMs = 0L,
            targetBpm = 120f
        )
        assertEquals(4_250L, aligned)
    }

    @Test fun phaseAlignmentUsesDifferentTrackBeatLengths() {
        val aligned = TempoSyncMath.alignedTargetPositionMs(
            masterPositionMs = 750L,
            masterBeatZeroMs = 0L,
            masterBpm = 120f,
            targetPositionMs = 4_090L,
            targetBeatZeroMs = 0L,
            targetBpm = 110f
        )
        // Target is on beat 7 at phase 0.5: 7.5 * 60000 / 110.
        assertEquals(4_090L, aligned)
    }

    @Test fun alignsUsingMeasuredBeatIntervalsRatherThanAverageBpm() {
        val aligned = TempoSyncMath.alignUsingBeatGrids(
            masterPositionMs = 1_250L,
            masterBeatTimesMs = longArrayOf(0L, 500L, 1_000L, 1_500L, 2_000L),
            targetPositionMs = 4_100L,
            targetBeatTimesMs = longArrayOf(3_000L, 3_520L, 4_050L, 4_580L, 5_100L)
        )
        // Master is halfway through its 1,000..1,500 interval.
        // Target keeps its current 4,050..4,580 interval and takes the same phase.
        assertEquals(4_315L, aligned)
    }

    @Test fun beatGridPhaseRejectsPositionsOutsideAnalyzedMasterClock() {
        assertNull(TempoSyncMath.phaseAtPosition(2_100L, longArrayOf(0L, 500L, 1_000L, 1_500L, 2_000L)))
    }

    @Test fun phaseCorrectionSlowsDownWhenTargetIsAhead() {
        val correction = TempoSyncMath.phaseCorrection(1f, 0.30, 0.10)
        assertEquals(true, correction < 1f)
        assertEquals(true, correction >= 0.98f)
    }

    @Test fun phaseCorrectionSpeedsUpWhenTargetIsBehindAcrossBeatWrap() {
        val correction = TempoSyncMath.phaseCorrection(1f, 0.98, 0.02)
        assertEquals(true, correction > 1f)
        assertEquals(true, correction <= 1.02f)
    }

    @Test fun phaseCorrectionResetsOnInvalidPhaseInput() {
        assertEquals(1f, TempoSyncMath.phaseCorrection(1f, Double.NaN, 0.2), 0f)
    }
}
