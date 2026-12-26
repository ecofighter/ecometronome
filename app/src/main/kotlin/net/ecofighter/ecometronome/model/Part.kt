package net.ecofighter.ecometronome.model

import kotlinx.serialization.Serializable

/** 並び順はsequencer.hのAccentと一致させること。 */
@Serializable
enum class Accent {
    MUTE, NORMAL, STRONG;

    fun next(): Accent = when (this) {
        NORMAL -> STRONG
        STRONG -> MUTE
        MUTE -> NORMAL
    }
}

/**
 * 同じ拍数とテンポで1小節を繰り返す区間。
 * [bpm]は[accents]の1つ分の速さ。6/8や7/8のまとまりは[accents]の置き方で表す。
 */
@Serializable
data class Part(
    val accents: List<Accent> = List(4) { if (it == 0) Accent.STRONG else Accent.NORMAL },
    val bpm: Int = 120,
    val repeats: Int = 1,
) {
    init {
        require(accents.size in BEATS_RANGE)
        require(bpm in BPM_RANGE)
        require(repeats in REPEATS_RANGE)
    }

    val beats: Int get() = accents.size

    /** 拍数を変える。残る拍のアクセントは保ち、増えた拍は通常の強さにする。 */
    fun withBeats(value: Int): Part =
        copy(accents = List(value) { accents.getOrElse(it) { Accent.NORMAL } })

    fun withNextAccent(beat: Int): Part =
        copy(accents = accents.mapIndexed { i, accent -> if (i == beat) accent.next() else accent })

    companion object {
        val BEATS_RANGE = 1..16
        val BPM_RANGE = 30..300
        val REPEATS_RANGE = 1..99

        /** 1曲に並べられる数。AからZまでの名前が付く。 */
        const val MAX_COUNT = 26
    }
}

/** [startPart]から始め、[loopPart]ならそのパートだけを、そうでなければ全体を繰り返す演奏。 */
data class Performance(val parts: List<Part>, val startPart: Int = 0, val loopPart: Boolean = false) {
    init {
        require(startPart in parts.indices)
    }

    /** 演奏するパートの番号。 */
    val partIndices: IntRange get() = if (loopPart) startPart..startPart else parts.indices
}
