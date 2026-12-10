"""Conservative beat-grid alignment proposal; never claims to mix audio."""
from dataclasses import asdict, dataclass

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
    """Propose the beat-file position to play at song timeline time zero."""
    if not _valid_bpm(song_bpm) or not _valid_bpm(beat_bpm):
        return AlignmentProposal(song_bpm, beat_bpm, None, None, None, 0.0,
                                 "manual_review", "Missing or out-of-range BPM.")
    if len(song_beats) < 4 or len(beat_beats) < 4:
        return AlignmentProposal(float(song_bpm), float(beat_bpm), None, None, None, 0.0,
                                 "manual_review", "At least four detected beats per track are required.")

    candidates = []
    for target in (float(song_bpm) / 2, float(song_bpm), float(song_bpm) * 2):
        for source in (float(beat_bpm) / 2, float(beat_bpm), float(beat_bpm) * 2):
            if 40 <= target <= 240 and 40 <= source <= 240:
                stretch_cost = abs((target / source - 1.0) * 100.0)
                # On equal stretch costs, prefer the detector's original BPM
                # interpretation rather than arbitrarily selecting half/double time.
                interpretation_cost = (
                    abs(target - float(song_bpm)) / float(song_bpm)
                    + abs(source - float(beat_bpm)) / float(beat_bpm)
                )
                candidates.append((stretch_cost, interpretation_cost, target, source))
    _, _, target, source = min(candidates, key=lambda item: (item[0], item[1]))
    stretch = (target / source - 1.0) * 100.0
    if abs(stretch) > max_stretch_percent:
        return AlignmentProposal(float(song_bpm), float(beat_bpm), round(target, 3), None,
                                 round(stretch, 3), 0.0, "stretch_warning",
                                 "Required tempo change exceeds configured safe limit.")

    period = 60.0 / target
    tolerance = min(0.09, period * 0.12)
    # Offset is a beat-file timestamp: at song time zero, start reading the
    # beat file at this position. Align the first beat phases modulo one beat.
    song_phase = float(song_beats[0]) % period
    beat_phase = float(beat_beats[0]) % period
    offset = (beat_phase - song_phase) % period
    errors = []
    for song_time in song_beats[:128]:
        expected_beat_file_time = (float(song_time) + offset) % period
        nearest_grid_phase_error = abs(expected_beat_file_time - beat_phase)
        errors.append(min(nearest_grid_phase_error, period - nearest_grid_phase_error))
    confidence = sum(error <= tolerance for error in errors) / max(1, len(errors))
    status = "candidate" if confidence >= 0.65 else "manual_review"
    explanation = ("Beat-grid phase candidate; confirm by listening before live use."
                   if status == "candidate" else
                   "Beat-grid phase agreement is weak; manual alignment is recommended.")
    return AlignmentProposal(float(song_bpm), float(beat_bpm), round(target, 3),
                             round(offset, 4), round(stretch, 3), round(confidence, 3),
                             status, explanation)
