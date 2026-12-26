package dev.ecometronome.data

import dev.ecometronome.model.Part
import dev.ecometronome.model.Performance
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
}
