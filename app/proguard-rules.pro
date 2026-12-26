# jni.cppから名前で呼ばれる。
-keepclassmembers class net.ecofighter.ecometronome.audio.NativeEngine {
    static void onStreamLost();
}
