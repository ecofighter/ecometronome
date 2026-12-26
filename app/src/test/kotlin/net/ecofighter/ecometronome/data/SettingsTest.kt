package net.ecofighter.ecometronome.data

import net.ecofighter.ecometronome.model.Part
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsTest {
    // BPMでパートを見分ける。選択中は101。
    private val settings = Settings(song = listOf(100, 101, 102).map { Part(bpm = it) }, selectedPart = 1)

    private fun check(expected: List<Int>, selected: Int, actual: Settings) {
        assertEquals(expected, actual.song.map { it.bpm })
        assertEquals(selected, actual.song[actual.selectedPart].bpm)
    }

    @Test
    fun duplicatingInsertsCopyAfterOriginal() {
        check(listOf(100, 100, 101, 102), 101, settings.withPartDuplicated(0))
        check(listOf(100, 101, 101, 102), 101, settings.withPartDuplicated(1))
        assertEquals(1, settings.withPartDuplicated(1).selectedPart)
    }

    @Test
    fun movingKeepsSelectionOnSamePart() {
        check(listOf(101, 102, 100), 101, settings.withPartMoved(0, 2))
        check(listOf(102, 100, 101), 101, settings.withPartMoved(2, 0))
        check(listOf(101, 100, 102), 101, settings.withPartMoved(1, 0))
    }

    @Test
    fun deletingSelectsPartAtSamePositionOrLast() {
        check(listOf(100, 102), 102, settings.withSelectedPartDeleted())
        check(listOf(100, 101), 101, settings.copy(selectedPart = 2).withSelectedPartDeleted())
    }
}
