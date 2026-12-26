package net.ecofighter.ecometronome.data

import androidx.datastore.core.CorruptionException
import net.ecofighter.ecometronome.model.Accent
import net.ecofighter.ecometronome.model.Part
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SettingsSerializerTest {
    private fun read(json: String) = runBlocking { SettingsSerializer.readFrom(json.byteInputStream()) }

    @Test
    fun everythingSurvivesRoundTrip() {
        val settings = Settings(
            mode = Mode.SONG,
            metronome = Part(bpm = 77).withBeats(6),
            song = listOf(Part(bpm = 200, repeats = 8), Part(listOf(Accent.MUTE), bpm = 30, repeats = 30)),
            selectedPart = 1,
            loopPart = true,
            favoriteTempos = listOf(40, 80, 132, 300),
            keepScreenOn = false,
        )
        val out = ByteArrayOutputStream()
        runBlocking { SettingsSerializer.writeTo(settings, out) }
        assertEquals(settings, read(out.toString(Charsets.UTF_8)))
    }

    @Test
    fun missingFieldsUseDefaults() = assertEquals(Settings(), read("{}"))

    @Test
    fun unknownFieldsAreIgnored() =
        assertEquals(Settings(metronome = Part(bpm = 77)), read("""{"metronome":{"denominator":8,"bpm":77}}"""))

    @Test
    fun brokenOrInvalidDataIsReportedAsCorruption() {
        for (json in listOf("", "{", """{"selectedPart":1}""", """{"favoriteTempos":[60]}""", """{"favoriteTempos":[60,90,120,9999]}""")) {
            assertThrows(json, CorruptionException::class.java) { read(json) }
        }
    }
}
