package com.djfulaniai

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder
import kotlin.math.floor
import kotlin.math.max

/**
 * Decodes one audio track off the UI/audio callback thread.
 * Current preview limit: 1.8 million output frames per deck (~40 s at 44.1 kHz).
 * Full-length streaming is a separate next step; this helper rejects oversized files.
 */
object AudioFileDecoder {
    private const val MAX_SOURCE_FRAMES = 2_400_000
    private const val MAX_OUTPUT_FRAMES = 1_800_000

    fun decodeToStereoFloat(context: Context, uri: Uri, targetRate: Int): FloatArray {
        require(targetRate in 8_000..192_000) { "Invalid output sample rate: $targetRate" }
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var track = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(i)
                val mime = candidate.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    track = i
                    inputFormat = candidate
                    break
                }
            }
            require(track >= 0 && inputFormat != null) { "No supported audio track was found." }
            extractor.selectTrack(track)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val sourceRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val sourceChannels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            require(sourceChannels in 1..8) { "Unsupported channel count: $sourceChannels" }
            val source = FloatArray(MAX_SOURCE_FRAMES * 2)
            var sourceFrames = 0
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var outputRate = sourceRate
            var outputChannels = sourceChannels
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

            while (!outputDone) {
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                            ?: error("Decoder input buffer unavailable.")
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                when (val outputIndex = codec.dequeueOutputBuffer(info, 10_000)) {
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val format = codec.outputFormat
                        outputRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        outputChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        pcmEncoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING))
                            format.getInteger(MediaFormat.KEY_PCM_ENCODING) else MediaFormat.ENCODING_PCM_16BIT
                    }
                    else -> if (outputIndex >= 0) {
                        val buffer = codec.getOutputBuffer(outputIndex)
                        if (buffer != null && info.size > 0) {
                            buffer.order(ByteOrder.LITTLE_ENDIAN)
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val bytesPerSample = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                            val frameBytes = bytesPerSample * outputChannels
                            val frames = buffer.remaining() / frameBytes
                            require(sourceFrames + frames <= MAX_SOURCE_FRAMES) {
                                "This preview decoder currently supports about 40 seconds only. Full-track streaming is being built."
                            }
                            repeat(frames) { frame ->
                                val base = frame * outputChannels
                                val left = readSample(buffer, base, bytesPerSample, pcmEncoding)
                                val right = if (outputChannels == 1) left
                                    else readSample(buffer, base + 1, bytesPerSample, pcmEncoding)
                                source[(sourceFrames + frame) * 2] = left
                                source[(sourceFrames + frame) * 2 + 1] = right
                            }
                            sourceFrames += frames
                        }
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                        codec.releaseOutputBuffer(outputIndex, false)
                    }
                }
            }
            require(sourceFrames > 1) { "The selected file contains no decodable audio." }
            val estimatedFrames = max(1, floor(sourceFrames.toDouble() * targetRate / outputRate).toInt())
            require(estimatedFrames <= MAX_OUTPUT_FRAMES) {
                "Decoded preview exceeds the current deck buffer limit. Full-track streaming is not available yet."
            }
            val output = FloatArray(estimatedFrames * 2)
            for (frame in 0 until estimatedFrames) {
                val position = frame.toDouble() * outputRate / targetRate
                val index = floor(position).toInt().coerceAtMost(sourceFrames - 1)
                val next = (index + 1).coerceAtMost(sourceFrames - 1)
                val fraction = (position - index).toFloat()
                for (channel in 0..1) {
                    val a = source[index * 2 + channel]
                    val b = source[next * 2 + channel]
                    output[frame * 2 + channel] = (a + (b - a) * fraction).coerceIn(-1f, 1f)
                }
            }
            return output
        } finally {
            try { codec?.stop() } catch (_: Exception) { }
            codec?.release()
            extractor.release()
        }
    }

    private fun readSample(buffer: java.nio.ByteBuffer, sampleIndex: Int, bytesPerSample: Int, encoding: Int): Float {
        val offset = buffer.position() + sampleIndex * bytesPerSample
        return if (encoding == MediaFormat.ENCODING_PCM_FLOAT) {
            buffer.getFloat(offset).coerceIn(-1f, 1f)
        } else {
            buffer.getShort(offset).toFloat() / 32768f
        }
    }
}
