package net.ecofighter.ecometronome.model

/**
 * [Performance]を時間順に展開したもの。オーディオエンジンにはこれだけを渡す。
 * 拍ごとに長さを持つので、表現を増やすときも[compile]を変えればよく、エンジンの変更は要らない。
 */
class Program private constructor(val performance: Performance, val steps: List<Step>) {

    data class Step(
        val seconds: Double,
        val accent: Accent,
        val partIndex: Int,
        val repeatIndex: Int,
        val beatIndex: Int,
    ) {
        /** 演奏上の位置を、前から順に大きくなる1つの数にしたもの。 */
        val position: Long
            get() = (partIndex.toLong() shl 32) or (repeatIndex.toLong() shl 16) or beatIndex.toLong()
    }

    init {
        // エンジンが表示用の履歴でステップ番号を16bitに詰めているため。
        require(steps.size <= 1 shl 16)
    }

    val firstStep: Int get() = steps.indexOfFirst { it.partIndex == performance.startPart }

    companion object {
        fun compile(performance: Performance) = Program(
            performance,
            buildList {
                for (partIndex in performance.partIndices) {
                    val part = performance.parts[partIndex]
                    repeat(part.repeats) { repeatIndex ->
                        part.accents.forEachIndexed { beatIndex, accent ->
                            add(Step(60.0 / part.bpm, accent, partIndex, repeatIndex, beatIndex))
                        }
                    }
                }
            },
        )
    }
}
