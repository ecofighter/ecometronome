package dev.ecometronome

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ecometronome.audio.Metronome
import dev.ecometronome.playback.PlaybackService
import dev.ecometronome.ui.AppScreen

class MainActivity : ComponentActivity() {
    private val repository get() = (application as App).settings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            MaterialTheme(colorScheme = colors) {
                val settings by repository.settings.collectAsStateWithLifecycle()
                val state by Metronome.state.collectAsStateWithLifecycle()
                AppScreen(
                    settings = settings,
                    state = state,
                    onUpdate = repository::update,
                    onStart = { PlaybackService.start(this) },
                    onStop = Metronome::stop,
                    audibleStep = Metronome::audibleStep,
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        repository.flush()
    }
}
