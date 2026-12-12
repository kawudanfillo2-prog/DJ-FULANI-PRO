# DJ FULANI AI — completion workstreams

This plan groups the remaining product work into seven deliverables. Work should proceed across the workstreams without treating a documentation update or a successful CI build as product completion. Keep the feature branch isolated from `main` until device validation and review pass.

## 1. Full-track playback
- Replace the 40-second preview decoder with incremental MediaExtractor/MediaCodec decoding.
- Preserve playback position and decoder state across codec output buffers and format changes.
- Support long tracks without allocating a full-track PCM array.
- Acceptance: a 10-minute track plays from beginning to end on a physical Android device without truncation, OOM, or audible gaps.

## 2. Bounded, thread-safe streaming buffers
- Add one bounded single-producer/single-consumer PCM ring buffer per deck.
- The decoder/producer writes chunks off the audio callback thread; Oboe consumes without locks, allocation, file I/O, or network I/O.
- Define start pre-buffering, underrun behavior, end-of-stream, cancellation, seek/stop, and safe deck replacement.
- Acceptance: stress test concurrent decode/play/stop/reload; no data races, stale audio, callback blocking, or unbounded memory growth.

## 3. BPM and drum-event analysis
- Return multiple tempo hypotheses (including half/double time), confidence, beat/downbeat candidates, and model/version metadata.
- Keep heuristic kick/snare candidates explicitly labelled as heuristics until a licensed, labelled model is evaluated.
- Add labelled evaluation data and report precision/recall and BPM error before enabling model-driven decisions.
- Acceptance: benchmark across varied genres, live drums, vocals, sparse intros, tempo changes, and low-quality audio; low-confidence results request manual confirmation.

## 4. Automatic song/beat synchronization
- Combine tempo hypotheses, beat-grid phase, downbeat evidence, and (when validated) kick/snare event agreement.
- Return a proposed target tempo and seek offset with confidence and safety warnings.
- Apply sync on-device using the common Oboe output clock; cloud/network work must stay off the real-time callback.
- Acceptance: measured alignment error and drift tests over 10/30/60 minutes; do not force sync when confidence is low.

## 5. Pitch-preserving time-stretch
- Integrate a maintained, license-compatible time-stretch implementation.
- Keep pitch stable while changing tempo; define supported stretch range and graceful fallback outside it.
- Test transients, vocals, stereo image, latency, CPU, battery and thermal load on representative devices.
- Acceptance: blind listening plus objective latency/artifact tests at the supported stretch limits.

## 6. Mixer, EQ, effects and limiter
- Add per-deck 3-band EQ, filter, gain staging, meters, master limiter and a small initial set of useful effects.
- Smooth parameter changes to avoid clicks; prevent clipping through the full signal chain.
- Keep all processing real-time safe and expose clear UI controls with accessible labels.
- Acceptance: automated DSP tests for frequency response, gain, clipping and parameter ramps, followed by device listening tests.

## 7. Recording, mixtape export and mastering
- Record the post-mixer output to a bounded background writer; never encode or write files on the Oboe callback.
- Support pause/resume, recoverable finalization, track markers and export to a documented format/quality.
- Add storage permission handling, free-space checks, cancellation and cleanup for interrupted exports.
- Acceptance: record a 60-minute mix, reopen/play the exported file, verify duration and audio integrity, and test low-storage/interruption cases.

## Release gates
- Backend unit/integration tests and Android debug/release builds pass.
- Physical-device tests cover audio focus, Bluetooth/wired routes, sample-rate changes, interruptions, thermal behavior and long playback.
- No secrets are committed; production API uses per-user auth, rate limits, private storage and retention/deletion controls.
- Update the roadmap only when code and its acceptance test are actually complete. A green CI build proves compilation/tests, not audio quality or device behavior.
