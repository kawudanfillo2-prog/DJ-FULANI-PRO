# DJ FULANI AI Android app

Open this directory as an independent Gradle project in Android Studio.

## Current functionality

- Song and beat selection through Android's Storage Access Framework document picker.
- Local audio preview decoding with Android MediaExtractor/MediaCodec.
- Two-deck Oboe output mixer with per-deck play/stop and gain controls.
- Equal-power crossfader: the centre position uses approximately -3 dB per deck to avoid the loudness dip of a linear crossfade.
- HTTPS multipart upload to `POST /v1/analyze/song-beat`.
- Displays the JSON analysis/alignment proposal returned by the FastAPI service.

## Current audio limitations

- The decoder is still a bounded in-memory preview path (about 40 seconds per deck), not full-track streaming.
- Each deck's PCM is held in a fixed native buffer; do not treat this as production-scale long-track playback.
- The server's kick/snare outputs are heuristic candidates, not trained source-separation or drum-classification AI.
- The server returns an alignment proposal; real-time tempo-preserving time-stretch and continuous phase-lock are not yet implemented.
- Native mixer concurrency and long-duration device testing are still required before production release.

## Configure

Enter the deployed HTTPS API base URL in the app, without a trailing slash. For local-device testing, deploy the API to a reachable HTTPS endpoint; `localhost` on the phone refers to the phone itself. Cleartext HTTP is disabled.

## Build and test

Open this directory as a Gradle project in Android Studio, use the configured Android SDK/NDK/CMake versions, and run the app on a physical Android device. Verify both deck loads, simultaneous playback, stop/reload, crossfader endpoints and centre, audio-route changes, and longer files. A successful CI build alone does not establish reliable playback on every device.
