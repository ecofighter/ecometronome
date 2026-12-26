#pragma once

#include <array>
#include <atomic>
#include <cstdint>
#include <memory>
#include <vector>

// Kotlin側の model/Score.kt の Accent と順序を合わせること。
enum class Accent : int32_t { Mute = 0, Normal = 1, Strong = 2 };

struct Step {
    double seconds;
    Accent accent;
    // 楽譜上の位置。再生中に楽譜が差し替わったとき、同じ場所を探すために使う。
    // Program内で狭義単調増加であること。
    int64_t position;
};

// 拍子・テンポ・パート構成をすべて展開し終えた、ループ再生されるステップ列。
// オーディオスレッドは楽譜の構造を知らず、この列を順に鳴らすだけでよい。
struct Program {
    std::vector<Step> steps;  // 空であってはならない
    Program* nextRetired = nullptr;
};

// サンプル数だけを時計として発音位置を決める。端末やタイマーには依存しない。
class Sequencer {
public:
    struct Tick {
        int32_t frame;  // バッファ先頭からの位置
        int32_t step;
    };

    ~Sequencer();

    // 制御スレッド用。再生中に呼んでもよい。
    void load(std::unique_ptr<Program> program);

    // 制御スレッド用。render() が動いていないときだけ呼べる。
    void rewind(int32_t firstStep);
    void setSampleRate(int32_t sampleRate);

    // オーディオスレッド用。ロック、メモリ確保、システムコールを行わない。
    template <typename OnTick>
    void render(float* out, int32_t frames, int32_t channels, OnTick&& onTick) {
        adoptPending();
        int32_t position = 0;
        if (current_ != nullptr) {
            Tick tick{};
            while (nextTick(frames, tick)) {
                mixVoice(out + position * channels, tick.frame - position, channels);
                position = tick.frame;
                trigger(tick.step);
                onTick(tick);
            }
            untilNext_ -= frames;
        }
        mixVoice(out + position * channels, frames - position, channels);
    }

private:
    void adoptPending();
    void relocate(const Program& next);
    bool nextTick(int32_t frames, Tick& tick);
    void trigger(int32_t step);
    void mixVoice(float* out, int32_t frames, int32_t channels);
    void freeRetired();

    std::atomic<Program*> pending_{nullptr};
    // オーディオスレッドが使い終えたProgram。解放は制御スレッドで行う。
    std::atomic<Program*> retired_{nullptr};

    // 以下はrender()の実行中はオーディオスレッドだけが触る。
    Program* current_ = nullptr;
    int32_t sampleRate_ = 48000;
    // 最後に鳴らした拍。番号ではなく楽譜上の位置で覚え、差し替えが続いても見失わないようにする。
    bool started_ = false;
    int64_t playingPosition_ = 0;
    double playingSeconds_ = 0.0;
    int32_t nextStep_ = 0;
    // 次の発音までのフレーム数。端数を保持し続けるので丸め誤差が蓄積しない。
    double untilNext_ = 0.0;

    std::array<std::vector<float>, 3> clicks_;  // Accentで引く
    const std::vector<float>* voice_ = nullptr;
    size_t voicePosition_ = 0;
};
