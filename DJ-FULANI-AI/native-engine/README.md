# Native audio engine

## Implemented foundation
The Android project now contains a C++20 + Oboe shared-output mixer scaffold and Kotlin JNI wrapper:
- One low-latency output stream for Song (deck 0) and Beat (deck 1).
- Interleaved stereo float PCM input, independent gain, play, stop and global pause.
- The callback avoids file/network I/O, decoding, blocking locks and dynamic allocation.
- A hard sample clamp is only a basic clipping guard, not a mastering limiter.

## PCM contract and limitations
Pass interleaved stereo Float samples (-1..1) at the Oboe output sample rate. Each deck has a fixed capacity of 8,000,000 float samples (about 2 million stereo frames). Load while the deck is stopped and ensure no callback is concurrently reading that deck; safe live deck replacement still needs a quiescent-buffer/streaming design.

This is not yet a complete DJ player. MediaCodec decoding, resampling, long-track streaming/ring buffers, pitch-preserving time-stretch, BPM/phase sync, crossfader, meters, proper limiter, recording and device testing remain outstanding. The native project has not yet been built or tested on a device.

## Real-time rules
Never do network or file I/O, decoding, model inference, blocking locks or dynamic allocation in the audio callback. Future streaming requires a tested lock-free producer/consumer buffer and explicit underrun handling.
