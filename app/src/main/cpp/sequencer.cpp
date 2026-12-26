#include "sequencer.h"

#include <algorithm>
#include <cmath>
#include <numbers>

namespace {

std::vector<float> makeClick(int32_t sampleRate, double frequency, double gain) {
    constexpr double kSeconds = 0.04;
    constexpr double kDecaySeconds = 0.007;
    std::vector<float> samples(static_cast<size_t>(sampleRate * kSeconds));
    for (size_t i = 0; i < samples.size(); ++i) {
        const double t = static_cast<double>(i) / sampleRate;
        samples[i] = static_cast<float>(
            gain * std::exp(-t / kDecaySeconds) * std::sin(2.0 * std::numbers::pi * frequency * t));
    }
    return samples;
}

}  // namespace

Sequencer::~Sequencer() {
    freeRetired();
    delete pending_.load();
    delete current_;
}

void Sequencer::load(std::unique_ptr<Program> program) {
    freeRetired();
    // 未適用のまま残っていたものは、exchangeで取り出した側が所有する。
    delete pending_.exchange(program.release(), std::memory_order_acq_rel);
}

void Sequencer::rewind(int32_t firstStep) {
    started_ = false;
    nextStep_ = firstStep;
    untilNext_ = 0.0;
    voice_ = nullptr;
}

void Sequencer::setSampleRate(int32_t sampleRate) {
    untilNext_ *= static_cast<double>(sampleRate) / sampleRate_;
    sampleRate_ = sampleRate;
    voice_ = nullptr;
    clicks_[static_cast<size_t>(Accent::Normal)] = makeClick(sampleRate, 1100.0, 0.55);
    clicks_[static_cast<size_t>(Accent::Strong)] = makeClick(sampleRate, 1760.0, 0.9);
}

void Sequencer::adoptPending() {
    Program* next = pending_.exchange(nullptr, std::memory_order_acq_rel);
    if (next == nullptr) return;

    if (current_ != nullptr) {
        if (started_) relocate(*next);
        Program* head = retired_.load(std::memory_order_relaxed);
        do {
            current_->nextRetired = head;
        } while (!retired_.compare_exchange_weak(
            head, current_, std::memory_order_release, std::memory_order_relaxed));
    }
    current_ = next;
    nextStep_ %= static_cast<int32_t>(current_->steps.size());
}

void Sequencer::relocate(const Program& next) {
    const auto found = std::lower_bound(
        next.steps.begin(), next.steps.end(), playingPosition_,
        [](const Step& step, int64_t position) { return step.position < position; });
    nextStep_ = static_cast<int32_t>(found - next.steps.begin());
    // いまの拍が消えていたら、鳴らし終えてからその次の位置に進む。
    if (found != next.steps.end() && found->position == playingPosition_) {
        // 同じ拍が残っていれば、拍内の位相を保って長さの変更をその場で反映する。
        untilNext_ *= found->seconds / playingSeconds_;
        playingSeconds_ = found->seconds;
        ++nextStep_;
    }
}

bool Sequencer::nextTick(int32_t frames, Tick& tick) {
    const double rounded = std::floor(untilNext_ + 0.5);
    if (rounded >= frames) return false;
    tick = {static_cast<int32_t>(rounded), nextStep_};
    return true;
}

void Sequencer::trigger(int32_t step) {
    const Step& s = current_->steps[step];
    if (s.accent != Accent::Mute) {
        voice_ = &clicks_[static_cast<size_t>(s.accent)];
        voicePosition_ = 0;
    }
    started_ = true;
    playingPosition_ = s.position;
    playingSeconds_ = s.seconds;
    nextStep_ = (step + 1) % static_cast<int32_t>(current_->steps.size());
    untilNext_ += s.seconds * sampleRate_;
}

void Sequencer::mixVoice(float* out, int32_t frames, int32_t channels) {
    int32_t written = 0;
    if (voice_ != nullptr) {
        written = static_cast<int32_t>(
            std::min(static_cast<size_t>(frames), voice_->size() - voicePosition_));
        for (int32_t i = 0; i < written; ++i) {
            std::fill_n(out + i * channels, channels, (*voice_)[voicePosition_ + i]);
        }
        voicePosition_ += written;
        if (voicePosition_ == voice_->size()) voice_ = nullptr;
    }
    std::fill(out + written * channels, out + frames * channels, 0.0f);
}

void Sequencer::freeRetired() {
    Program* p = retired_.exchange(nullptr, std::memory_order_acquire);
    while (p != nullptr) {
        Program* next = p->nextRetired;
        delete p;
        p = next;
    }
}
