from pathlib import Path
from tempfile import NamedTemporaryFile
import hmac
import os
from fastapi import Depends, FastAPI, File, Header, HTTPException, UploadFile
from .audio_analysis import analyze_audio
from .alignment import propose_alignment

app = FastAPI(title="DJ FULANI AI Analysis API", version="0.3.1")
MAX_UPLOAD_BYTES = 80 * 1024 * 1024
UPLOAD_CHUNK_BYTES = 1024 * 1024


@app.get("/health")
def health():
    return {"status": "ready", "message": "Baseline analysis API is available.", "api_key_required": bool(os.getenv("DJ_FULANI_API_KEY"))}


def require_api_key(authorization: str | None = Header(default=None)):
    """Require a deployment-provided bearer key; unset means local development mode."""
    expected = os.getenv("DJ_FULANI_API_KEY", "")
    if not expected:
        return
    scheme, _, token = (authorization or "").partition(" ")
    if scheme.lower() != "bearer" or not token or not hmac.compare_digest(token, expected):
        raise HTTPException(status_code=401, detail="A valid Bearer API key is required.", headers={"WWW-Authenticate": "Bearer"})


async def save_upload(upload: UploadFile) -> Path:
    """Stream an upload to disk with a strict size cap; never buffer the whole track in RAM."""
    suffix = Path(upload.filename or "track.audio").suffix or ".audio"
    temp_path = None
    total = 0
    try:
        with NamedTemporaryFile(delete=False, suffix=suffix) as temp:
            temp_path = Path(temp.name)
            while True:
                chunk = await upload.read(UPLOAD_CHUNK_BYTES)
                if not chunk:
                    break
                total += len(chunk)
                if total > MAX_UPLOAD_BYTES:
                    raise HTTPException(status_code=413, detail="File exceeds 80 MB limit.")
                temp.write(chunk)
        if total == 0:
            raise HTTPException(status_code=400, detail="Empty audio upload.")
        return temp_path
    except Exception:
        if temp_path is not None:
            temp_path.unlink(missing_ok=True)
        raise
    finally:
        await upload.close()


@app.post("/v1/analyze/track")
async def analyze_track(file: UploadFile = File(...), _auth: None = Depends(require_api_key)):
    path = await save_upload(file)
    try:
        return {"status": "success", "analysis": analyze_audio(path).to_dict()}
    except Exception as exc:
        raise HTTPException(status_code=422, detail=f"Audio analysis failed: {exc}")
    finally:
        path.unlink(missing_ok=True)


@app.post("/v1/analyze/song-beat")
async def analyze_song_beat(song: UploadFile = File(...), beat: UploadFile = File(...),
                            _auth: None = Depends(require_api_key)):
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
