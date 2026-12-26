package dev.ecometronome.audio

import dev.ecometronome.model.Bar
import dev.ecometronome.model.NoteValue
import dev.ecometronome.model.Part
import dev.ecometronome.model.Program
import dev.ecometronome.model.Score
import dev.ecometronome.model.Tempo
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class MetronomeState(
    val score: Score,
    val program: Program = Program.compile(score),
    val isPlaying: Boolean = false,
    val hasFailed: Boolean = false,
)

/**
 * 画面とサービスが共有する、アプリに1つだけのメトロノーム。
 * AAudioの操作は時間がかかることがあるので、専用の制御スレッドで順番に行う。
 */
object Metronome {
    private val control = Executors.newSingleThreadExecutor { Thread(it, "metronome-control") }

    private val _state = MutableStateFlow(
        MetronomeState(Score(listOf(Part(listOf(Bar.simple(4, 4)), Tempo(120, NoteValue(1, 4)))))),
    )
    val state: StateFlow<MetronomeState> = _state.asStateFlow()

    /** 再生中でも呼べる。 */
    fun setScore(score: Score) {
        val program = Program.compile(score)
        _state.update { it.copy(score = score, program = program) }
        control.execute { load(program) }
    }

    /** 再生はフォアグラウンドサービスが前提なので、PlaybackServiceだけが呼ぶ。 */
    internal fun start() {
        _state.update { it.copy(isPlaying = true, hasFailed = false) }
        control.execute {
            load(_state.value.program)
            if (_state.value.isPlaying && !NativeEngine.start()) fail()
        }
    }

    fun stop() {
        _state.update { it.copy(isPlaying = false) }
        control.execute { NativeEngine.stop() }
    }

    fun audibleStep(nowNanos: Long): Int = NativeEngine.audibleStep(nowNanos)

    internal fun onStreamLost() {
        control.execute {
            if (_state.value.isPlaying && !NativeEngine.reopen()) fail()
        }
    }

    private fun load(program: Program) = NativeEngine.load(
        seconds = DoubleArray(program.steps.size) { program.steps[it].seconds },
        accents = IntArray(program.steps.size) { program.steps[it].accent.ordinal },
    )

    private fun fail() {
        NativeEngine.stop()
        _state.update { it.copy(isPlaying = false, hasFailed = true) }
    }
}
