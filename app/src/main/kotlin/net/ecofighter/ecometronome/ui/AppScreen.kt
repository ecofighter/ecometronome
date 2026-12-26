package net.ecofighter.ecometronome.ui

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import net.ecofighter.ecometronome.R
import net.ecofighter.ecometronome.audio.MetronomeState
import net.ecofighter.ecometronome.data.Mode
import net.ecofighter.ecometronome.data.Settings
import net.ecofighter.ecometronome.model.Program

@Composable
fun AppScreen(
    settings: Settings?,
    state: MetronomeState,
    onUpdate: ((Settings) -> Settings) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    audibleStep: (nowNanos: Long) -> Int,
) {
    KeepScreenOn(settings?.keepScreenOn == true && state.isPlaying)
    Surface(Modifier.fillMaxSize()) {
        // 読み込みは一瞬で終わる。初期値を見せてから切り替わるのを避けるため、それまでは何も出さない。
        if (settings == null) return@Surface

        val playingStep = rememberPlayingStep(state, audibleStep)
        val isSong = settings.mode == Mode.SONG
        // 編集するのは常に選択中のパート。
        var isEditing by rememberSaveable { mutableStateOf(false) }

        BackHandler(enabled = isSong && isEditing) { isEditing = false }

        val onFavoritesChange = { tempos: List<Int> -> onUpdate { it.copy(favoriteTempos = tempos) } }

        Column(Modifier.safeDrawingPadding()) {
            val content = Modifier.weight(1f)
            if (isSong && isEditing) {
                PartEditorScreen(
                    part = settings.song[settings.selectedPart],
                    index = settings.selectedPart,
                    favoriteTempos = settings.favoriteTempos,
                    playingStep = playingStep,
                    onPartChange = { part ->
                        onUpdate { s -> s.copy(song = s.song.mapIndexed { i, old -> if (i == s.selectedPart) part else old }) }
                    },
                    onFavoritesChange = onFavoritesChange,
                    onDelete = if (settings.song.size > 1) {
                        {
                            isEditing = false
                            onUpdate { it.withSelectedPartDeleted() }
                        }
                    } else {
                        null
                    },
                    onBack = { isEditing = false },
                    modifier = content,
                )
            } else {
                ModeTabs(settings.mode) { mode ->
                    // 鳴らす対象が変わるので、画面の切り替えでは必ず止める。
                    onStop()
                    onUpdate { it.copy(mode = mode) }
                }
                when (settings.mode) {
                    Mode.METRONOME -> PartControls(
                        part = settings.metronome,
                        favoriteTempos = settings.favoriteTempos,
                        isAudible = { beat -> playingStep.value.isAt(partIndex = 0, beat) },
                        onPartChange = { part -> onUpdate { it.copy(metronome = part) } },
                        onFavoritesChange = onFavoritesChange,
                        modifier = content,
                    )
                    Mode.SONG -> SongScreen(
                        parts = settings.song,
                        selected = settings.selectedPart,
                        loopPart = settings.loopPart,
                        playingStep = playingStep,
                        onLoopPartChange = { loopPart, shownPart ->
                            // 再生中に切り替えたら、いま鳴っているパートをループの対象にする。
                            onUpdate { it.copy(loopPart = loopPart, selectedPart = shownPart) }
                        },
                        onSelect = { index ->
                            onUpdate { it.copy(selectedPart = index) }
                            // 再生中に選んだら、そのパートの頭から始め直す。
                            if (state.isPlaying) onStart()
                        },
                        onEdit = { index ->
                            onUpdate { it.copy(selectedPart = index) }
                            isEditing = true
                        },
                        onDuplicate = { index -> onUpdate { it.withPartDuplicated(index) } },
                        onMove = { from, to -> onUpdate { it.withPartMoved(from, to) } },
                        onAdd = {
                            onUpdate {
                                it.copy(song = it.song + it.song.last(), selectedPart = it.song.size)
                            }
                            isEditing = true
                        },
                        modifier = content,
                    )
                }
                KeepScreenOnRow(settings.keepScreenOn) { value -> onUpdate { it.copy(keepScreenOn = value) } }
            }
            if (state.hasFailed) {
                Text(
                    stringResource(R.string.playback_failed),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
            Button(
                onClick = { if (state.isPlaying) onStop() else onStart() },
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp).fillMaxWidth().height(64.dp),
            ) {
                Text(
                    when {
                        state.isPlaying -> stringResource(R.string.stop)
                        isSong -> stringResource(
                            if (settings.loopPart) R.string.start_loop else R.string.start_from,
                            partLabel(settings.selectedPart),
                        )
                        else -> stringResource(R.string.start)
                    },
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        }
    }
}

@Composable
private fun ModeTabs(mode: Mode, onSelect: (Mode) -> Unit) {
    PrimaryTabRow(selectedTabIndex = mode.ordinal) {
        Mode.entries.forEach {
            Tab(
                selected = it == mode,
                onClick = { if (it != mode) onSelect(it) },
                text = {
                    Text(stringResource(if (it == Mode.METRONOME) R.string.mode_metronome else R.string.mode_song))
                },
            )
        }
    }
}

/**
 * [enabled]で、かつ画面が見えている間、消灯させない。
 * Modifier.keepScreenOn()は、再生を止めても解除が端末に伝わらなかったので使わない。
 */
@Composable
private fun KeepScreenOn(enabled: Boolean) {
    val window = LocalActivity.current?.window ?: return
    LaunchedEffect(window, enabled) {
        val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (enabled) window.addFlags(flag) else window.clearFlags(flag)
    }
}

@Composable
private fun KeepScreenOnRow(checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 24.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.keep_screen_on), Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}

/**
 * いまスピーカーから出ているステップ。
 * 音の側が記録した発音時刻を毎フレーム読むだけなので、描画が遅れても音には影響しない。
 */
@Composable
private fun rememberPlayingStep(
    state: MetronomeState,
    audibleStep: (nowNanos: Long) -> Int,
): State<Program.Step?> {
    val program by rememberUpdatedState(state.program)
    val step = remember { mutableStateOf<Program.Step?>(null) }
    LaunchedEffect(state.isPlaying) {
        step.value = null
        while (state.isPlaying) withFrameNanos { step.value = program.steps.getOrNull(audibleStep(it)) }
    }
    return step
}
