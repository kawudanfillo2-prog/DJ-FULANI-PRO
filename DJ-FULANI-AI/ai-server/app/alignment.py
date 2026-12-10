"""Conservative beat-grid alignment proposal; never claims to mix audio."""
from dataclasses import asdict, dataclass
from statistics import median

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
    return value is not None and 40.0 <= float(value) <= 240.0

def propose_alignment(song_beats, beat_beats, song_bpm, beat_bpm, max_stretch_percent=8.0):
    """Return how to start the beat relative to song time zero.

    Offset is the time in the beat file to place at song time zero. Beat grids
    are the primary evidence. The first stable beat interval is used; no DSP
    time-stretching or playback is performed here.
    """
    if not _valid_bpm(song_bpm) or not _valid_bpm(beat_bpm):
        return AlignmentProposal(song_bpm, beat_bpm, None, None, None, 0.0,
                                 "manual_review", "Missing or out-of-range BPM.")
    if len(song_beats) < 4 or len(beat_beats) < 4:
        return AlignmentProposal(song_bpm, beat_bpm, None, None, None, 0.0,
                                 "manual_review", "At least four detected beats per track are required.")

    # Test half/double-time interpretations, then choose the smallest safe
    # tempo change. This is a proposal, not a learned musical meter detector.
    candidates = []
    for s in (float(song_bpm) / 2, float(song_bpm), float(song_bpm) * 2):
        for b in (float(beat_bpm) / 2, float(beat_bpm), float(beat_bpm) * 2):
            if 40 <= s <= 240 and 40 <= b <= 240:
                change = abs((s / b - 1.0) * 100.0)
                candidates.append((change, s, b))
    change, target, source = min(candidates, key=lambda x: x[0])
    stretch = (target / source - 1.0) * 100.0
    if abs(stretch) > max_stretch_percent:
        return AlignmentProposal(float(song_bpm), float(beat_bpm), target, None,
                                 round(stretch, 3), 0.0, "stretch_warning",
                                 "Required tempo change exceeds configured safe limit.")

    song_period = 60.0 / target
    beat_period = 60.0 / source
    # Evaluate phase candidates from the beat track's detected grid. For each
    # phase, count how many song beats have a nearby beat-file equivalent.
    phases = [float(t) % beat_period for t in beat_beats[:64]]
    best_phase, best_score = None, -1.0
    tolerance = min(0.09, song_period * 0.12)
    song_grid = song_beats[:128]
    for phase in phases:
        errors = []
        for t in song_grid:
            position = (float(t) - phase) / beat_period
            nearest = round(position)
            errors.append(abs((float(t) - (phase + nearest * beat_period))))
        score = sum(e <= tolerance for e in errors) / max(1, len(errors))
        if score > best_score:
            best_phase, best_score = phase, score
    confidence = max(0.0, min(1.0, best_score))
    status = "candidate" if confidence >= 0.65 else "manual_review"
    explanation = ("Beat-grid phase candidate; confirm by listening before live use."
                   if status == "candidate" else
                   "Beat-grid phase agreement is weak; manual alignment is recommended.")
    return AlignmentProposal(float(song_bpm), float(beat_bpm), round(target, 3),
                             round(best_phase or 0.0, 4), round(stretch, 3),
                             round(confidence, 3), status, explanation)
