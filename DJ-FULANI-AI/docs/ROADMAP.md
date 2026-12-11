# Roadmap

The remaining product work is grouped into seven parallel completion workstreams with measurable acceptance criteria: [Completion plan](COMPLETION_PLAN.md). Do not mark a workstream complete based on documentation or CI alone; require its stated code, tests, and device validation.

- [x] Isolated project scaffold and architecture notes.
- [x] Baseline cloud audio-analysis API (BPM and beat-grid candidates).
- [x] Conservative beat-grid alignment proposal and stretch guard.
- [x] Android Song/Beat pickers and HTTPS upload to cloud analysis API.
- [x] Python unit tests and GitHub Actions test workflow.
- [x] Initial C++20/Oboe dual-deck PCM mixer scaffold and Kotlin JNI wrapper.
- [x] Android MediaExtractor/MediaCodec short-preview decode and per-deck load/play/stop controls.
- [x] Native two-deck equal-power crossfader with continuous gain blending.
- [x] Android Gradle/NDK build validation (verify the latest workflow run before release).
- [x] Improve alignment confidence using circular phase concentration and beat-interval regularity; add regression tests for wraparound, jitter, irregular grids and invalid timestamps.
- [ ] Replace short preview buffers with safe full-track PCM streaming/ring buffers.
- [ ] Add safe deck-buffer swapping and robust resampling.
- [x] Stream cloud uploads to temporary disk files in bounded 1 MiB chunks; enforce the 80 MiB cap without buffering the whole upload in RAM.
- [x] Add optional shared Bearer API-key protection for analysis endpoints and Android client header support.
- [ ] Add per-user authentication, cloud job queue, private storage and retention/deletion controls.
- [ ] Integrate validated beat/downbeat model after license review.
- [ ] Train/evaluate kick/snare classifier on labeled audio.
- [ ] Implement pitch-preserving time stretch and BPM/phase synchronization.
- [ ] Add shared-clock phase lock and smooth drift correction.
- [ ] Add meters, limiter, vocal separation and replacement mix.
- [ ] Add effects, recording, mixtape studio and mastering.
- [ ] Run physical-device latency, thermal and long-duration tests.
