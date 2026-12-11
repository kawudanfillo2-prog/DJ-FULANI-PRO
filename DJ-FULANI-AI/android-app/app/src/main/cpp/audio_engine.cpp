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
constexpr std::size_t kMaxSamplesPerDeck = 8'000'000; // 2M stereo frames; loaded off the audio thread.
constexpr char kTag[] = "DjFulaniAudio";

class Mixer final : public oboe::AudioStreamDataCallback {
public:
    Mixer() {
        for (auto& deck : samples_) deck.resize(kMaxSamplesPerDeck, 0.0f);
    }

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void* audioData,
                                           int32_t frames) override {
        auto* out = static_cast<float*>(audioData);
        const int32_t channels = outputChannels_.load(std::memory_order_relaxed);
        const float crossfade = crossfader_.load(std::memory_order_relaxed);
        // Equal-power law keeps perceived loudness steadier through the centre.
        // Endpoints remain exact: 0 = song only, 1 = beat only.
        constexpr float kHalfPi = 1.57079632679489661923f;
        const float gain0 = gains_[0].load(std::memory_order_relaxed) * std::cos(crossfade * kHalfPi);
        const float gain1 = gains_[1].load(std::memory_order_relaxed) * std::sin(crossfade * kHalfPi);
        const bool play0 = playing_[0].load(std::memory_order_relaxed);
        const bool play1 = playing_[1].load(std::memory_order_relaxed);
        std::uint64_t p0 = positions_[0].load(std::memory_order_relaxed);
        std::uint64_t p1 = positions_[1].load(std::memory_order_relaxed);
        const std::uint64_t n0 = lengths_[0].load(std::memory_order_acquire);
        const std::uint64_t n1 = lengths_[1].load(std::memory_order_acquire);

        for (int32_t frame = 0; frame < frames; ++frame) {
            float left = 0.0f;
            float right = 0.0f;
            if (play0 && p0 + 1 < n0) {
                left += samples_[0][p0] * gain0;
                right += samples_[0][p0 + 1] * gain0;
                p0 += 2;
            }
            if (play1 && p1 + 1 < n1) {
                left += samples_[1][p1] * gain1;
                right += samples_[1][p1 + 1] * gain1;
                p1 += 2;
            }
            // Soft safety clamp prevents hard clipping; this is not a mastering limiter.
            left = std::clamp(left, -1.0f, 1.0f);
            right = std::clamp(right, -1.0f, 1.0f);
            if (channels == 1) {
                out[frame] = 0.5f * (left + right);
            } else {
                out[frame * channels] = left;
                out[frame * channels + 1] = right;
                for (int32_t c = 2; c < channels; ++c) out[frame * channels + c] = 0.0f;
            }
        }
        positions_[0].store(p0, std::memory_order_relaxed);
        positions_[1].store(p1, std::memory_order_relaxed);
        if (p0 + 1 >= n0) playing_[0].store(false, std::memory_order_relaxed);
        if (p1 + 1 >= n1) playing_[1].store(false, std::memory_order_relaxed);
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
            __android_log_print(ANDROID_LOG_ERROR, kTag, "openStream failed: %s",
                                oboe::convertToText(result));
            return false;
        }
        outputChannels_.store(stream_->getChannelCount(), std::memory_order_relaxed);
        return true;
    }

    bool start() {
        if (!stream_ && !open()) return false;
        const auto result = stream_->requestStart();
        return result == oboe::Result::OK;
    }
    void pause() {
        for (auto& p : playing_) p.store(false, std::memory_order_relaxed);
    }
    void close() {
        pause();
        if (stream_) {
            stream_->stop();
            stream_->close();
            stream_.reset();
        }
    }
    bool load(int deck, const float* data, std::size_t count) {
        if (deck < 0 || deck >= kDeckCount || count > kMaxSamplesPerDeck || count % 2 != 0 ||
            playing_[deck].load(std::memory_order_acquire)) return false;
        // Caller must keep the deck stopped while replacing its PCM data.
        std::copy(data, data + count, samples_[deck].begin());
        positions_[deck].store(0, std::memory_order_relaxed);
        lengths_[deck].store(count, std::memory_order_release);
        return true;
    }
    void play(int deck) {
        if (deck >= 0 && deck < kDeckCount &&
            lengths_[deck].load(std::memory_order_acquire) >= 2) {
            if (positions_[deck].load(std::memory_order_relaxed) + 1 >=
                lengths_[deck].load(std::memory_order_relaxed)) {
                positions_[deck].store(0, std::memory_order_relaxed);
            }
            playing_[deck].store(true, std::memory_order_release);
        }
    }
    void stop(int deck) {
        if (deck >= 0 && deck < kDeckCount) {
            playing_[deck].store(false, std::memory_order_release);
            positions_[deck].store(0, std::memory_order_relaxed);
        }
    }
    void gain(int deck, float value) {
        if (deck >= 0 && deck < kDeckCount)
            gains_[deck].store(std::clamp(value, 0.0f, 1.5f), std::memory_order_relaxed);
    }
    void crossfade(float value) {
        crossfader_.store(std::clamp(value, 0.0f, 1.0f), std::memory_order_relaxed);
    }
    int sampleRate() const { return stream_ ? stream_->getSampleRate() : 0; }

