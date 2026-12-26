package net.ecofighter.ecometronome.data

import net.ecofighter.ecometronome.model.Part
import net.ecofighter.ecometronome.model.Performance
import kotlinx.serialization.Serializable

@Serializable
enum class Mode { METRONOME, SONG }

/** 次回の起動時に復元するもの。通常のメトロノームと曲構成は互いに影響しない。 */
@Serializable
data class Settings(
    val mode: Mode = Mode.METRONOME,
    val metronome: Part = Part(),
    val song: List<Part> = listOf(Part(repeats = 4)),
    /** 曲構成で選んでいるパート。ここから再生を始める。 */
    val selectedPart: Int = 0,
    /** trueなら[selectedPart]だけを、falseなら曲全体を繰り返す。 */
    val loopPart: Boolean = false,
    val favoriteTempos: List<Int> = listOf(60, 90, 120, 160),
    /** 再生中にアプリが前面にある間、画面を消灯させない。 */
    val keepScreenOn: Boolean = true,
) {
    init {
        require(song.size in 1..Part.MAX_COUNT)
        require(selectedPart in song.indices)
        require(favoriteTempos.size == 4)
        require(favoriteTempos.all { it in Part.BPM_RANGE })
    }

    /** いま開いている画面で鳴らす内容。 */
    val performance: Performance
        get() = when (mode) {
            Mode.METRONOME -> Performance(listOf(metronome))
            Mode.SONG -> Performance(song, selectedPart, loopPart)
        }

    /** すぐ後ろに複製する。選択は元のパートに付いたままにする。 */
    fun withPartDuplicated(index: Int): Settings = rearranged(song.indices.flatMap { if (it == index) listOf(it, it) else listOf(it) })

    /** 並べ替える。選択は元のパートに付いて動く。 */
    fun withPartMoved(from: Int, to: Int): Settings =
        rearranged((song.indices - from).toMutableList().apply { add(to, from) })

    /** 選択中のパートを消す。選択は、その位置に来たパート（なければ末尾）に移る。 */
    fun withSelectedPartDeleted(): Settings {
        val rest = song.filterIndexed { i, _ -> i != selectedPart }
        return copy(song = rest, selectedPart = selectedPart.coerceAtMost(rest.lastIndex))
    }

    /** [order]は、新しい並びの各位置に置く、いまのパートの番号。 */
    private fun rearranged(order: List<Int>): Settings =
        copy(song = order.map { song[it] }, selectedPart = order.indexOf(selectedPart))
}
