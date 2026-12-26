package net.ecofighter.ecometronome.ui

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
import net.ecofighter.ecometronome.R
import net.ecofighter.ecometronome.model.Part
import net.ecofighter.ecometronome.model.Program

/** 曲構成の1パートを編集する。通常のメトロノームと同じ操作に、繰り返し回数を足したもの。 */
@Composable
fun PartEditorScreen(
    part: Part,
    index: Int,
    favoriteTempos: List<Int>,
    playingStep: State<Program.Step?>,
    onPartChange: (Part) -> Unit,
    onFavoritesChange: (List<Int>) -> Unit,
    onDelete: (() -> Unit)?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onBack) { Text(stringResource(R.string.back)) }
            Text(
                stringResource(R.string.part_title, partLabel(index)),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onDelete?.invoke() }, enabled = onDelete != null) {
                Text(stringResource(R.string.delete))
            }
        }
        PartControls(
            part = part,
            favoriteTempos = favoriteTempos,
            isAudible = { beat -> playingStep.value.isAt(index, beat) },
            onPartChange = onPartChange,
            onFavoritesChange = onFavoritesChange,
        ) {
            StepperRow(stringResource(R.string.repeats), part.repeats, Part.REPEATS_RANGE) {
                onPartChange(part.copy(repeats = it))
            }
        }
    }
}