private:
    std::shared_ptr<oboe::AudioStream> stream_;
    std::array<std::vector<float>, kDeckCount> samples_;
    std::array<std::atomic<std::uint64_t>, kDeckCount> lengths_{};
    std::array<std::atomic<std::uint64_t>, kDeckCount> positions_{};
    std::array<std::atomic<bool>, kDeckCount> playing_{};
    std::array<std::atomic<float>, kDeckCount> gains_{{1.0f, 1.0f}};
    std::atomic<int32_t> outputChannels_{2};
    std::atomic<float> crossfader_{0.0f};
};

std::unique_ptr<Mixer> gMixer;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_djfulaniai_NativeAudioEngine_nativeCreate(JNIEnv*, jobject) {
    gMixer = std::make_unique<Mixer>();
    return gMixer->open() ? JNI_TRUE : JNI_FALSE;
}
extern "C" JNIEXPORT void JNICALL
Java_com_djfulaniai_NativeAudioEngine_nativeDestroy(JNIEnv*, jobject) {
    if (gMixer) gMixer->close();
    gMixer.reset();
}
extern "C" JNIEXPORT jboolean JNICALL
Java_com_djfulaniai_NativeAudioEngine_nativeStart(JNIEnv*, jobject) {
    return gMixer && gMixer->start() ? JNI_TRUE : JNI_FALSE;
}
extern "C" JNIEXPORT void JNICALL
Java_com_djfulaniai_NativeAudioEngine_nativePause(JNIEnv*, jobject) {
    if (gMixer) gMixer->pause();
}
extern "C" JNIEXPORT jboolean JNICALL
Java_com_djfulaniai_NativeAudioEngine_nativeLoadDeck(JNIEnv* env, jobject, jint deck,
                                                       jfloatArray pcm) {
    if (!gMixer || !pcm) return JNI_FALSE;
    const jsize count = env->GetArrayLength(pcm);
    if (count <= 0) return JNI_FALSE;
    jfloat* data = env->GetFloatArrayElements(pcm, nullptr);
    if (!data) return JNI_FALSE;
    const bool ok = gMixer->load(deck, data, static_cast<std::size_t>(count));
    env->ReleaseFloatArrayElements(pcm, data, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}
extern "C" JNIEXPORT void JNICALL
Java_com_djfulaniai_NativeAudioEngine_nativePlayDeck(JNIEnv*, jobject, jint deck) {
    if (gMixer) gMixer->play(deck);
}
extern "C" JNIEXPORT void JNICALL
Java_com_djfulaniai_NativeAudioEngine_nativeStopDeck(JNIEnv*, jobject, jint deck) {
    if (gMixer) gMixer->stop(deck);
}
extern "C" JNIEXPORT void JNICALL
Java_com_djfulaniai_NativeAudioEngine_nativeSetGain(JNIEnv*, jobject, jint deck, jfloat gain) {
    if (gMixer) gMixer->gain(deck, gain);
}
extern "C" JNIEXPORT void JNICALL
Java_com_djfulaniai_NativeAudioEngine_nativeSetCrossfader(JNIEnv*, jobject, jfloat value) {
    if (gMixer) gMixer->crossfade(value);
}
extern "C" JNIEXPORT jint JNICALL
Java_com_djfulaniai_NativeAudioEngine_nativeSampleRate(JNIEnv*, jobject) {
    return gMixer ? gMixer->sampleRate() : 0;
}
