#include "audio_engine.h"

#include <android/log.h>

#include <algorithm>
#include <ctime>

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "ecometronome", __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "ecometronome", __VA_ARGS__)

namespace {

constexpr int64_t kNanosPerSecond = 1'000'000'000;

// 小さすぎると音切れで拍がずれる。まず4バースト(MMAP端末なら10ms前後)で始め、
// 音切れが起きたときだけ1バーストずつ増やす。
constexpr int32_t kInitialBursts = 4;

int64_t monotonicNanos() {
    timespec ts{};
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return ts.tv_sec * kNanosPerSecond + ts.tv_nsec;
}

// これから書き込むフレームがスピーカーから出る時刻。
int64_t presentationNanos(AAudioStream* stream) {
    const int64_t written = AAudioStream_getFramesWritten(stream);
    const int64_t rate = AAudioStream_getSampleRate(stream);
    int64_t frame = 0;
    int64_t nanos = 0;
    if (AAudioStream_getTimestamp(stream, CLOCK_MONOTONIC, &frame, &nanos) != AAUDIO_OK) {
        // 開始直後はまだタイムスタンプが取れない。
        frame = AAudioStream_getFramesRead(stream);
        nanos = monotonicNanos();
    }
    return nanos + (written - frame) * kNanosPerSecond / rate;
}

}  // namespace

bool AudioEngine::start(int32_t firstStep) {
    closeStream();
    sequencer_.rewind(firstStep);
    tickCount_.store(0, std::memory_order_release);
    return openStream();
}

bool AudioEngine::reopen() {
    closeStream();
    return openStream();
}

void AudioEngine::stop() {
    closeStream();
    tickCount_.store(0, std::memory_order_release);
}

int32_t AudioEngine::audibleStep(int64_t nowNanos) const {
    const auto now = static_cast<uint64_t>(nowNanos / 1000);
    const uint32_t count = tickCount_.load(std::memory_order_acquire);
    const uint32_t available = std::min<uint32_t>(count, ticks_.size());
    for (uint32_t i = 1; i <= available; ++i) {
        const uint64_t tick = ticks_[(count - i) % ticks_.size()].load(std::memory_order_relaxed);
        if ((tick >> 16) <= now) return static_cast<int32_t>(tick & 0xFFFF);
    }
    return -1;
}

void AudioEngine::publishTick(int64_t nanos, int32_t step) {
    const uint32_t count = tickCount_.load(std::memory_order_relaxed);
    const uint64_t packed = (static_cast<uint64_t>(nanos / 1000) << 16) | static_cast<uint16_t>(step);
    ticks_[count % ticks_.size()].store(packed, std::memory_order_relaxed);
    tickCount_.store(count + 1, std::memory_order_release);
}

bool AudioEngine::openStream() {
    AAudioStreamBuilder* builder = nullptr;
    if (AAudio_createStreamBuilder(&builder) != AAUDIO_OK) return false;
    AAudioStreamBuilder_setPerformanceMode(builder, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
    AAudioStreamBuilder_setSharingMode(builder, AAUDIO_SHARING_MODE_EXCLUSIVE);
    AAudioStreamBuilder_setUsage(builder, AAUDIO_USAGE_MEDIA);
    AAudioStreamBuilder_setContentType(builder, AAUDIO_CONTENT_TYPE_MUSIC);
    AAudioStreamBuilder_setFormat(builder, AAUDIO_FORMAT_PCM_FLOAT);
    AAudioStreamBuilder_setChannelCount(builder, 2);
    AAudioStreamBuilder_setDataCallback(builder, dataCallback, this);
    AAudioStreamBuilder_setErrorCallback(builder, errorCallback, this);
    aaudio_result_t result = AAudioStreamBuilder_openStream(builder, &stream_);
    AAudioStreamBuilder_delete(builder);
    if (result != AAUDIO_OK) {
        LOGE("openStream: %s", AAudio_convertResultToText(result));
        stream_ = nullptr;
        return false;
    }

    channels_ = AAudioStream_getChannelCount(stream_);
    knownUnderruns_ = 0;
    sequencer_.setSampleRate(AAudioStream_getSampleRate(stream_));
    const int32_t burst = AAudioStream_getFramesPerBurst(stream_);
    const int32_t buffer = AAudioStream_setBufferSizeInFrames(stream_, burst * kInitialBursts);

    result = AAudioStream_requestStart(stream_);
    if (result != AAUDIO_OK) {
        LOGE("requestStart: %s", AAudio_convertResultToText(result));
        closeStream();
        return false;
    }
    LOGI("stream: %d Hz, burst %d, buffer %d, lowLatency %d, exclusive %d",
         AAudioStream_getSampleRate(stream_), burst, buffer,
         AAudioStream_getPerformanceMode(stream_) == AAUDIO_PERFORMANCE_MODE_LOW_LATENCY,
         AAudioStream_getSharingMode(stream_) == AAUDIO_SHARING_MODE_EXCLUSIVE);
    return true;
}

void AudioEngine::closeStream() {
    if (stream_ == nullptr) return;
    AAudioStream_requestStop(stream_);
    LOGI("stream closed: %d underruns, buffer %d",
         AAudioStream_getXRunCount(stream_), AAudioStream_getBufferSizeInFrames(stream_));
    // コールバックの終了を待ってから戻るので、以後は制御スレッドがSequencerを触れる。
    AAudioStream_close(stream_);
    stream_ = nullptr;
}

void AudioEngine::growBufferOnUnderrun(AAudioStream* stream) {
    const int32_t underruns = AAudioStream_getXRunCount(stream);
    if (underruns <= knownUnderruns_) return;
    knownUnderruns_ = underruns;
    AAudioStream_setBufferSizeInFrames(
        stream, AAudioStream_getBufferSizeInFrames(stream) + AAudioStream_getFramesPerBurst(stream));
}

aaudio_data_callback_result_t AudioEngine::dataCallback(
    AAudioStream* stream, void* self, void* out, int32_t frames) {
    auto* engine = static_cast<AudioEngine*>(self);
    engine->growBufferOnUnderrun(stream);
    const int64_t rate = AAudioStream_getSampleRate(stream);
    engine->sequencer_.render(
        static_cast<float*>(out), frames, engine->channels_, [&](const Sequencer::Tick& tick) {
            engine->publishTick(
                presentationNanos(stream) + tick.frame * kNanosPerSecond / rate, tick.step);
        });
    return AAUDIO_CALLBACK_RESULT_CONTINUE;
}

void AudioEngine::errorCallback(AAudioStream*, void* self, aaudio_result_t error) {
    LOGI("stream lost: %s", AAudio_convertResultToText(error));
    // ここでストリームを閉じてはいけない。制御スレッドにreopen()を任せる。
    static_cast<AudioEngine*>(self)->onStreamLost_();
}
