from app.alignment import propose_alignment


def grid(period, count=16, offset=0.0):
    return [round(offset + i * period, 4) for i in range(count)]


def test_phase_offset_candidate():
    result = propose_alignment(grid(0.5), grid(0.5, offset=0.125), 120, 120)
    assert result.beat_playback_offset_seconds == 0.125
    assert result.status == "candidate"
    assert result.confidence >= 0.65


def test_phase_wraparound():
    result = propose_alignment(grid(0.5, offset=0.48), grid(0.5, offset=0.02), 120, 120)
    assert result.beat_playback_offset_seconds == 0.04
    assert result.status == "candidate"


def test_jittered_grid_remains_candidate():
    # Keep the first timestamp non-negative: analysis timestamps are relative
    # to the beginning of a track and cannot precede time zero.
    song = [0.01 + i * 0.5 + (0.004 if i % 2 else -0.004) for i in range(16)]
    beat = [0.135 + i * 0.5 + (0.003 if i % 3 else -0.003) for i in range(16)]
    result = propose_alignment(song, beat, 120, 120)
    assert result.status == "candidate"
    assert result.beat_playback_offset_seconds is not None


def test_irregular_grid_requires_manual_review():
    irregular = [0.0, 0.5, 1.0, 1.9, 2.1, 3.5, 4.0, 5.4]
    result = propose_alignment(irregular, grid(0.5), 120, 120)
    assert result.status == "manual_review"


def test_rejects_excessive_stretch():
    result = propose_alignment(grid(0.5), grid(0.7), 120, 85)
    assert result.status == "stretch_warning"


def test_requires_enough_beats():
    result = propose_alignment([0, 0.5, 1], [0, 0.5, 1], 120, 120)
    assert result.status == "manual_review"


def test_rejects_non_monotonic_timestamps():
    result = propose_alignment([0, 0.5, 1.0, 0.9], grid(0.5), 120, 120)
    assert result.status == "manual_review"
