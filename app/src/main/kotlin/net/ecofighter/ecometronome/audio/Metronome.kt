package net.ecofighter.ecometronome.audio

import net.ecofighter.ecometronome.data.Settings
import net.ecofighter.ecometronome.model.Performance
import net.ecofighter.ecometronome.model.Program
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class MetronomeState(
    val program: Program,
    val isPlaying: Boolean = false,
    val hasFailed: Boolean = false,
)

/**
 * 画面とサービスが共有する、アプリに1つだけのメトロノーム。
 * AAudioの操作は時間がかかることがあるので、専用の制御スレッドで順番に行う。
 */
object Metronome {
    private val control = Executors.newSingleThreadExecutor { Thread(it, "metronome-control") }

    private val _state = MutableStateFlow(MetronomeState(Program.compile(Settings().performance)))
    val state: StateFlow<MetronomeState> = _state.asStateFlow()

    /** 再生中でも呼べる。鳴っている拍の位置は保たれる。 */
    fun load(performance: Performance) {
        val program = Program.compile(performance)
        _state.update { it.copy(program = program) }
        control.execute { send(program) }
    }

    /** 再生はフォアグラウンドサービスが前提なので、PlaybackServiceだけが呼ぶ。 */
    internal fun start(performance: Performance) {
        val program = Program.compile(performance)
        _state.update { it.copy(program = program, isPlaying = true, hasFailed = false) }
        control.execute {
            send(program)
            if (_state.value.isPlaying && !NativeEngine.start(program.firstStep)) fail()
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

    private fun send(program: Program) = NativeEngine.load(
        seconds = DoubleArray(program.steps.size) { program.steps[it].seconds },
        accents = IntArray(program.steps.size) { program.steps[it].accent.ordinal },
        positions = LongArray(program.steps.size) { program.steps[it].position },
    )

    private fun fail() {
        NativeEngine.stop()
        _state.update { it.copy(isPlaying = false, hasFailed = true) }
    }
}
