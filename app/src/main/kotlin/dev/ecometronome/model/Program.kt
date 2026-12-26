package dev.ecometronome.model

/**
 * [Score]を時間順に展開したもの。オーディオエンジンにはこれだけを渡す。
 * 楽譜の表現力を増やすときは[compile]を変えればよく、エンジンの変更は要らない。
 */
class Program private constructor(val steps: List<Step>) {

    data class Step(
        val seconds: Double,
        val accent: Accent,
        val partIndex: Int,
        val barIndex: Int,
        val beatIndex: Int,
    )

    init {
        require(steps.size <= MAX_STEPS) { "ステップ数が上限を超えています: ${steps.size}" }
    }

    companion object {
        /** エンジンが表示用の履歴でステップ番号を16bitに詰めているため。 */
        const val MAX_STEPS = 1 shl 16

        fun compile(score: Score) = Program(
            buildList {
                score.parts.forEachIndexed { partIndex, part ->
                    repeat(part.repeats) {
                        part.bars.forEachIndexed { barIndex, bar ->
                            bar.beats.forEachIndexed { beatIndex, beat ->
                                val length = NoteValue(beat.units, bar.denominator)
                                add(Step(part.tempo.secondsOf(length), beat.accent, partIndex, barIndex, beatIndex))
                            }
                        }
                    }
                }
            },
        )
    }
}
