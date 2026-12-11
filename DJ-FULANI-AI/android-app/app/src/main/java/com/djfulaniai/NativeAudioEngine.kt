package com.djfulaniai

/**
 * Low-latency two-deck PCM mixer. PCM must be interleaved stereo Float samples
 * (-1..1) at the output stream sample rate. Decoding/resampling is not included yet.
 */
class NativeAudioEngine : AutoCloseable {
    companion object {
        init { System.loadLibrary("dj_fulani_audio") }
        const val SONG_DECK = 0
        const val BEAT_DECK = 1
    }

    private var created = nativeCreate()

    fun isReady(): Boolean = created
    fun startOutput(): Boolean = created && nativeStart()
    fun loadPcm(deck: Int, interleavedStereo: FloatArray): Boolean =
        created && (deck == SONG_DECK || deck == BEAT_DECK) &&
            interleavedStereo.isNotEmpty() && interleavedStereo.size % 2 == 0 &&
            nativeLoadDeck(deck, interleavedStereo)
    fun play(deck: Int) { if (created) nativePlayDeck(deck) }
    fun stop(deck: Int) { if (created) nativeStopDeck(deck) }
    fun setGain(deck: Int, gain: Float) {
        if (created && gain.isFinite()) nativeSetGain(deck, gain.coerceIn(0f, 1.5f))
    }
    /** 0.0 = song only, 0.5 = both decks, 1.0 = beat only. */
    fun setCrossfader(value: Float) {
        if (created && value.isFinite()) nativeSetCrossfader(value.coerceIn(0f, 1f))
    }
    fun outputSampleRate(): Int = if (created) nativeSampleRate() else 0
    fun pauseAll() { if (created) nativePause() }

    override fun close() {
        if (created) {
            nativeDestroy()
            created = false
        }
    }

    private external fun nativeCreate(): Boolean
    private external fun nativeDestroy()
    private external fun nativeStart(): Boolean
    private external fun nativePause()
    private external fun nativeLoadDeck(deck: Int, pcm: FloatArray): Boolean
    private external fun nativePlayDeck(deck: Int)
    private external fun nativeStopDeck(deck: Int)
    private external fun nativeSetGain(deck: Int, gain: Float)
    private external fun nativeSetCrossfader(value: Float)
    private external fun nativeSampleRate(): Int
}
