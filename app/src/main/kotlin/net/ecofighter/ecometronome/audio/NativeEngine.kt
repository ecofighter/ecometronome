package net.ecofighter.ecometronome.audio

/** audio_engine.hの薄いラッパー。[audibleStep]以外は[Metronome]の制御スレッドから呼ぶ。 */
internal object NativeEngine {
    init {
        System.loadLibrary("ecometronome")
    }

    @JvmStatic external fun load(seconds: DoubleArray, accents: IntArray, positions: LongArray)
    @JvmStatic external fun start(firstStep: Int): Boolean
    @JvmStatic external fun reopen(): Boolean
    @JvmStatic external fun stop()

    /** [nowNanos]はSystem.nanoTime()と同じ時計。鳴っているステップがなければ-1。 */
    @JvmStatic external fun audibleStep(nowNanos: Long): Int

    /**
     * 端末のオーディオを使わずにモノラルで書き出す。タイミングの検証用。
     * [nextSeconds]を渡すと、[swapFrame]の時点で再生中の差し替えを行う。
     */
    @JvmStatic external fun renderOffline(
        seconds: DoubleArray,
        accents: IntArray,
        positions: LongArray,
        nextSeconds: DoubleArray?,
        nextAccents: IntArray?,
        nextPositions: LongArray?,
        swapFrame: Int,
        totalFrames: Int,
        sampleRate: Int,
        burst: Int,
    ): FloatArray

    /** ネイティブ側から、出力先の切り替えなどでストリームが失われたときに呼ばれる。 */
    @Suppress("unused")
    @JvmStatic
    fun onStreamLost() = Metronome.onStreamLost()
}
