#include <jni.h>

#include <algorithm>
#include <memory>
#include <vector>

#include "audio_engine.h"
#include "sequencer.h"

namespace {

JavaVM* gVm = nullptr;
jclass gNativeEngine = nullptr;
jmethodID gOnStreamLost = nullptr;

// AAudioのエラー通知スレッドから呼ばれる。
void notifyStreamLost() {
    JNIEnv* env = nullptr;
    const bool attached = gVm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) == JNI_OK;
    if (!attached && gVm->AttachCurrentThread(&env, nullptr) != JNI_OK) return;
    env->CallStaticVoidMethod(gNativeEngine, gOnStreamLost);
    if (!attached) gVm->DetachCurrentThread();
}

// 遅れて届くコールバックがあっても安全なように、プロセス終了まで破棄しない。
AudioEngine& engine() {
    static auto* instance = new AudioEngine(notifyStreamLost);
    return *instance;
}

std::unique_ptr<Program> makeProgram(
    JNIEnv* env, jdoubleArray seconds, jintArray accents, jlongArray positions) {
    const jsize count = env->GetArrayLength(seconds);
    std::vector<jdouble> s(count);
    std::vector<jint> a(count);
    std::vector<jlong> p(count);
    env->GetDoubleArrayRegion(seconds, 0, count, s.data());
    env->GetIntArrayRegion(accents, 0, count, a.data());
    env->GetLongArrayRegion(positions, 0, count, p.data());
    auto program = std::make_unique<Program>();
    program->steps.reserve(count);
    for (jsize i = 0; i < count; ++i) {
        program->steps.push_back({s[i], static_cast<Accent>(a[i]), p[i]});
    }
    return program;
}

}  // namespace

extern "C" {

JNIEXPORT jint JNI_OnLoad(JavaVM* vm, void*) {
    gVm = vm;
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    jclass local = env->FindClass("net/ecofighter/ecometronome/audio/NativeEngine");
    if (local == nullptr) return JNI_ERR;
    gNativeEngine = static_cast<jclass>(env->NewGlobalRef(local));
    gOnStreamLost = env->GetStaticMethodID(gNativeEngine, "onStreamLost", "()V");
    return gOnStreamLost == nullptr ? JNI_ERR : JNI_VERSION_1_6;
}

JNIEXPORT void JNICALL Java_net_ecofighter_ecometronome_audio_NativeEngine_load(
    JNIEnv* env, jclass, jdoubleArray seconds, jintArray accents, jlongArray positions) {
    engine().load(makeProgram(env, seconds, accents, positions));
}

JNIEXPORT jboolean JNICALL Java_net_ecofighter_ecometronome_audio_NativeEngine_start(
    JNIEnv*, jclass, jint firstStep) {
    return engine().start(firstStep);
}

JNIEXPORT jboolean JNICALL Java_net_ecofighter_ecometronome_audio_NativeEngine_reopen(JNIEnv*, jclass) {
    return engine().reopen();
}

JNIEXPORT void JNICALL Java_net_ecofighter_ecometronome_audio_NativeEngine_stop(JNIEnv*, jclass) {
    engine().stop();
}

JNIEXPORT jint JNICALL Java_net_ecofighter_ecometronome_audio_NativeEngine_audibleStep(
    JNIEnv*, jclass, jlong nowNanos) {
    return engine().audibleStep(nowNanos);
}

JNIEXPORT jfloatArray JNICALL Java_net_ecofighter_ecometronome_audio_NativeEngine_renderOffline(
    JNIEnv* env, jclass, jdoubleArray seconds, jintArray accents, jlongArray positions,
    jdoubleArray nextSeconds, jintArray nextAccents, jlongArray nextPositions, jint swapFrame, jint totalFrames, jint sampleRate, jint burst) {
    Sequencer sequencer;
    sequencer.setSampleRate(sampleRate);
    sequencer.load(makeProgram(env, seconds, accents, positions));
    std::vector<float> out(totalFrames);
    const auto renderUntil = [&](jint from, jint to) {
        for (jint p = from; p < to; p += burst) {
            sequencer.render(out.data() + p, std::min(burst, to - p), 1, [](const auto&) {});
        }
    };
    const jint swap = nextSeconds == nullptr ? totalFrames : swapFrame;
    renderUntil(0, swap);
    if (nextSeconds != nullptr) {
        sequencer.load(makeProgram(env, nextSeconds, nextAccents, nextPositions));
    }
    renderUntil(swap, totalFrames);
    jfloatArray result = env->NewFloatArray(totalFrames);
    env->SetFloatArrayRegion(result, 0, totalFrames, out.data());
    return result;
}

}  // extern "C"
