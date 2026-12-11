#include <jni.h>
#include <oboe/Oboe.h>
#include <android/log.h>
#include <algorithm>
#include <array>
#include <atomic>
#include <cstdint>
#include <cmath>
#include <memory>
#include <vector>

namespace {
constexpr int kDeckCount = 2;
constexpr std::uint64_t kRingFrames = 1u << 17; // 131,072 stereo frames per deck (~2.97 s at 44.1 kHz).
constexpr std::uint64_t kMask = kRingFrames - 1;
constexpr char kTag[] = "DjFulaniAudio";

// Single-producer/single-consumer ring. Producer is a decoder thread; consumer is Oboe.
// The callback never allocates, locks, logs, or performs file/network I/O.
class PcmRing final {
public:
    bool write(const float* input, std::size_t frames) {
        if (finished_.load(std::memory_order_acquire)) return false;
        const auto read = readFrames_.load(std::memory_order_acquire);
        const auto write = writeFrames_.load(std::memory_order_relaxed);
        const auto available = kRingFrames - std::min<std::uint64_t>(kRingFrames, write - read);
        const auto count = std::min<std::uint64_t>(frames, available);
        for (std::uint64_t i = 0; i < count; ++i) {
            const auto slot = ((write + i) & kMask) * 2;
            data_[slot] = input[i * 2];
            data_[slot + 1] = input[i * 2 + 1];
        }
        writeFrames_.store(write + count, std::memory_order_release);
        return count == frames;
    }

    std::uint32_t read(float* left, float* right, std::uint32_t frames) {
        const auto read = readFrames_.load(std::memory_order_relaxed);
        const auto write = writeFrames_.load(std::memory_order_acquire);
        const auto count = static_cast<std::uint32_t>(
            std::min<std::uint64_t>(frames, write - read));
        for (std::uint32_t i = 0; i < count; ++i) {
            const auto slot = ((read + i) & kMask) * 2;
            left[i] = data_[slot];
            right[i] = data_[slot + 1];
        }
        readFrames_.store(read + count, std::memory_order_release);
        return count;
    }

    void reset() {
        readFrames_.store(0, std::memory_order_relaxed);
        writeFrames_.store(0, std::memory_order_relaxed);
        finished_.store(false, std::memory_order_release);
    }
    void finish() { finished_.store(true, std::memory_order_release); }
    bool drained() const {
        return finished_.load(std::memory_order_acquire) &&
            readFrames_.load(std::memory_order_acquire) >=
            writeFrames_.load(std::memory_order_acquire);
    }
private:
    alignas(64) std::array<float, kRingFrames * 2> data_{};
    alignas(64) std::atomic<std::uint64_t> readFrames_{0};
    alignas(64) std::atomic<std::uint64_t> writeFrames_{0};
    std::atomic<bool> finished_{false};
};

class Mixer final : public oboe::AudioStreamDataCallback {
public:
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void* audioData,
                                           int32_t frames) override {
        auto* out = static_cast<float*>(audioData);
        const int32_t channels = outputChannels_.load(std::memory_order_relaxed);
        const float crossfade = crossfader_.load(std::memory_order_relaxed);
        constexpr float kHalfPi = 1.57079632679489661923f;
        const float gain0 = gains_[0].load(std::memory_order_relaxed) * std::cos(crossfade * kHalfPi);
        const float gain1 = gains_[1].load(std::memory_order_relaxed) * std::sin(crossfade * kHalfPi);
        const bool play0 = playing_[0].load(std::memory_order_relaxed);
        const bool play1 = playing_[1].load(std::memory_order_relaxed);
        // Fixed-size stack scratch; Oboe's normal callback sizes are far below this.
        constexpr int kMaxCallbackFrames = 2048;
        std::array<float, kMaxCallbackFrames> l0{}, r0{}, l1{}, r1{};
        const int count = std::min(frames, kMaxCallbackFrames);
        const auto got0 = play0 ? rings_[0].read(l0.data(), r0.data(), count) : 0;
        const auto got1 = play1 ? rings_[1].read(l1.data(), r1.data(), count) : 0;
        for (int32_t frame = 0; frame < frames; ++frame) {
            float left = 0.0f, right = 0.0f;
            if (frame < static_cast<int>(got0)) {
                left += l0[frame] * gain0; right += r0[frame] * gain0;
            }
            if (frame < static_cast<int>(got1)) {
                left += l1[frame] * gain1; right += r1[frame] * gain1;
            }
            left = std::clamp(left, -1.0f, 1.0f);
            right = std::clamp(right, -1.0f, 1.0f);
            if (channels == 1) out[frame] = 0.5f * (left + right);
            else {
                out[frame * channels] = left;
                out[frame * channels + 1] = right;
                for (int32_t c = 2; c < channels; ++c) out[frame * channels + c] = 0.0f;
            }
        }
        for (int deck = 0; deck < kDeckCount; ++deck) {
            if (rings_[deck].drained()) playing_[deck].store(false, std::memory_order_relaxed);
        }
        return oboe::DataCallbackResult::Continue;
    }

