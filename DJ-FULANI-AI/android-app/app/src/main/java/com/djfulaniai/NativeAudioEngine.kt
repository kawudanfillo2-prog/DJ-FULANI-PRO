package com.djfulaniai

/**
 * Low-latency two-deck streaming PCM mixer.
 * Feed interleaved stereo Float chunks from a background decoder. Each deck has
 * a bounded native SPSC ring buffer; never call writePcmChunk from the Oboe callback.
 */
class NativeAudioEngine : AutoCloseable {
    companion object {
        init { System.loadLibrary("dj_fulani_audio") }
        const val SONG_DECK = 0
        const val BEAT_DECK = 1
        const val MAX_RING_FRAMES = 131_072
    }

    private var created = nativeCreate()

    fun isReady(): Boolean = created
    fun startOutput(): Boolean = created && nativeStart()

    /** Clears a deck before a new decoder session begins. */
    fun beginStreaming(deck: Int): Boolean =
        created && validDeck(deck) && nativeBeginDeck(deck)

    /**
     * Enqueues one interleaved stereo PCM chunk.
     * False means the bounded ring is full (or the input is invalid); retry the
     * same chunk from the producer thread after allowing playback to consume data.
     */
    fun writePcmChunk(deck: Int, interleavedStereo: FloatArray): Boolean =
        created && validDeck(deck) && interleavedStereo.isNotEmpty() &&
            interleavedStereo.size % 2 == 0 &&
            interleavedStereo.all { it.isFinite() } &&
            nativeWriteDeck(deck, interleavedStereo)

    /** Marks decoder EOS. Playback stops automatically after queued frames drain. */
    fun finishStreaming(deck: Int) {
        if (created && validDeck(deck)) nativeFinishDeck(deck)
    }

    fun play(deck: Int) { if (created && validDeck(deck)) nativePlayDeck(deck) }
    fun stop(deck: Int) { if (created && validDeck(deck)) nativeStopDeck(deck) }
    fun setGain(deck: Int, gain: Float) {
        if (created && validDeck(deck) && gain.isFinite()) nativeSetGain(deck, gain.coerceIn(0f, 1.5f))
    }
    /** 0.0 = song only, 0.5 = both decks, 1.0 = beat only. */
    fun setCrossfader(value: Float) {
        if (created && value.isFinite()) nativeSetCrossfader(value.coerceIn(0f, 1f))
    }
    fun outputSampleRate(): Int = if (created) nativeSampleRate() else 0
    fun pauseAll() { if (created) nativePause() }

    private fun validDeck(deck: Int) = deck == SONG_DECK || deck == BEAT_DECK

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
    private external fun nativeBeginDeck(deck: Int): Boolean
    private external fun nativeWriteDeck(deck: Int, pcm: FloatArray): Boolean
    private external fun nativeFinishDeck(deck: Int)
    private external fun nativePlayDeck(deck: Int)
    private external fun nativeStopDeck(deck: Int)
    private external fun nativeSetGain(deck: Int, gain: Float)
    private external fun nativeSetCrossfader(value: Float)
    private external fun nativeSampleRate(): Int
}
