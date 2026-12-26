package dev.ecometronome

import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.ecometronome.audio.NativeEngine
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** 実際に出力される波形から発音位置を読み取り、サンプル単位で検証する。 */
@RunWith(AndroidJUnit4::class)
class SequencerTest {
    private val rate = 48_000

    private fun render(
        seconds: List<Double>,
        accents: List<Int> = seconds.map { 1 },
        next: List<Double>? = null,
        swapFrame: Int = 0,
        totalFrames: Int,
        burst: Int,
    ): FloatArray = NativeEngine.renderOffline(
        seconds.toDoubleArray(), accents.toIntArray(),
        next?.toDoubleArray(), next?.let { IntArray(it.size) { 1 } },
        swapFrame, totalFrames, rate, burst,
    )

    /** クリックの先頭サンプルはsin(0)=0なので、最初の非ゼロの1つ前が発音位置。 */
    private fun onsets(pcm: FloatArray): List<Int> = buildList {
        var silent = CLICK_FRAMES
        pcm.forEachIndexed { i, v ->
            if (v != 0f) {
                if (silent >= SILENCE_FRAMES) add(i - 1)
                silent = 0
            } else {
                silent++
            }
        }
    }

    @Test
    fun longPlaybackDoesNotDrift() {
        // 1拍が整数フレームにならないテンポで約10分間。終端が拍と重ならないように少し短くする。
        val beat = 60.0 / 133
        val total = rate * 600 - rate / 4
        val actual = onsets(render(listOf(beat), totalFrames = total, burst = 97))
        assertEquals((total / (beat * rate)).toInt() + 1, actual.size)
        actual.forEachIndexed { i, frame ->
            assert(abs(frame - i * beat * rate) <= 0.51) { "tick $i at $frame" }
        }
    }

    @Test
    fun outputDoesNotDependOnBufferSize() {
        val a = render(listOf(0.3, 0.2), listOf(2, 1), totalFrames = rate * 5, burst = 48)
        val b = render(listOf(0.3, 0.2), listOf(2, 1), totalFrames = rate * 5, burst = 1024)
        assert(a.contentEquals(b))
    }

    @Test
    fun mutedStepIsSilentButKeepsTime() {
        val pcm = render(listOf(0.5, 0.5, 0.5), listOf(2, 0, 1), totalFrames = rate * 2, burst = 96)
        assertEquals(listOf(0, 48_000, 72_000), onsets(pcm))
    }

    @Test
    fun tempoChangeKeepsPhaseWithinBeat() {
        // 1秒の拍の半分で0.5秒の拍に変えると、残り半拍は0.25秒になる。
        val pcm = render(
            listOf(1.0, 1.0), next = listOf(0.5, 0.5), swapFrame = rate / 2, totalFrames = rate * 2, burst = 96,
        )
        assertEquals(listOf(0.0, 0.75, 1.25, 1.75).map { (it * rate).roundToInt() }, onsets(pcm))
    }

    @Test
    fun meterChangeFinishesCurrentBeat() {
        val pcm = render(
            listOf(0.5, 0.5), next = listOf(0.25, 0.5, 0.5), swapFrame = rate / 4, totalFrames = rate * 3 / 2, burst = 96,
        )
        assertEquals(listOf(0, 24_000, 36_000, 60_000), onsets(pcm))
    }

    private companion object {
        const val SILENCE_FRAMES = 100
        const val CLICK_FRAMES = 2_000
    }
}
