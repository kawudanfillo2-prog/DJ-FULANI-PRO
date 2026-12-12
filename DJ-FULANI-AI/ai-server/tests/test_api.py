from fastapi.testclient import TestClient
from app import main

client = TestClient(main.app)


def test_health():
    response = client.get("/health")
    assert response.status_code == 200
    assert response.json()["status"] == "ready"


def test_song_beat_upload_returns_analysis_without_real_decoder(monkeypatch):
    class FakeAnalysis:
        def to_dict(self):
            return {
                "bpm": 120.0,
                "beat_times_seconds": [i * 0.5 for i in range(8)],
                "kick_candidates_seconds": [],
                "snare_candidates_seconds": [],
            }

    monkeypatch.setattr(main, "analyze_audio", lambda _path: FakeAnalysis())
    response = client.post(
        "/v1/analyze/song-beat",
        files={
            "song": ("song.wav", b"test-audio-song", "audio/wav"),
            "beat": ("beat.wav", b"test-audio-beat", "audio/wav"),
        },
    )
    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "analysis_complete"
    assert body["song"]["bpm"] == 120.0
    assert body["alignment_proposal"]["status"] == "candidate"
    assert "no playback" in body["note"]


def test_empty_upload_is_rejected():
    response = client.post(
        "/v1/analyze/track",
        files={"file": ("empty.wav", b"", "audio/wav")},
    )
    assert response.status_code == 400


def test_upload_size_limit_is_enforced_in_chunks(monkeypatch):
    monkeypatch.setattr(main, "MAX_UPLOAD_BYTES", 8)
    response = client.post(
        "/v1/analyze/track",
        files={"file": ("large.wav", b"0123456789", "audio/wav")},
    )
    assert response.status_code == 413


def test_exact_upload_limit_is_accepted_by_storage(monkeypatch, tmp_path):
    monkeypatch.setattr(main, "MAX_UPLOAD_BYTES", 8)
    monkeypatch.setattr(main, "analyze_audio", lambda _path: type(
        "Result", (), {"to_dict": lambda self: {"bpm": 120.0}})())
    response = client.post(
        "/v1/analyze/track",
        files={"file": ("limit.wav", b"12345678", "audio/wav")},
    )
    assert response.status_code == 200

def test_rejected_oversize_upload_removes_partial_temp_file(monkeypatch, tmp_path):
    created_paths = []
    real_named_temporary_file = main.NamedTemporaryFile

    def tracked_temp_file(*args, **kwargs):
        kwargs["dir"] = tmp_path
        handle = real_named_temporary_file(*args, **kwargs)
        created_paths.append(handle.name)
        return handle

    monkeypatch.setattr(main, "MAX_UPLOAD_BYTES", 8)
    monkeypatch.setattr(main, "NamedTemporaryFile", tracked_temp_file)
    response = client.post(
        "/v1/analyze/track",
        files={"file": ("large.wav", b"0123456789", "audio/wav")},
    )

    assert response.status_code == 413
    assert len(created_paths) == 1
    assert not __import__("pathlib").Path(created_paths[0]).exists()



def test_analysis_requires_configured_bearer_key(monkeypatch):
    monkeypatch.setenv("DJ_FULANI_API_KEY", "test-secret-key")
    no_key = client.post("/v1/analyze/track", files={"file": ("track.wav", b"abc", "audio/wav")})
    bad_key = client.post("/v1/analyze/track", headers={"Authorization": "Bearer wrong"},
                          files={"file": ("track.wav", b"abc", "audio/wav")})
    assert no_key.status_code == 401
    assert bad_key.status_code == 401


def test_analysis_accepts_valid_bearer_key(monkeypatch):
    monkeypatch.setenv("DJ_FULANI_API_KEY", "test-secret-key")
    class FakeAnalysis:
        def to_dict(self):
            return {"bpm": 120.0, "beat_times_seconds": [0.0, .5, 1.0, 1.5]}
    monkeypatch.setattr(main, "analyze_audio", lambda _path: FakeAnalysis())
    response = client.post("/v1/analyze/track", headers={"Authorization": "Bearer test-secret-key"},
                           files={"file": ("track.wav", b"audio-data", "audio/wav")})
    assert response.status_code == 200
