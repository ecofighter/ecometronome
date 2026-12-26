package dev.ecometronome

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.ecometronome.audio.Metronome
import dev.ecometronome.playback.PlaybackService
import dev.ecometronome.ui.MetronomeScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            MaterialTheme(colorScheme = colors) {
                val state by Metronome.state.collectAsState()
                MetronomeScreen(
                    state = state,
                    onScoreChange = Metronome::setScore,
                    onTogglePlay = { if (state.isPlaying) Metronome.stop() else PlaybackService.start(this) },
                    audibleStep = Metronome::audibleStep,
                )
            }
        }
    }
}
