# Smart Sync Engine design

## Analysis result contract
Each track analysis should eventually provide:
- BPM hypotheses (including half/double-time alternatives) and calibrated confidence.
- Beat timestamps and downbeat/bar candidates.
- Kick and snare event timestamps with model confidence.
- Tempo-change segments and audio fingerprint.
- Model/version metadata.

## Matching pipeline
1. Validate both analyses and their confidence.
2. Compare plausible tempo hypotheses and calculate a safe stretch ratio.
3. Search offsets over a bounded window using beat-grid agreement.
4. Score kick-to-kick, snare-to-snare, and downbeat consistency.
5. Reject low-confidence or musically unsafe matches instead of forcing sync.
6. Return target tempo, offset, confidence, warnings, and analysis version.
7. Apply the result in the native mixer using a shared output audio clock.

## Real-time constraints
Cloud analysis is online, but network I/O must never run inside the real-time audio callback. The app downloads analysis metadata first; playback, time-stretching and phase correction execute locally.

## Validation
Measure BPM error, beat/downbeat F-measure, kick/snare precision and recall, alignment error (ms), drift over 10/30/60 minutes, audio underruns, clipping, CPU, RAM and thermal behavior.
