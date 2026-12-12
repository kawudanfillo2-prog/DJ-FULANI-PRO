from app.audio_analysis import build_tempo_hypotheses


def test_tempo_hypotheses_include_half_and_double_time():
    hypotheses = build_tempo_hypotheses(120.0, 0.9)
    assert [item["bpm"] for item in hypotheses] == [120.0, 60.0, 240.0]
    assert [item["interpretation"] for item in hypotheses] == [
        "detector", "half_time", "double_time"
    ]
    assert hypotheses[0]["confidence"] == 0.9
    assert hypotheses[1]["confidence"] < hypotheses[0]["confidence"]


def test_tempo_hypotheses_respect_supported_range_and_deduplicate():
    assert build_tempo_hypotheses(40.0, 0.8) == [
        {"bpm": 40.0, "interpretation": "detector", "confidence": 0.8},
        {"bpm": 80.0, "interpretation": "double_time", "confidence": 0.68},
    ]
    assert build_tempo_hypotheses(None, 0.8) == []
    assert build_tempo_hypotheses(300.0, 0.8) == []
