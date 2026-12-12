"""Conservative beat-grid alignment proposal; never claims to mix audio."""
from dataclasses import asdict, dataclass
import math


@dataclass
class AlignmentProposal:
    song_bpm: float | None
    beat_bpm: float | None
    target_bpm: float | None
    beat_playback_offset_seconds: float | None
    stretch_percent: float | None
    confidence: float
    status: str
    explanation: str

    def to_dict(self):
        return asdict(self)


def _valid_bpm(value):
    try:
        value = float(value)
        return math.isfinite(value) and 40.0 <= value <= 240.0
    except (TypeError, ValueError):
        return False


def _phase_and_coherence(times, period):
    """Circular mean of beat phases; coherence is 0..1 and tolerates wraparound."""
    phases = [2.0 * math.pi * ((float(t) % period) / period) for t in times[:256]]
    if not phases:
        return 0.0, 0.0
    x = sum(math.cos(p) for p in phases) / len(phases)
    y = sum(math.sin(p) for p in phases) / len(phases)
    angle = math.atan2(y, x) % (2.0 * math.pi)
    return (angle / (2.0 * math.pi)) * period, math.hypot(x, y)


def _valid_grid(times):
    if len(times) < 4:
        return False
    try:
        values = [float(t) for t in times[:256]]
        return all(math.isfinite(v) and v >= 0 for v in values) and all(
            b > a for a, b in zip(values, values[1:])
        )
    except (TypeError, ValueError):
        return False


def propose_alignment(song_beats, beat_beats, song_bpm, beat_bpm, max_stretch_percent=8.0):
    """Return beat-file seek offset and safe tempo proposal; no audio is modified here."""
    if not _valid_bpm(song_bpm) or not _valid_bpm(beat_bpm):
        return AlignmentProposal(song_bpm, beat_bpm, None, None, None, 0.0,
                                 "manual_review", "Missing or out-of-range BPM.")
    if not _valid_grid(song_beats) or not _valid_grid(beat_beats):
        return AlignmentProposal(float(song_bpm), float(beat_bpm), None, None, None, 0.0,
                                 "manual_review", "At least four strictly increasing beat timestamps are required.")

    song_bpm, beat_bpm = float(song_bpm), float(beat_bpm)
    candidates = []
    for target in (song_bpm / 2.0, song_bpm, song_bpm * 2.0):
        for source in (beat_bpm / 2.0, beat_bpm, beat_bpm * 2.0):
            if 40.0 <= target <= 240.0 and 40.0 <= source <= 240.0:
                stretch_cost = abs((target / source - 1.0) * 100.0)
                interpretation_cost = (
                    abs(target - song_bpm) / song_bpm
                    + abs(source - beat_bpm) / beat_bpm
                )
                candidates.append((stretch_cost, interpretation_cost, target, source))
    if not candidates:
        return AlignmentProposal(song_bpm, beat_bpm, None, None, None, 0.0,
                                 "manual_review", "No supported tempo interpretation.")
    _, _, target, source = min(candidates, key=lambda item: (item[0], item[1]))
    stretch = (target / source - 1.0) * 100.0
    if abs(stretch) > max_stretch_percent:
        return AlignmentProposal(song_bpm, beat_bpm, round(target, 3), None,
                                 round(stretch, 3), 0.0, "stretch_warning",
                                 "Required tempo change exceeds configured safe limit.")

    period = 60.0 / target
    song_phase, song_coherence = _phase_and_coherence(song_beats, period)
    beat_phase, beat_coherence = _phase_and_coherence(beat_beats, period)
    # At song timeline t=0, seek the beat file to the phase-equivalent position.
    offset = (beat_phase - song_phase) % period
    confidence = math.sqrt(song_coherence * beat_coherence)

    # Penalize unstable beat spacing instead of treating every timestamp as a perfect grid.
    def interval_regularity(times):
        intervals = [b - a for a, b in zip(times[:256], times[1:256])]
        if len(intervals) < 3:
            return 0.0
        normalized = [v / period for v in intervals]
        errors = [abs(v - round(v)) for v in normalized]
        # A beat interval should be close to an integer number of grid periods.
        # A short gap (e.g. 0.2 s on a 120 BPM grid) must not pass merely
        # because its phase happens to wrap near zero.
        inlier_ratio = sum(error <= 0.18 for error in errors) / len(errors)
        mean_error = sum(errors) / len(errors)
        return max(0.0, min(1.0, inlier_ratio * (1.0 - min(1.0, mean_error))))

    confidence *= math.sqrt(interval_regularity(song_beats) * interval_regularity(beat_beats))
    confidence = round(max(0.0, min(1.0, confidence)), 3)
    status = "candidate" if confidence >= 0.65 else "manual_review"
    explanation = (
        "Circular beat-phase candidate; audition and confirm before live use."
        if status == "candidate"
        else "Beat timestamps do not form a stable common grid; manual alignment is recommended."
    )
    return AlignmentProposal(song_bpm, beat_bpm, round(target, 3), round(offset, 4),
                             round(stretch, 3), confidence, status, explanation)
