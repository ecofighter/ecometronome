package dev.ecometronome.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.ecometronome.R
import dev.ecometronome.model.Part
import dev.ecometronome.model.Program

fun partLabel(index: Int): String = ('A' + index).toString()

fun Program.Step?.isAt(partIndex: Int, beatIndex: Int): Boolean =
    this != null && this.partIndex == partIndex && this.beatIndex == beatIndex

/** 曲構成の再生画面。上に演奏中（停止中は選択中）のパートの拍、下に全体の並びを出す。 */
@Composable
fun SongScreen(
    parts: List<Part>,
    selected: Int,
    loopPart: Boolean,
    playingStep: State<Program.Step?>,
    onLoopPartChange: (loopPart: Boolean, shownPart: Int) -> Unit,
    onSelect: (Int) -> Unit,
    onEdit: (Int) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 拍ごとではなく、パートや回数が変わったときだけ再コンポーズする。
    val playingPart by remember { derivedStateOf { playingStep.value?.partIndex } }
    val playingRepeat by remember { derivedStateOf { playingStep.value?.repeatIndex } }
    val shown = playingPart?.takeIf { it in parts.indices } ?: selected

    Column(modifier.padding(horizontal = 24.dp, vertical = 16.dp), Arrangement.spacedBy(16.dp)) {
        BeatCells(parts[shown].accents, isAudible = { beat -> playingStep.value.isAt(shown, beat) })
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(false to R.string.play_all, true to R.string.loop_part).forEachIndexed { i, (value, label) ->
                SegmentedButton(
                    selected = value == loopPart,
                    onClick = { onLoopPartChange(value, shown) },
                    shape = SegmentedButtonDefaults.itemShape(i, 2),
                ) { Text(stringResource(label)) }
            }
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            parts.forEachIndexed { index, part ->
                PartRow(
                    index = index,
                    part = part,
                    isCurrent = index == shown,
                    playingRepeat = playingRepeat.takeIf { index == playingPart },
                    onClick = { onSelect(index) },
                    onEdit = { onEdit(index) },
                )
            }
            OutlinedButton(onAdd, Modifier.fillMaxWidth(), enabled = parts.size < Part.MAX_COUNT) {
                Text(stringResource(R.string.add_part))
            }
        }
    }
}

@Composable
private fun PartRow(
    index: Int,
    part: Part,
    isCurrent: Boolean,
    playingRepeat: Int?,
    onClick: () -> Unit,
    onEdit: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrent) colors.primaryContainer else colors.surfaceContainerHigh,
        ),
    ) {
        Row(
            modifier = Modifier.clickable(onClick = onClick).padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(partLabel(index), style = MaterialTheme.typography.titleLarge)
            Column(Modifier.weight(1f)) {
                Text("${part.numerator}/${part.denominator}", style = MaterialTheme.typography.titleMedium)
                Text("${part.bpm} BPM", style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                if (playingRepeat != null) "${playingRepeat + 1} / ${part.repeats}" else "×${part.repeats}",
                style = MaterialTheme.typography.titleLarge,
            )
            TextButton(onEdit, colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)) {
                Text(stringResource(R.string.edit))
            }
        }
    }
}
