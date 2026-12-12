# DJ FULANI AI deployment guide

## Architecture
- Android app: local audio preview and user interface.
- HTTPS analysis API: receives the selected Song and Beat and returns analysis metadata.
- Audio playback must remain local; never put network requests in the Oboe callback.

## Deploy the analysis API with Docker
From the repository root:

```bash
docker build -t dj-fulani-ai-api -f DJ-FULANI-AI/ai-server/Dockerfile DJ-FULANI-AI/ai-server
docker run --rm -p 8000:8000 dj-fulani-ai-api
```

Check health at `http://localhost:8000/health` and API docs at `http://localhost:8000/docs`.
For Android testing, deploy the container behind a managed HTTPS endpoint and enter that HTTPS base URL in the app. Do not use the phone's `localhost` address to reach a computer-hosted API.

## API-key protection
Set a long random bearer key in the server environment; never commit it or bake it into the APK:

```bash
export DJ_FULANI_API_KEY="replace-with-a-long-random-secret"
docker run --rm -p 8000:8000 -e DJ_FULANI_API_KEY="$DJ_FULANI_API_KEY" dj-fulani-ai-api
```

Enter the same key in the Android app's **AI server API key** field. `/health` stays public and reports whether a key is configured. Both analysis endpoints require `Authorization: Bearer <key>` when configured. If unset, the API is in local-development mode without authentication; do not expose that mode publicly.

## Production requirements before public launch
1. Put the API behind HTTPS and a reverse proxy with request timeouts and upload-size limits.
2. Add user authentication, per-user rate limits, abuse monitoring and quotas before accepting public traffic.
3. Store uploaded audio only as long as needed; document retention and deletion.
4. Use private object storage and asynchronous jobs for large or long tracks instead of holding large uploads in web-worker memory.
5. Add model/version tracking and calibrated confidence before calling kick/snare outputs AI classifications.
6. Set CPU/RAM limits and monitor latency, memory, disk, and failed decodes.
7. Keep API credentials out of source control and APK constants.

## Current feature boundaries
The service performs baseline BPM/beat analysis and returns a conservative alignment proposal. Kick/snare timestamps are spectral heuristics. The Android app's current PCM decoder is a short preview buffer; full-track streaming, a validated real-time sync loop, production authentication and cloud deployment are not included yet.

## Android build
Open `DJ-FULANI-AI/android-app` in Android Studio with JDK 17, Android SDK 35, NDK and CMake 3.22.1. Build the `app` debug variant. CI builds the same variant and uploads the APK artifact when successful.
