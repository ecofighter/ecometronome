package dev.ecometronome.model

/** 並び順はsequencer.hのAccentと一致させること。 */
enum class Accent {
    MUTE, NORMAL, STRONG;

    fun next(): Accent = when (this) {
        NORMAL -> STRONG
        STRONG -> MUTE
        MUTE -> NORMAL
    }
}

/** 全音符を1とした音価。付点4分音符なら NoteValue(3, 8)。 */
data class NoteValue(val numerator: Int, val denominator: Int) {
    init {
        require(numerator > 0 && denominator > 0)
    }

    val wholeNotes: Double get() = numerator.toDouble() / denominator
}

/** [reference]の音符が1分間に[bpm]回入る速さ。 */
data class Tempo(val bpm: Int, val reference: NoteValue) {
    init {
        require(bpm in BPM_RANGE)
    }

    fun secondsOf(note: NoteValue): Double = 60.0 / bpm * note.wholeNotes / reference.wholeNotes

    companion object {
        val BPM_RANGE = 30..300
    }
}

/** 1回のクリック。[units]は小節の分母の音符いくつ分の長さか。 */
data class Beat(val accent: Accent, val units: Int = 1) {
    init {
        require(units > 0)
    }
}

/**
 * 小節。拍ごとに長さを持つので、変拍子や複合拍子も同じ形で表せる。
 * - 4/4: units = 1,1,1,1 / denominator = 4
 * - 7/8 (2+2+3): units = 2,2,3 / denominator = 8
 * - 6/8を2拍で: units = 3,3 / denominator = 8
 */
data class Bar(val beats: List<Beat>, val denominator: Int) {
    init {
        require(beats.isNotEmpty())
        require(denominator > 0)
    }

    val numerator: Int get() = beats.sumOf { it.units }

    companion object {
        /** 分母の音符1つを1拍とし、先頭にアクセントを置いた小節。 */
        fun simple(numerator: Int, denominator: Int) = Bar(
            beats = List(numerator) { Beat(if (it == 0) Accent.STRONG else Accent.NORMAL) },
            denominator = denominator,
        )
    }
}

/** 同じテンポで[bars]を[repeats]回繰り返す区間。barsを複数にすれば4/4+3/4のような交替も表せる。 */
data class Part(val bars: List<Bar>, val tempo: Tempo, val repeats: Int = 1) {
    init {
        require(bars.isNotEmpty())
        require(repeats > 0)
    }
}

/** 全体。末尾まで進んだら先頭に戻る。 */
data class Score(val parts: List<Part>) {
    init {
        require(parts.isNotEmpty())
    }
}
