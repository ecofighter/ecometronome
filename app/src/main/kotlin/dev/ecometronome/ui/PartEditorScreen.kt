package dev.ecometronome.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.ecometronome.R
import dev.ecometronome.model.Part
import dev.ecometronome.model.Program

/** 曲構成の1パートを編集する。通常のメトロノームと同じ操作に、繰り返し回数と並べ替えを足したもの。 */
@Composable
fun PartEditorScreen(
    parts: List<Part>,
    index: Int,
    favoriteTempos: List<Int>,
    playingStep: State<Program.Step?>,
    onChange: (parts: List<Part>, index: Int) -> Unit,
    onFavoritesChange: (List<Int>) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val part = parts[index]
    val others = parts.filterIndexed { i, _ -> i != index }
    fun place(newPart: Part, target: Int) = onChange(others.take(target) + newPart + others.drop(target), target)

    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onBack) { Text(stringResource(R.string.back)) }
            Text(
                stringResource(R.string.part_title, partLabel(index)),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton({ place(part, index - 1) }, enabled = index > 0) { Text(stringResource(R.string.move_earlier)) }
            TextButton({ place(part, index + 1) }, enabled = index < parts.lastIndex) {
                Text(stringResource(R.string.move_later))
            }
            TextButton(
                onClick = {
                    onChange(others, index.coerceAtMost(others.lastIndex))
                    onBack()
                },
                enabled = others.isNotEmpty(),
            ) { Text(stringResource(R.string.delete)) }
        }
        PartControls(
            part = part,
            favoriteTempos = favoriteTempos,
            isAudible = { beat -> playingStep.value.isAt(index, beat) },
            onPartChange = { place(it, index) },
            onFavoritesChange = onFavoritesChange,
        ) {
            StepperRow(stringResource(R.string.repeats), part.repeats, Part.REPEATS_RANGE) {
                place(part.copy(repeats = it), index)
            }
        }
    }
}
