# DJ FULANI AI Android app

Open this directory as an independent Gradle project in Android Studio.

## Current functionality
- Song and beat selection through Android's document picker.
- HTTPS multipart upload to `POST /v1/analyze/song-beat`.
- Displays the JSON analysis/alignment proposal returned by the FastAPI service.
- Upload work runs on an IO coroutine, not the UI thread.

## Configure
Enter the deployed HTTPS API base URL in the app, without a trailing slash. For local-device testing, deploy the API to a reachable HTTPS endpoint; `localhost` on the phone refers to the phone itself. Cleartext HTTP is disabled.

## Not implemented yet
No audio playback, dual-deck mixer, waveform rendering, native Oboe engine, real-time time-stretch or phase-lock. Those are the next development stages.
