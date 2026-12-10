from pathlib import Path
from tempfile import NamedTemporaryFile
from fastapi import FastAPI, File, HTTPException, UploadFile
from .audio_analysis import analyze_audio
from .alignment import propose_alignment

app = FastAPI(title="DJ FULANI AI Analysis API", version="0.3.0")
MAX_UPLOAD_BYTES = 80 * 1024 * 1024

@app.get("/health")
def health():
    return {"status": "ready", "message": "Baseline analysis API is available."}

async def save_upload(upload: UploadFile) -> Path:
    suffix = Path(upload.filename or "track.audio").suffix or ".audio"
    data = await upload.read(MAX_UPLOAD_BYTES + 1)
    if len(data) > MAX_UPLOAD_BYTES:
        raise HTTPException(status_code=413, detail="File exceeds 80 MB limit.")
    if not data:
        raise HTTPException(status_code=400, detail="Empty audio upload.")
    with NamedTemporaryFile(delete=False, suffix=suffix) as temp:
        temp.write(data)
        return Path(temp.name)

@app.post("/v1/analyze/track")
async def analyze_track(file: UploadFile = File(...)):
    path = await save_upload(file)
    try:
        return {"status": "success", "analysis": analyze_audio(path).to_dict()}
    except Exception as exc:
        raise HTTPException(status_code=422, detail=f"Audio analysis failed: {exc}")
    finally:
        path.unlink(missing_ok=True)

@app.post("/v1/analyze/song-beat")
async def analyze_song_beat(song: UploadFile = File(...), beat: UploadFile = File(...)):
    song_path, beat_path = None, None
    try:
        song_path = await save_upload(song)
        beat_path = await save_upload(beat)
        song_result = analyze_audio(song_path).to_dict()
        beat_result = analyze_audio(beat_path).to_dict()
        proposal = propose_alignment(
            song_result["beat_times_seconds"],
            beat_result["beat_times_seconds"],
            song_result["bpm"],
            beat_result["bpm"],
        )
        return {
            "status": "analysis_complete",
            "song": song_result,
            "beat": beat_result,
            "alignment_proposal": proposal.to_dict(),
            "note": "Proposal only: no playback, time-stretching, phase-lock or mixing is performed."
        }
    except HTTPException:
        raise
    except Exception as exc:
        raise HTTPException(status_code=422, detail=f"Song/beat analysis failed: {exc}")
    finally:
        if song_path:
            song_path.unlink(missing_ok=True)
        if beat_path:
            beat_path.unlink(missing_ok=True)
