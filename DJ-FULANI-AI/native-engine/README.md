# Native audio engine

## Implemented foundation
The Android project contains a C++20 + Oboe shared-output mixer and Kotlin JNI wrapper:
- One low-latency output stream for Song (deck 0) and Beat (deck 1).
- Interleaved stereo float PCM input, independent gain, play, stop, global pause, and an equal-power crossfader.
- The audio callback avoids file/network I/O, decoding, blocking locks and dynamic allocation.
- A hard sample clamp is a basic clipping guard, not a mastering limiter.

## Local decoding preview
`AudioFileDecoder` uses Android MediaExtractor + MediaCodec to decode a selected audio track off the UI/audio callback thread, converts mono/stereo output to stereo float PCM, and linearly resamples to the Oboe output sample rate. The UI exposes LOAD + PLAY and STOP for each deck.

**Important limit:** this is a short preview path, not full-track streaming. It currently caps decoded input at 2.4 million frames and output at 1.8 million frames (roughly 40 seconds at 44.1 kHz). Oversized tracks are rejected with a message. The native deck buffer is sized for this preview. Avoid replacing a deck's PCM while that same deck is playing.

## Not implemented yet
Full-song streaming/ring buffers, safe live buffer swapping, higher-quality sample-rate conversion, pitch-preserving time-stretch, BPM/phase sync, meters, proper limiter, recording and physical-device validation remain outstanding. The native app has not yet been confirmed to build or run on a device.

## Real-time rules
Never do network or file I/O, decoding, model inference, blocking locks or dynamic allocation in the audio callback. Full-track playback requires a tested producer/consumer streaming buffer and explicit underrun handling.
