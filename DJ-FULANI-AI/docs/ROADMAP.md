# Roadmap

- [x] Isolated project scaffold and architecture notes.
- [x] Baseline cloud audio-analysis API (BPM and beat-grid candidates).
- [x] Conservative beat-grid alignment proposal and stretch guard.
- [x] Android Song/Beat pickers and HTTPS upload to cloud analysis API.
- [x] Python unit tests and GitHub Actions test workflow.
- [x] Initial C++20/Oboe dual-deck PCM mixer scaffold and Kotlin JNI wrapper.
- [ ] Run CI successfully and add Android Gradle/NDK build validation.
- [ ] Add API authentication, cloud job queue, private storage and retention/deletion controls.
- [ ] Integrate validated beat/downbeat model after license review.
- [ ] Train/evaluate kick/snare classifier on labeled audio.
- [ ] Add MediaCodec decoding, resampling and bounded PCM streaming with safe deck-buffer replacement.
- [ ] Implement pitch-preserving time stretch and BPM/phase synchronization.
- [ ] Add shared-clock phase lock and smooth drift correction.
- [ ] Add crossfader, meters, limiter, vocal separation and replacement mix.
- [ ] Add effects, recording, mixtape studio and mastering.
- [ ] Run physical-device latency, thermal and long-duration tests.
