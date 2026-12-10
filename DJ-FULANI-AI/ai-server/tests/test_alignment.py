from app.alignment import propose_alignment

def grid(period, count=16, offset=0.0):
    return [round(offset + i * period, 4) for i in range(count)]

def test_phase_offset_candidate():
    result = propose_alignment(grid(0.5), grid(0.5, offset=0.125), 120, 120)
    assert result.beat_playback_offset_seconds == 0.125
    assert result.status == "candidate"

def test_rejects_excessive_stretch():
    result = propose_alignment(grid(0.5), grid(0.7), 120, 85)
    assert result.status == "stretch_warning"

def test_requires_enough_beats():
    result = propose_alignment([0, .5, 1], [0, .5, 1], 120, 120)
    assert result.status == "manual_review"
