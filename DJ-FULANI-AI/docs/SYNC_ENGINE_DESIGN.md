# Smart Sync Engine design

## Analysis result contract
Each track analysis should eventually provide:
- BPM hypotheses (including half/double-time alternatives) and calibrated confidence.
- Beat timestamps and downbeat/bar candidates.
- Kick and snare event timestamps with model confidence.
- Tempo-change segments and audio fingerprint.
- Model/version metadata.

## Implemented proposal stage
The current API validates beat timestamp order, chooses the lowest-stretch tempo interpretation (preferring the detector's native BPM on ties), estimates each track's circular beat phase, and computes a beat-file seek offset modulo one beat. Confidence combines circular phase concentration with beat-interval regularity. It rejects missing/invalid grids and warns when required tempo change exceeds the configured safe limit.

This is a proposal only. The present kick/snare outputs are spectral heuristics, not trained classifications; downbeat phase is provisional. The API does not play, time-stretch, phase-lock or mix audio.

## Matching pipeline
1. Validate both analyses and their confidence.
2. Compare plausible tempo hypotheses and calculate a safe stretch ratio.
3. Estimate phase offset from robust circular beat-grid phase.
4. In future, score kick-to-kick, snare-to-snare, and downbeat consistency.
5. Reject low-confidence or musically unsafe matches instead of forcing sync.
6. Return target tempo, offset, confidence, warnings, and analysis version.
7. Apply the result in the native mixer using a shared output audio clock.

## Real-time constraints
Cloud analysis is online, but network I/O must never run inside the real-time audio callback. The app downloads analysis metadata first; playback, time-stretching and phase correction execute locally.

## Validation
Current unit tests cover exact phase offset, phase wraparound, small timing jitter, irregular grids, insufficient events, non-monotonic timestamps and excessive stretch. Production validation must additionally measure BPM error, beat/downbeat F-measure, kick/snare precision and recall, alignment error (ms), drift over 10/30/60 minutes, audio underruns, clipping, CPU, RAM and thermal behavior.
