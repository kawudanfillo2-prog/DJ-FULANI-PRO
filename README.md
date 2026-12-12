# FULANI DJ MIXER

A landscape Android DJ workstation with a two-deck performance console and a shared low-latency audio engine.

## Milestone 4 — Fulani DJ Mixer console interface

The main screen has been redesigned around the supplied DJ console reference:
- Two visible decks with separate track loading, playback, cue, sync, tempo and loop controls
- Cyan Deck A and magenta Deck B visual identity
- Horizontal dual-deck waveform strip with independent playhead positions
- Central mixer with channel gain, master output, crossfader, tempo-master selection and WAV recording
- Performance tabs for EQ, audio effects, sampler, loops, hot cues, key status, AutoMix status and recording
- Local music picker for loading files to Deck A or Deck B
- Landscape-first layout, with a scrollable screen on smaller displays

Some items in the reference design are intentionally identified as not yet implemented: playlist management, musical-key detection/lock, automatic playlist mixing, advanced filter/flanger effects, touch scratching, headphone cue routing and full crates/library management. The UI does not report these as working features.

## Audio engine and media controls

The current project is based on Kotlin Android code and a C++20 native audio engine.

### Implemented audio features
- Four independent Media3 players in the audio engine (Deck A–D); the current main console presents Deck A and Deck B
- Load local audio or video from the Android document picker
- Video preview surface on video decks
- Play, pause, stop, seek and per-deck volume
- Master gain and equal-power crossfader
- Automatic BPM estimation from decoded PCM audio (AUTO BPM), plus manual BPM correction
- Decoded audio-envelope waveform preview with playback-position line
- Selectable tempo master
- BPM ratio sync with approximate beat-phase alignment using user-set beat markers
- Set beat-zero marker, cue return and four hot-cue positions per deck
- Four-beat loop based on the entered BPM
- Pitch/tempo adjustment
- Per-deck Android Equalizer controls (LOW / MID / HIGH), where supported by the device
- Per-deck Reverb and Bass Boost toggles, where supported by the device
- Eight performance sampler pads with audio sample loading
- Master-output WAV recording and a separate Video DJ playback screen
- Optional on-device vocal/instrument stem separation screen

## Known limitations

- AUTO BPM estimates tempo from a decoded audio preview and estimates an initial beat anchor. It is not yet a commercial-grade phrase-aware beat-grid/downbeat detector; verify and adjust the beat marker on complex, live, half-time or syncopated tracks.
- Beat sync applies the master-to-target BPM ratio and aligns the target's current beat phase using user-set markers. It still uses independent Media3 player clocks, so video playback sync is not sample-accurate.
- Audio decks decode to PCM off the real-time thread and feed one shared Oboe output callback. SoundTouch 2.4.1 time-stretch is applied per deck so tempo matching can preserve musical pitch. Hardware/device timing and beat-grid accuracy still require physical-device testing.
- The top waveform shows an amplitude overview with moving playhead positions; it is not yet a continuously scrolling, beat-quantized waveform.
- Effects depend on the active audio path and device support. Advanced Echo/Delay/Flanger/Filter DSP remains future work.
- Four simultaneous video decoders may exceed a phone's hardware decoder limits. Audio-only decks are recommended for performance on mid-range phones.

## Stem separation

- Demucs v4.1.0 htdemucs_6s is an optional on-device six-stem engine. Its approximately 55 MB model is downloaded only when requested; it is not bundled inside the APK.
- Outputs: drums, bass, other, vocals, guitar, piano and a combined instrumental WAV without vocals.
- Requires arm64-v8a and Android 10 / API 29 or newer. Processing is memory-intensive and performance depends on the phone.

## Tempo processing and licensing

SoundTouch 2.4.1 is used for independent tempo adjustment while preserving pitch. SoundTouch is licensed under LGPL-2.1; see `THIRD_PARTY_NOTICES.md` and the upstream source.

## Technology

- Kotlin Android application
- AndroidX Media3 ExoPlayer 1.11.1 for local audio/video media playback
- Android audio effects API for basic EQ, reverb and bass boost where supported
- C++20 native audio engine using Google Oboe for shared low-latency mixing, deck DSP and master recording

## Build

Open this repository in Android Studio with JDK 17 and Android SDK 36, sync Gradle, and build the `app` module. GitHub Actions builds a debug APK when a pull request targets `main`; the build artifact is named `DJ-FULANI-PRO-debug-apk`.

APK size is not a quality target. The app should include only codecs, effects and assets it actually uses; adding unused files merely to make the APK larger would slow installation and updates without improving sound or mixing quality.
