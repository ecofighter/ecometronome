package net.ecofighter.ecometronome.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import net.ecofighter.ecometronome.R
import net.ecofighter.ecometronome.model.Accent
import net.ecofighter.ecometronome.model.Part
import kotlin.math.roundToInt

private const val BEATS_PER_ROW = 8

/** アクセント、テンポ、拍子の操作。通常のメトロノームと曲構成のパート編集で共通に使う。 */
@Composable
fun PartControls(
    part: Part,
    favoriteTempos: List<Int>,
    isAudible: (beat: Int) -> Boolean,
    onPartChange: (Part) -> Unit,
    onFavoritesChange: (List<Int>) -> Unit,
    modifier: Modifier = Modifier,
    extra: @Composable () -> Unit = {},
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            BeatCells(part.accents, isAudible, onClick = { onPartChange(part.withNextAccent(it)) })
            Text(stringResource(R.string.accents_hint), style = MaterialTheme.typography.bodySmall)
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TempoControls(part) { onPartChange(part.copy(bpm = it)) }
            FavoriteTempos(favoriteTempos, part.bpm, { onPartChange(part.copy(bpm = it)) }, onFavoritesChange)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StepperRow(stringResource(R.string.numerator), part.numerator, Part.NUMERATOR_RANGE) {
                onPartChange(part.withNumerator(it))
            }
            StepperRow(stringResource(R.string.denominator), part.denominator, Part.DENOMINATOR_RANGE) {
                onPartChange(part.copy(denominator = it))
            }
            extra()
        }
    }
}

/** 見出し付きの、1ずつ増減する数値。 */
@Composable
fun StepperRow(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        FilledTonalButton(onClick = { onChange(value - 1) }, enabled = value > range.first) { Text("−") }
        Text(
            "$value",
            style = MaterialTheme.typography.headlineLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(72.dp),
        )
        FilledTonalButton(onClick = { onChange(value + 1) }, enabled = value < range.last) { Text("+") }
    }
}

/**
 * 1小節の拍を並べる。高さは強さを表す。
 * [isAudible]は描画時にだけ読むので、拍が進んでも再コンポーズは起きない。
 */
@Composable
fun BeatCells(accents: List<Accent>, isAudible: (beat: Int) -> Boolean, onClick: ((beat: Int) -> Unit)? = null) {
    val idle = MaterialTheme.colorScheme.secondaryContainer
    val active = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        accents.indices.chunked(BEATS_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { beat ->
                    val accent = accents[beat]
                    Box(
                        Modifier
                            .weight(1f)
                            .height(64.dp)
                            .then(if (onClick != null) Modifier.clickable { onClick(beat) } else Modifier)
                            .semantics { contentDescription = "${beat + 1}: $accent" }
                            .drawBehind {
                                val color = if (isAudible(beat)) active else idle
                                val corner = CornerRadius(8.dp.toPx())
                                if (accent == Accent.MUTE) {
                                    val stroke = 2.dp.toPx()
                                    val dash = floatArrayOf(6.dp.toPx(), 4.dp.toPx())
                                    drawRoundRect(
                                        color,
                                        topLeft = Offset(stroke / 2, stroke / 2),
                                        size = Size(size.width - stroke, size.height - stroke),
                                        cornerRadius = corner,
                                        style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(dash)),
                                    )
                                } else {
                                    val height = if (accent == Accent.STRONG) size.height else size.height / 2
                                    drawRoundRect(color, Offset(0f, size.height - height), Size(size.width, height), corner)
                                }
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun TempoControls(part: Part, onChange: (bpm: Int) -> Unit) {
    val range = Part.BPM_RANGE
    val sliderState = remember { SliderState(trackRange = range.first.toFloat()..range.last.toFloat()) }
    sliderState.value = part.bpm.toFloat()

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${part.bpm}", style = MaterialTheme.typography.displayLarge)
        Text(
            stringResource(R.string.tempo_reference, part.denominator),
            style = MaterialTheme.typography.bodyMedium,
        )
        Slider(
            state = sliderState,
            onValueChange = { value ->
                val bpm = value.roundToInt()
                if (bpm != part.bpm) onChange(bpm)
            },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (delta in listOf(-5, -1, 1, 5)) {
                FilledTonalButton(
                    onClick = { onChange((part.bpm + delta).coerceIn(range)) },
                    modifier = Modifier.weight(1f),
                ) { Text(if (delta > 0) "+$delta" else "−${-delta}") }
            }
        }
    }
}

@Composable
private fun FavoriteTempos(
    tempos: List<Int>,
    current: Int,
    onSelect: (bpm: Int) -> Unit,
    onChange: (List<Int>) -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tempos.forEachIndexed { index, bpm ->
                Surface(
                    shape = shape,
                    color = if (bpm == current) colors.primaryContainer else colors.surfaceContainerHigh,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(shape)
                        .combinedClickable(
                            onLongClickLabel = stringResource(R.string.store_favorite),
                            onLongClick = { onChange(tempos.mapIndexed { i, old -> if (i == index) current else old }) },
                            onClick = { onSelect(bpm) },
                        ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("$bpm", style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
        Text(stringResource(R.string.favorites_hint), style = MaterialTheme.typography.bodySmall)
    }
}
