# Native audio engine

Planned C++20 + Oboe module. Runtime stages:
1. Decode independent Song and Beat PCM streams.
2. Apply pitch-preserving time stretch outside the real-time callback.
3. Schedule both streams against one output audio clock.
4. Align beat phase using validated analysis metadata.
5. Track drift and apply bounded, smooth corrections.
6. Mix, meter, limit and output audio.

Never perform network I/O, file I/O, model inference, blocking locks or dynamic allocation in the real-time audio callback.
