# DJ FULANI PRO

Professional four-deck Android DJ workstation — active development.

## Milestone 3 — Four-deck media and performance controls

This milestone replaces the first MediaPlayer-based four-deck screen with AndroidX Media3 ExoPlayer.

### Implemented in this milestone
- Four independent Media3 players (Deck A–D)
- Load local audio or video from the Android document picker
- Video preview surface on each deck when a video file is loaded
- Play, pause, stop, seek and per-deck volume
- Master gain and equal-power crossfader
- Automatic BPM estimation from decoded PCM audio (AUTO BPM), plus manual BPM correction
- Decoded audio-envelope waveform preview with playback-position line
- Portrait mobile console layout with vinyl turntable visuals
- Selectable tempo master
- BPM ratio sync with approximate beat-phase alignment using user-set beat markers
- Set beat-zero marker, cue return and four hot-cue positions per deck
- Four-beat loop based on the entered BPM
- Pitch/tempo adjustment
- Per-deck Android Equalizer controls (LOW / MID / HIGH), where supported by the device
- Per-deck Preset Reverb and Bass Boost toggles, where supported by the device
- Eight performance sampler pads with audio sample loading

## Known limitations — not yet a complete professional DJ engine
- AUTO BPM estimates tempo from a decoded audio preview and estimates an initial beat anchor. It is not yet a commercial-grade phrase-aware beat-grid/downbeat detector; verify and adjust the beat marker on complex, live, half-time or syncopated tracks.
- Beat sync applies the master-to-target BPM ratio without double-applying the target pitch setting, and aligns the target's current beat phase while preserving its current musical section. It still uses independent Media3 player clocks and user-set beat markers, so it is not sample-accurate sync.
- Audio decks decode to PCM off the real-time thread and feed one shared Oboe output callback. SoundTouch 2.4.1 time-stretch is applied per deck so tempo matching can preserve musical pitch. The streams share one device output clock; hardware/device timing and beat-grid accuracy still require physical-device testing.
- Master recording tracks audio frames dropped when its in-memory ring buffer is full. The app reports an estimated lost-audio duration after recording; this is a diagnostic warning, not audio recovery.
- The waveform currently shows a decoded amplitude overview, not a continuously scrolling, multicolor, beat-quantized waveform display.
- Master-output WAV recording and a separate Video DJ playback screen are included. Jog-wheel touch scratching, more advanced echo/delay/flanger/filter DSP, sampler slicing, headphone cue routing, advanced library management and the full multi-screen djay-style layout remain future milestones. On-device vocal/instrument stem separation is implemented as an optional Demucs screen (see below).
- Four simultaneous video decoders may exceed a phone's hardware decoder limits. Audio-only decks are recommended for performance on mid-range phones.

## VirtualDJ-style main console

The launcher screen is a full-screen landscape, two-deck mixing console inspired by the supplied reference layout. It replaces the old tabbed workspace on the home screen.

- Deck A uses a blue accent and Deck B uses a red accent. Each has its track title, elapsed-time display, BPM/manual tempo control, load button, coloured waveform, seek bar, jog wheel, pitch fader, Sync, Play/Pause, Cue and Loop controls.
- The center mixer contains deck selection, rotary LOW/MID/HIGH EQ controls, per-channel volume faders, a level meter, master volume and crossfader.
- The bottom toolbar connects Hot Cues, Sampler, Effects, Tools, More Controls, Browser, Record, Settings and Exit to the existing app functions.
- The top toolbar provides access to track loading, settings and stem separation. Video DJ remains available from Tools.
- The deck playback, BPM analysis, beat alignment, cue, loop, native audio mixer, sampler and recording logic remain in the application; the new screen reorganizes their entry points rather than replacing the audio engine.

## Custom DJ workspace

- The default screen is a customizable workspace with dual waveform, Deck A, Deck B, sampler, hot cues and media tools panels.
- Long-press a panel title and drag it over another panel to change the order. The panel menu also supports moving panels up/down or hiding them.
- The Layout dialog lets the user show or hide workspace panels; the order and visibility are saved on the device.
- The deck surface keeps essential transport controls visible. Pitch, EQ, effects, hot cues and loop controls are grouped under **More Controls** to reduce screen clutter.
- Quick deck controls and the master/crossfader/record dock remain available while browsing workspace panels.

## Stem separation
- Demucs v4.1.0 htdemucs_6s is an optional on-device six-stem engine. Its approximately 55 MB model is downloaded only when requested; it is not bundled inside the APK.
- Outputs: drums, bass, other, vocals, guitar, piano and a combined Instrumental WAV without vocals. Files are copied to Music / DJ FULANI PRO / Separated.
- Requires arm64-v8a and Android 10 / API 29 or newer. The app defaults to one segment worker and CPU inference for broader Android GPU compatibility. It reserves one CPU core for the system where possible; the engine parallelizes inference maths over the remaining cores. Processing is memory-intensive and speed depends on the phone. Vulkan GPU inference remains available in the native engine but is not enabled by default because GPU support varies by device.

## Tempo processing and licensing
- SoundTouch 2.4.1 is used for independent tempo adjustment while preserving pitch. SoundTouch is licensed under LGPL-2.1; see `THIRD_PARTY_NOTICES.md` and the upstream source.

## Technology
- Kotlin Android application
- AndroidX Media3 ExoPlayer 1.11.1 for local audio/video media playback
- Android audio effects API for basic EQ, preset reverb and bass boost where supported
- C++20 native audio engine using Google Oboe for shared low-latency mixing, deck DSP and master recording

## Build
Open this repository in Android Studio with JDK 17 and Android SDK 36, sync Gradle, and build the `app` module. GitHub Actions also builds a debug APK on each push to `main`; the workflow uploads `DJ-FULANI-PRO-debug` as a downloadable artifact when the build succeeds.

## APK note
APK size is not a quality target. The app should include only codecs, effects and assets it actually uses; adding unused files merely to make the APK 300 MB would make installation and updates slower without improving sound or mixing quality.
