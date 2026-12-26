#pragma once

#include <aaudio/AAudio.h>

#include <array>
#include <atomic>
#include <cstdint>
#include <memory>

#include "sequencer.h"

// AAudioの出力ストリームを所有し、Sequencerを駆動する。
// audibleStep() 以外は、すべて同じ制御スレッドから呼ぶこと。
class AudioEngine {
public:
    using StreamLostCallback = void (*)();

    explicit AudioEngine(StreamLostCallback onStreamLost) : onStreamLost_(onStreamLost) {}

    void load(std::unique_ptr<Program> program) { sequencer_.load(std::move(program)); }

    // firstStepから再生する。
    bool start(int32_t firstStep);
    // 出力先が切り替わったあとに、演奏位置を保ったままストリームを開き直す。
    bool reopen();
    void stop();

    // nowNanos (CLOCK_MONOTONIC) の時点でスピーカーから出ているステップ。なければ-1。
    // 任意のスレッドから呼べる。オーディオスレッドを待たせることはない。
    int32_t audibleStep(int64_t nowNanos) const;

private:
    static aaudio_data_callback_result_t dataCallback(
        AAudioStream* stream, void* self, void* out, int32_t frames);
    static void errorCallback(AAudioStream* stream, void* self, aaudio_result_t error);

    bool openStream();
    void closeStream();
    void growBufferOnUnderrun(AAudioStream* stream);
    void publishTick(int64_t nanos, int32_t step);

    const StreamLostCallback onStreamLost_;
    Sequencer sequencer_;
    AAudioStream* stream_ = nullptr;
    int32_t channels_ = 2;
    int32_t knownUnderruns_ = 0;

    // 表示用の発音履歴。上位48bitが時刻(マイクロ秒)、下位16bitがステップ番号。
    std::array<std::atomic<uint64_t>, 32> ticks_{};
    std::atomic<uint32_t> tickCount_{0};
};
