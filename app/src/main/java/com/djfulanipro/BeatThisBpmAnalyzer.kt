package com.djfulanipro

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.File
import java.nio.ByteOrder
import org.metrolist.beatweave.learned.BeatThisAnalyzer
import org.metrolist.beatweave.learned.OrtBeatThisBackend
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

/**
 * On-device Beat This! beat/downbeat analysis. Audio stays on the phone.
 * The 82 MB final0 model is copied once to private app storage and reused.
 */
internal object BeatThisBpmAnalyzer {
    private const val MODEL_ASSET = "beat-this-final0.onnx"
    private const val MODEL_BYTES = 82_113_665L
    private const val ANALYSIS_RATE = 22_050
    private const val MAX_ANALYSIS_SECONDS = 90
    @Volatile private var backend: OrtBeatThisBackend? = null

    @Synchronized
    private fun backend(context: Context): OrtBeatThisBackend {
        backend?.let { return it }
        val modelFile = File(context.filesDir, MODEL_ASSET)
        if (!modelFile.isFile || modelFile.length() != MODEL_BYTES) {
            val temporary = File(context.filesDir, MODEL_ASSET + ".part")
            context.assets.open(MODEL_ASSET).use { input ->
                temporary.outputStream().use { output -> input.copyTo(output) }
            }
            check(temporary.length() == MODEL_BYTES) { "Beat This model file failed its size check." }
            if (modelFile.exists()) modelFile.delete()
            check(temporary.renameTo(modelFile)) { "Could not install the Beat This model." }
        }
        return OrtBeatThisBackend(modelFile, threads = 2).also { backend = it }
    }

    fun analyze(context: Context, uri: Uri): BpmAnalyzer.Analysis? {
        val pcm = decodeMono22050(context, uri) ?: return null
        if (pcm.size < ANALYSIS_RATE * 3) return null
        val learned = BeatThisAnalyzer(backend(context)).analyze(pcm)
        val beats = learned.beats.map { (it.seconds * 1000.0).toLong().coerceAtLeast(0L) }
            .distinct().sorted().toLongArray()
        if (beats.size < 8) return null
        val intervals = ArrayList<Double>()
        for (i in 0 until beats.lastIndex) {
            val interval = (beats[i + 1] - beats[i]).toDouble() / 1000.0
            if (interval in 0.25..1.5) intervals.add(interval)
        }
        intervals.sort()
        if (intervals.size < 5) return null
        val medianInterval = intervals[intervals.size / 2]
        val bpm = (60.0 / medianInterval).toFloat()
        if (!bpm.isFinite() || bpm !in 40f..240f) return null
        val downbeats = learned.downbeatSeconds
            .map { (it * 1000.0).toLong().coerceAtLeast(0L) }
            .distinct().sorted().toLongArray()
        val waveform = makeWaveform(pcm)
        return BpmAnalyzer.Analysis(
            bpm = bpm,
            beatZeroMs = beats.first(),
            waveform = waveform,
            beatTimesMs = beats,
            downbeatTimesMs = downbeats,
            detector = "BEAT THIS! FINAL0 AI"
        )
    }

    @Synchronized
    fun close() {
        try { backend?.close() } catch (_: Exception) { }
        backend = null
    }

    private fun decodeMono22050(context: Context, uri: Uri): FloatArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrack = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    inputFormat = format
                    break
                }
            }
            if (audioTrack < 0 || inputFormat == null) return null
            extractor.selectTrack(audioTrack)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return null
            val inputRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val source = FloatArray(inputRate * MAX_ANALYSIS_SECONDS)
            var sourceRate = inputRate
            var sourceFrames = 0
            var channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            var inputDone = false
            var outputDone = false
            val info = MediaCodec.BufferInfo()

            while (!outputDone && sourceFrames < source.size) {
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        val input = codec.getInputBuffer(inputIndex)
                        if (input == null) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0L, 0)
                        } else {
                            input.clear()
                            val size = extractor.readSampleData(input, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime.coerceAtLeast(0L), 0)
                                extractor.advance()
                            }
                        }
                    }
                }
                val outputIndex = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outputFormat = codec.outputFormat
                        sourceRate = outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
                        channels = outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        if (outputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            encoding = outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }
                    outputIndex >= 0 -> {
                        val output = codec.getOutputBuffer(outputIndex)
                        if (output != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            output.position(info.offset)
                            output.limit(info.offset + info.size)
                            val pcm = output.slice().order(ByteOrder.LITTLE_ENDIAN)
                            val floatPcm = encoding == AudioFormat.ENCODING_PCM_FLOAT
                            val bytesPerSample = if (floatPcm) 4 else 2
                            val frameBytes = bytesPerSample * channels
                            while (pcm.remaining() >= frameBytes && sourceFrames < source.size) {
                                var sum = 0f
                                repeat(channels) {
                                    val sample = if (floatPcm) pcm.float else pcm.short / 32768f
                                    sum += sample.coerceIn(-1f, 1f)
                                }
                                source[sourceFrames++] = sum / channels
                            }
                        }
                        outputDone = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        codec.releaseOutputBuffer(outputIndex, false)
                    }
                }
            }
            if (sourceFrames < ANALYSIS_RATE * 3) return null
            val outputFrames = (sourceFrames.toDouble() * ANALYSIS_RATE / sourceRate).toInt()
            if (outputFrames < ANALYSIS_RATE * 3) return null
            val mono = FloatArray(outputFrames)
            val ratio = sourceRate.toDouble() / ANALYSIS_RATE
            for (i in mono.indices) {
                val position = i * ratio
                val left = floor(position).toInt().coerceIn(0, sourceFrames - 1)
                val right = (left + 1).coerceAtMost(sourceFrames - 1)
                val fraction = (position - left).toFloat()
                mono[i] = source[left] + (source[right] - source[left]) * fraction
            }
            return mono
        } catch (_: Exception) {
            return null
        } finally {
            try { codec?.stop() } catch (_: Exception) { }
            try { codec?.release() } catch (_: Exception) { }
            try { extractor.release() } catch (_: Exception) { }
        }
    }

    private fun makeWaveform(pcm: FloatArray): FloatArray {
        val peak = pcm.maxOfOrNull { abs(it) }?.coerceAtLeast(1e-6f) ?: 1f
        return FloatArray(160) { index ->
            val start = index * pcm.size / 160
            val end = max(start + 1, (index + 1) * pcm.size / 160)
            var value = 0f
            for (i in start until minOf(end, pcm.size)) value = max(value, abs(pcm[i]))
            (value / peak).coerceIn(0f, 1f)
        }
    }
}
