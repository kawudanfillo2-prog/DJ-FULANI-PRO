# DJ FULANI AI

A separate, isolated online-first Android DJ project focused on intelligent Song + Beat matching. This project lives under its own directory and branch so the existing DJ FULANI PRO app is not overwritten.

## Current status
- Android Compose starter screen with distinct Song and Beat deck colors.
- FastAPI service with audio upload endpoints.
- Baseline BPM/beat tracking using librosa.
- Provisional kick/snare event candidates using spectral heuristics.
- Sync-engine design and validation plan.\n- Circular beat-phase alignment proposal with confidence scoring and regression tests.\n- Dedicated GitHub Actions workflow for backend tests and Android debug APK build.

## Important limitations
This is a development foundation, not a finished DJ product. Kick/snare candidates are not trained classifications; downbeat phase is provisional; tempo ratio is not full beat alignment; there is no production real-time mixer, time-stretch engine, or cloud deployment. The API supports an optional shared bearer key for protected deployments; per-user authentication and a validated release APK remain outstanding.

## Architecture
- Android: Kotlin + Jetpack Compose.
- Cloud analysis: Python + FastAPI + librosa.
- Planned playback: C++20 + Oboe with one audio output clock.
- Planned sync: tempo hypothesis selection, kick/snare corroboration, beat-grid phase alignment, bounded drift correction.

See [roadmap](docs/ROADMAP.md), [sync design](docs/SYNC_ENGINE_DESIGN.md), and [AI server](ai-server/README.md).