    bool open() {
        oboe::AudioStreamBuilder builder;
        builder.setDirection(oboe::Direction::Output)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(oboe::SharingMode::Shared)
            ->setFormat(oboe::AudioFormat::Float)
            ->setChannelCount(oboe::ChannelCount::Stereo)
            ->setDataCallback(this);
        const auto result = builder.openStream(stream_);
        if (result != oboe::Result::OK || !stream_) {
            __android_log_print(ANDROID_LOG_ERROR, kTag, "openStream failed: %s", oboe::convertToText(result));
            return false;
        }
        outputChannels_.store(stream_->getChannelCount(), std::memory_order_relaxed);
        return true;
    }
    bool start() {
        if (!stream_ && !open()) return false;
        return stream_->requestStart() == oboe::Result::OK;
    }
    void pause() { for (auto& p : playing_) p.store(false, std::memory_order_relaxed); }
    void close() {
        pause();
        if (stream_) { stream_->stop(); stream_->close(); stream_.reset(); }
    }
    bool begin(int deck) {
        if (deck < 0 || deck >= kDeckCount) return false;
        playing_[deck].store(false, std::memory_order_release);
        rings_[deck].reset();
        return true;
    }
    bool write(int deck, const float* data, std::size_t count) {
        if (deck < 0 || deck >= kDeckCount || count == 0 || count % 2 != 0) return false;
        return rings_[deck].write(data, count / 2);
    }
    void finish(int deck) { if (deck >= 0 && deck < kDeckCount) rings_[deck].finish(); }
    void play(int deck) {
        if (deck >= 0 && deck < kDeckCount) playing_[deck].store(true, std::memory_order_release);
    }
    void stop(int deck) {
        if (deck >= 0 && deck < kDeckCount) {
            playing_[deck].store(false, std::memory_order_release);
            rings_[deck].reset();
        }
    }
    void gain(int deck, float value) {
        if (deck >= 0 && deck < kDeckCount) gains_[deck].store(std::clamp(value, 0.0f, 1.5f), std::memory_order_relaxed);
    }
    void crossfade(float value) { crossfader_.store(std::clamp(value, 0.0f, 1.0f), std::memory_order_relaxed); }
    int sampleRate() const { return stream_ ? stream_->getSampleRate() : 0; }
private:
    std::shared_ptr<oboe::AudioStream> stream_;
    std::array<PcmRing, kDeckCount> rings_{};
    std::array<std::atomic<bool>, kDeckCount> playing_{};
    std::array<std::atomic<float>, kDeckCount> gains_{{1.0f, 1.0f}};
    std::atomic<int32_t> outputChannels_{2};
    std::atomic<float> crossfader_{0.0f};
};
std::unique_ptr<Mixer> gMixer;
}

extern "C" JNIEXPORT jboolean JNICALL Java_com_djfulaniai_NativeAudioEngine_nativeCreate(JNIEnv*, jobject) {
    gMixer = std::make_unique<Mixer>(); return gMixer->open() ? JNI_TRUE : JNI_FALSE;
}
extern "C" JNIEXPORT void JNICALL Java_com_djfulaniai_NativeAudioEngine_nativeDestroy(JNIEnv*, jobject) {
    if (gMixer) gMixer->close(); gMixer.reset();
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_djfulaniai_NativeAudioEngine_nativeStart(JNIEnv*, jobject) {
    return gMixer && gMixer->start() ? JNI_TRUE : JNI_FALSE;
}
extern "C" JNIEXPORT void JNICALL Java_com_djfulaniai_NativeAudioEngine_nativePause(JNIEnv*, jobject) {
    if (gMixer) gMixer->pause();
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_djfulaniai_NativeAudioEngine_nativeBeginDeck(JNIEnv*, jobject, jint deck) {
    return gMixer && gMixer->begin(deck) ? JNI_TRUE : JNI_FALSE;
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_djfulaniai_NativeAudioEngine_nativeWriteDeck(JNIEnv* env, jobject, jint deck, jfloatArray pcm) {
    if (!gMixer || !pcm) return JNI_FALSE;
    const jsize count = env->GetArrayLength(pcm);
    if (count <= 0 || count % 2 != 0) return JNI_FALSE;
    std::vector<float> chunk(static_cast<std::size_t>(count));
    env->GetFloatArrayRegion(pcm, 0, count, chunk.data());
    if (env->ExceptionCheck()) return JNI_FALSE;
    return gMixer->write(deck, chunk.data(), chunk.size()) ? JNI_TRUE : JNI_FALSE;
}
extern "C" JNIEXPORT void JNICALL Java_com_djfulaniai_NativeAudioEngine_nativeFinishDeck(JNIEnv*, jobject, jint deck) {
    if (gMixer) gMixer->finish(deck);
}
extern "C" JNIEXPORT void JNICALL Java_com_djfulaniai_NativeAudioEngine_nativePlayDeck(JNIEnv*, jobject, jint deck) {
    if (gMixer) gMixer->play(deck);
}
extern "C" JNIEXPORT void JNICALL Java_com_djfulaniai_NativeAudioEngine_nativeStopDeck(JNIEnv*, jobject, jint deck) {
    if (gMixer) gMixer->stop(deck);
}
extern "C" JNIEXPORT void JNICALL Java_com_djfulaniai_NativeAudioEngine_nativeSetGain(JNIEnv*, jobject, jint deck, jfloat gain) {
    if (gMixer) gMixer->gain(deck, gain);
}
extern "C" JNIEXPORT void JNICALL Java_com_djfulaniai_NativeAudioEngine_nativeSetCrossfader(JNIEnv*, jobject, jfloat value) {
    if (gMixer) gMixer->crossfade(value);
}
extern "C" JNIEXPORT jint JNICALL Java_com_djfulaniai_NativeAudioEngine_nativeSampleRate(JNIEnv*, jobject) {
    return gMixer ? gMixer->sampleRate() : 0;
}
