package dev.ecometronome.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.ecometronome.R
import dev.ecometronome.audio.MetronomeState
import dev.ecometronome.model.Accent
import dev.ecometronome.model.Bar
import dev.ecometronome.model.Beat
import dev.ecometronome.model.NoteValue
import dev.ecometronome.model.Part
import dev.ecometronome.model.Score
import dev.ecometronome.model.Tempo
import kotlin.math.roundToInt

private val NUMERATORS = 1..16
private val DENOMINATORS = listOf(2, 4, 8, 16)
private const val BEATS_PER_ROW = 8

/** いまは1パート・1小節の楽譜だけを編集する。モデルは複数パートに対応済み。 */
@Composable
fun MetronomeScreen(
    state: MetronomeState,
    onScoreChange: (Score) -> Unit,
    onTogglePlay: () -> Unit,
    audibleStep: (nowNanos: Long) -> Int,
) {
    val part = state.score.parts.first()
    val bar = part.bars.first()
    fun edit(newPart: Part) = onScoreChange(Score(listOf(newPart)))

    // 音の側が記録した発音時刻を毎フレーム読むだけ。描画が遅れても音には影響しない。
    var step by remember { mutableIntStateOf(-1) }
    LaunchedEffect(state.isPlaying) {
        step = -1
        while (state.isPlaying) withFrameNanos { step = audibleStep(it) }
    }
    val program by rememberUpdatedState(state.program)

    Surface(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            TempoSection(part.tempo) { edit(part.copy(tempo = it)) }
            MeterSection(bar) { newBar ->
                // 画面では常に分母の音符をテンポの基準にする。
                val tempo = part.tempo.copy(reference = NoteValue(1, newBar.denominator))
                edit(part.copy(bars = listOf(newBar), tempo = tempo))
            }
            AccentSection(
                beats = bar.beats,
                isAudible = { index -> program.steps.getOrNull(step)?.beatIndex == index },
                onChange = { edit(part.copy(bars = listOf(bar.copy(beats = it)))) },
            )
            Button(onClick = onTogglePlay, modifier = Modifier.fillMaxWidth().height(72.dp)) {
                Text(
                    stringResource(if (state.isPlaying) R.string.stop else R.string.start),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            if (state.hasFailed) {
                Text(stringResource(R.string.playback_failed), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun TempoSection(tempo: Tempo, onChange: (Tempo) -> Unit) {
    fun set(bpm: Int) = onChange(tempo.copy(bpm = bpm.coerceIn(Tempo.BPM_RANGE)))
    val sliderState = remember {
        SliderState(trackRange = Tempo.BPM_RANGE.first.toFloat()..Tempo.BPM_RANGE.last.toFloat())
    }
    sliderState.value = tempo.bpm.toFloat()

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        SectionTitle(stringResource(R.string.tempo))
        Text("${tempo.bpm}", style = MaterialTheme.typography.displayLarge)
        Text(
            stringResource(R.string.tempo_reference, tempo.reference.denominator),
            style = MaterialTheme.typography.bodyMedium,
        )
        Slider(
            state = sliderState,
            onValueChange = { value ->
                val bpm = value.roundToInt()
                if (bpm != tempo.bpm) set(bpm)
            },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (delta in listOf(-5, -1, 1, 5)) {
                FilledTonalButton(onClick = { set(tempo.bpm + delta) }, modifier = Modifier.weight(1f)) {
                    Text(if (delta > 0) "+$delta" else "−${-delta}")
                }
            }
        }
    }
}

@Composable
private fun MeterSection(bar: Bar, onChange: (Bar) -> Unit) {
    fun resize(count: Int) = onChange(
        bar.copy(beats = List(count) { bar.beats.getOrNull(it) ?: Beat(Accent.NORMAL) }),
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(stringResource(R.string.meter))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = { resize(bar.beats.size - 1) },
                enabled = bar.beats.size > NUMERATORS.first,
            ) { Text("−") }
            Text("${bar.numerator} / ${bar.denominator}", style = MaterialTheme.typography.headlineLarge)
            FilledTonalButton(
                onClick = { resize(bar.beats.size + 1) },
                enabled = bar.beats.size < NUMERATORS.last,
            ) { Text("+") }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            DENOMINATORS.forEachIndexed { index, denominator ->
                SegmentedButton(
                    selected = denominator == bar.denominator,
                    onClick = { onChange(bar.copy(denominator = denominator)) },
                    shape = SegmentedButtonDefaults.itemShape(index, DENOMINATORS.size),
                ) { Text("/ $denominator") }
            }
        }
    }
}

@Composable
private fun AccentSection(beats: List<Beat>, isAudible: (Int) -> Boolean, onChange: (List<Beat>) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(stringResource(R.string.accents))
        beats.indices.chunked(BEATS_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { index ->
                    BeatCell(
                        number = index + 1,
                        accent = beats[index].accent,
                        isAudible = { isAudible(index) },
                        onClick = {
                            onChange(beats.mapIndexed { i, b -> if (i == index) b.copy(accent = b.accent.next()) else b })
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Text(stringResource(R.string.accents_hint), style = MaterialTheme.typography.bodySmall)
    }
}

/** 棒の高さで強さを表す。[isAudible]は描画時にだけ読むので、拍が進んでも再コンポーズは起きない。 */
@Composable
private fun BeatCell(
    number: Int,
    accent: Accent,
    isAudible: () -> Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val idle = MaterialTheme.colorScheme.secondaryContainer
    val active = MaterialTheme.colorScheme.primary
    Canvas(
        modifier
            .height(72.dp)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "$number: $accent" },
    ) {
        val color = if (isAudible()) active else idle
        val corner = CornerRadius(8.dp.toPx())
        if (accent == Accent.MUTE) {
            val stroke = 2.dp.toPx()
            drawRoundRect(
                color,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(size.width - stroke, size.height - stroke),
                cornerRadius = corner,
                style = Stroke(stroke),
            )
        } else {
            val height = if (accent == Accent.STRONG) size.height else size.height / 2
            drawRoundRect(color, Offset(0f, size.height - height), Size(size.width, height), corner)
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth())
}
