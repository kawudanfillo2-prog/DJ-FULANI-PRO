# AI analysis service

## Run locally
```bash
python -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
uvicorn app.main:app --reload
```
Open `/docs` for interactive API documentation.

## Endpoints
- `GET /health`
- `POST /v1/analyze/track` with multipart field `file`
- `POST /v1/analyze/song-beat` with multipart fields `song` and `beat`

The current baseline uses librosa for tempo and beat tracking. Kick/snare outputs are spectral heuristic candidates, not a trained neural classifier. Downbeat candidates are provisional. The pair endpoint calculates only a preliminary tempo ratio: it does not phase-align, time-stretch or mix tracks.

Before public deployment add authentication, private object storage, explicit consent, retention/deletion controls, rate limits, upload validation and secure GPU job workers.
