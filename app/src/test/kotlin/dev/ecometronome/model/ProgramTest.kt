package dev.ecometronome.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgramTest {
    private val quarter = NoteValue(1, 4)
    private val normal = Accent.NORMAL

    private fun secondsOf(vararg parts: Part) =
        Program.compile(Score(parts.toList())).steps.map { it.seconds }

    private fun assertSeconds(expected: List<Double>, actual: List<Double>) {
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (e, a) -> assertEquals(e, a, 1e-12) }
    }

    @Test
    fun simpleMeterHasAccentOnFirstBeat() {
        val steps = Program.compile(Score(listOf(Part(listOf(Bar.simple(3, 4)), Tempo(120, quarter))))).steps
        assertEquals(listOf(Accent.STRONG, normal, normal), steps.map { it.accent })
        assertSeconds(listOf(0.5, 0.5, 0.5), steps.map { it.seconds })
    }

    @Test
    fun irregularMeterKeepsGroupLengths() {
        val sevenEight = Bar(listOf(Beat(Accent.STRONG, 2), Beat(normal, 2), Beat(normal, 3)), 8)
        assertEquals(7, sevenEight.numerator)
        assertSeconds(listOf(0.5, 0.5, 0.75), secondsOf(Part(listOf(sevenEight), Tempo(120, quarter))))
    }

    @Test
    fun compoundMeterUsesDottedReference() {
        val sixEight = Bar(listOf(Beat(Accent.STRONG, 3), Beat(normal, 3)), 8)
        assertSeconds(listOf(1.0, 1.0), secondsOf(Part(listOf(sixEight), Tempo(60, NoteValue(3, 8)))))
    }

    @Test
    fun partsChangeMeterAndTempo() {
        val program = Program.compile(
            Score(
                listOf(
                    Part(listOf(Bar.simple(2, 4)), Tempo(60, quarter), repeats = 2),
                    Part(listOf(Bar.simple(1, 4), Bar.simple(2, 4)), Tempo(120, quarter)),
                ),
            ),
        )
        assertSeconds(listOf(1.0, 1.0, 1.0, 1.0, 0.5, 0.5, 0.5), program.steps.map { it.seconds })
        assertEquals(listOf(0, 0, 0, 0, 1, 1, 1), program.steps.map { it.partIndex })
        assertEquals(listOf(0, 0, 0, 0, 0, 1, 1), program.steps.map { it.barIndex })
    }
}
