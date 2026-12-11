"""Baseline signal analysis. Drum events are heuristic candidates, not trained AI labels."""
from dataclasses import asdict, dataclass
from pathlib import Path
import numpy as np
import librosa

@dataclass
class TrackAnalysis:
    duration_seconds: float
    sample_rate: int
    bpm: float | None
    bpm_confidence: float
    bpm_hypotheses: list[dict]
    beat_times_seconds: list[float]
    downbeat_candidates_seconds: list[float]
    kick_candidates_seconds: list[float]
    snare_candidates_seconds: list[float]
    method: str = "librosa-spectral-baseline-v1"
    limitations: str = "Kick/snare are heuristic candidates; downbeat phase is provisional."

    def to_dict(self):
        return asdict(self)


def build_tempo_hypotheses(bpm: float | None, confidence: float) -> list[dict]:
    """Return bounded pulse/half-time/double-time candidates without claiming they are equally likely."""
    if bpm is None or not np.isfinite(bpm) or not 40.0 <= bpm <= 240.0:
        return []
    hypotheses = []
    for candidate, label, penalty in (
        (float(bpm), "detector", 1.0),
        (float(bpm) / 2.0, "half_time", 0.85),
        (float(bpm) * 2.0, "double_time", 0.85),
    ):
        if 40.0 <= candidate <= 240.0 and not any(abs(candidate - item["bpm"]) < 0.01 for item in hypotheses):
            hypotheses.append({"bpm": round(candidate, 2), "interpretation": label,
                               "confidence": round(float(np.clip(confidence * penalty, 0.0, 1.0)), 3)})
    return hypotheses

def analyze_audio(path: str | Path, max_duration: float = 180.0) -> TrackAnalysis:
    y, sr = librosa.load(str(path), sr=22050, mono=True, duration=max_duration)
    if len(y) < sr * 3:
        raise ValueError("Audio must be at least 3 seconds long.")
    duration = len(y) / sr
    hop = 512
    onset = librosa.onset.onset_strength(y=y, sr=sr, hop_length=hop)
    tempo, beat_frames = librosa.beat.beat_track(onset_envelope=onset, sr=sr, hop_length=hop)
    bpm = float(np.asarray(tempo).reshape(-1)[0]) if np.size(tempo) else 0.0
    beats = librosa.frames_to_time(beat_frames, sr=sr, hop_length=hop)
    beat_times = [round(float(t), 4) for t in beats if 0 <= t < duration]
    intervals = np.diff(beat_times)
    confidence = 0.0
    if len(intervals) >= 3 and np.mean(intervals) > 0:
        confidence = float(np.clip(1.0 - np.std(intervals) / np.mean(intervals), 0.0, 1.0))

    spectrum = np.abs(librosa.stft(y, n_fft=2048, hop_length=hop))
    frequencies = librosa.fft_frequencies(sr=sr, n_fft=2048)
    low_mask = (frequencies >= 35) & (frequencies <= 150)
    mid_mask = (frequencies >= 150) & (frequencies <= 2500)
    high_mask = (frequencies >= 2500) & (frequencies <= 9000)
    low = spectrum[low_mask].mean(axis=0)
    mid_high = np.concatenate([spectrum[mid_mask], spectrum[high_mask]], axis=0).mean(axis=0)
    flux = np.maximum(0.0, np.diff(onset, prepend=onset[:1]))
    times = librosa.frames_to_time(np.arange(spectrum.shape[1]), sr=sr, hop_length=hop)

    def peaks(score, quantile):
        if score.size == 0 or float(np.max(score)) <= 0:
            return []
        threshold = float(np.quantile(score, quantile))
        indices = np.where((score >= threshold) & (score >= np.roll(score, 1)) & (score >= np.roll(score, -1)))[0]
        chosen, last = [], -1.0
        for index in indices:
            current = float(times[index])
            if current - last >= 0.18:
                chosen.append(round(current, 4))
                last = current
        return chosen

    bpm_value = round(bpm, 2) if 40 <= bpm <= 240 else None
    hypotheses = build_tempo_hypotheses(bpm_value, confidence)
    return TrackAnalysis(
        duration_seconds=round(duration, 3),
        sample_rate=sr,
        bpm=bpm_value,
        bpm_confidence=round(confidence, 3),
        bpm_hypotheses=hypotheses,
        beat_times_seconds=beat_times,
        downbeat_candidates_seconds=beat_times[::4],
        kick_candidates_seconds=peaks(low * (1.0 + flux), 0.88),
        snare_candidates_seconds=peaks(mid_high * (1.0 + flux), 0.90),
    )
