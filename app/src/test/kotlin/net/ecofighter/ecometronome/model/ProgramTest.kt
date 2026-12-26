package net.ecofighter.ecometronome.model

import net.ecofighter.ecometronome.ui.partLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class ProgramTest {
    private val song = listOf(
        Part(bpm = 60, repeats = 2).withBeats(2),
        Part(bpm = 120).withBeats(3),
    )

    @Test
    fun partsPlayInOrderWithTheirOwnMeterAndTempo() {
        val steps = Program.compile(Performance(song)).steps
        assertEquals(listOf(1.0, 1.0, 1.0, 1.0, 0.5, 0.5, 0.5), steps.map { it.seconds })
        assertEquals(listOf(0, 0, 0, 0, 1, 1, 1), steps.map { it.partIndex })
        assertEquals(listOf(0, 0, 1, 1, 0, 0, 0), steps.map { it.repeatIndex })
        assertEquals(listOf(0, 1, 0, 1, 0, 1, 2), steps.map { it.beatIndex })
    }

    @Test
    fun positionsStrictlyIncrease() {
        val positions = Program.compile(Performance(song)).steps.map { it.position }
        assertEquals(positions.distinct().sorted(), positions)
    }

    @Test
    fun loopingPartPlaysOnlyThatPartAtItsOriginalPosition() {
        val whole = Program.compile(Performance(song, startPart = 1))
        val loop = Program.compile(Performance(song, startPart = 1, loopPart = true))
        assertEquals(4, whole.firstStep)
        assertEquals(0, loop.firstStep)
        // 位置が全体再生のときと同じなので、再生中に切り替えても鳴っている拍を保てる。
        assertEquals(whole.steps.filter { it.partIndex == 1 }, loop.steps)
    }

    @Test
    fun largestAllowedSongFitsInProgram() {
        val part = Part(repeats = Part.REPEATS_RANGE.last).withBeats(Part.BEATS_RANGE.last)
        Program.compile(Performance(List(Part.MAX_COUNT) { part }))
    }

    @Test
    fun lastAllowedPartIsNamedZ() = assertEquals("Z", partLabel(Part.MAX_COUNT - 1))

    @Test
    fun changingBeatsKeepsRemainingAccents() {
        val part = Part().withNextAccent(2)
        val (strong, normal) = Accent.STRONG to Accent.NORMAL
        assertEquals(listOf(strong, normal, strong), part.withBeats(3).accents)
        assertEquals(listOf(strong, normal, strong, normal, normal), part.withBeats(5).accents)
    }
}
