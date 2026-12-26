package net.ecofighter.ecometronome.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import net.ecofighter.ecometronome.R
import net.ecofighter.ecometronome.model.Part
import net.ecofighter.ecometronome.model.Program
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

private val ROW_SPACING = 8.dp
private val DUPLICATE_SWIPE = 96.dp
private val DRAG_SCROLL_PER_SECOND = 800.dp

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
    onDuplicate: (Int) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 拍ごとではなく、パートや回数が変わったときだけ再コンポーズする。
    val playingPart by remember { derivedStateOf { playingStep.value?.partIndex } }
    val playingRepeat by remember { derivedStateOf { playingStep.value?.repeatIndex } }
    // 並べ替え中の行と、つまみを動かした距離。離すまで並びは変えず、見た目だけをずらす。
    var dragged by remember { mutableStateOf<Int?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableIntStateOf(0) }
    val spacing = with(LocalDensity.current) { ROW_SPACING.toPx() }
    // 高さはレイアウト後に決まるので、コルーチンの中からも最新の値を読めるようにする。
    val pitch by remember(spacing) { derivedStateOf { rowHeight + spacing } }
    val scroll = rememberScrollState()
    /** つまんだ行を実際に描く位置のずれ。指が一覧の外に出ても、行は端に見えたままにする。 */
    fun shownOffset(from: Int): Float = (from * pitch + dragOffset)
        .coerceAtMost((scroll.value + scroll.viewportSize - rowHeight).toFloat())
        .coerceAtLeast(scroll.value.toFloat()) - from * pitch
    fun targetOf(from: Int) = (from + (shownOffset(from) / pitch).roundToInt()).coerceIn(parts.indices)

    val shown = playingPart?.takeIf { it in parts.indices } ?: selected

    /** 行が見切れているときだけ、中央に来る位置を返す。 */
    fun scrollToReveal(index: Int): Int? {
        val top = index * pitch
        val isVisible = top >= scroll.value && top + rowHeight <= scroll.value + scroll.viewportSize
        return if (isVisible) null else (top - (scroll.viewportSize - rowHeight) / 2).roundToInt()
    }
    // 開いたときや編集から戻ったときは、選択中のパートを見せる。高さは最初のレイアウトで決まる。
    LaunchedEffect(Unit) {
        snapshotFlow { rowHeight > 0 && scroll.viewportSize > 0 }.first { it }
        scrollToReveal(shown)?.let { scroll.scrollTo(it) }
    }
    // 再生が次のパートに進んだら追いかける。
    LaunchedEffect(playingPart) {
        if (playingPart != null && dragged == null) scrollToReveal(shown)?.let { scroll.animateScrollTo(it) }
    }
    // 並べ替え中の行が一覧の端からはみ出ている間、はみ出た量に応じた速さで送る。
    val maxSpeed = with(LocalDensity.current) { DRAG_SCROLL_PER_SECOND.toPx() }
    LaunchedEffect(dragged) {
        val from = dragged ?: return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val top = from * pitch + dragOffset - scroll.value
            val overflow = minOf(top, 0f) + maxOf(top + rowHeight - scroll.viewportSize, 0f)
            val speed = (overflow / rowHeight).coerceIn(-1f, 1f) * maxSpeed
            // 一覧が動いた分だけ行をずらし、指の下に留める。
            dragOffset += scroll.dispatchRawDelta(speed * (now - last) / 1e9f)
            last = now
        }
    }

    Column(modifier.padding(horizontal = 24.dp, vertical = 16.dp), Arrangement.spacedBy(16.dp)) {
        BeatCells(parts[shown].accents, isAudible = { beat -> playingStep.value.isAt(shown, beat) })
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(false to R.string.loop_song, true to R.string.loop_part).forEachIndexed { i, (value, label) ->
                SegmentedButton(
                    selected = value == loopPart,
                    onClick = { onLoopPartChange(value, shown) },
                    shape = SegmentedButtonDefaults.itemShape(i, 2),
                ) { Text(stringResource(label)) }
            }
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(ROW_SPACING),
        ) {
            parts.forEachIndexed { index, part ->
                val from = dragged
                val gap = when {
                    from == null || index == from -> 0f
                    index in from..targetOf(from) -> -pitch
                    index in targetOf(from)..from -> pitch
                    else -> 0f
                }
                // 離した瞬間は、並びの変更と同時に元の位置へ戻す必要があるので動かさない。
                val gapOffset by animateFloatAsState(gap, if (from == null) snap() else spring())
                PartRow(
                    index = index,
                    part = part,
                    isCurrent = index == shown,
                    playingRepeat = playingRepeat.takeIf { index == playingPart },
                    onClick = { onSelect(index) },
                    onEdit = { onEdit(index) },
                    onDuplicate = { onDuplicate(index) }.takeIf { parts.size < Part.MAX_COUNT },
                    handle = Modifier.draggable(
                        state = rememberDraggableState { dragOffset += it },
                        orientation = Orientation.Vertical,
                        onDragStarted = {
                            dragOffset = 0f
                            dragged = index
                        },
                        onDragStopped = {
                            val to = targetOf(index)
                            dragged = null
                            if (to != index) onMove(index, to)
                        },
                    ),
                    modifier = Modifier
                        .onSizeChanged { rowHeight = it.height }
                        .zIndex(if (index == from) 1f else 0f)
                        .graphicsLayer { translationY = if (index == dragged) shownOffset(index) else gapOffset },
                )
            }
            OutlinedButton(onAdd, Modifier.fillMaxWidth(), enabled = parts.size < Part.MAX_COUNT) {
                Text(stringResource(R.string.add_part))
            }
            Text(stringResource(R.string.parts_hint), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** 右にスワイプすると[onDuplicate]を呼ぶ。[handle]は並べ替えのつまみに付ける。 */
@Composable
private fun PartRow(
    index: Int,
    part: Part,
    isCurrent: Boolean,
    playingRepeat: Int?,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: (() -> Unit)?,
    handle: Modifier,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var swipe by remember { mutableFloatStateOf(0f) }
    val threshold = with(LocalDensity.current) { DUPLICATE_SWIPE.toPx() }

    Box(modifier) {
        if (swipe > 0f) {
            Text(
                stringResource(R.string.duplicate),
                color = if (swipe >= threshold) colors.primary else colors.outline,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 24.dp),
            )
        }
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (isCurrent) colors.primaryContainer else colors.surfaceContainerHigh,
            ),
            modifier = Modifier
                .graphicsLayer { translationX = swipe }
                .draggable(
                    state = rememberDraggableState { swipe = (swipe + it).coerceIn(0f, threshold) },
                    orientation = Orientation.Horizontal,
                    enabled = onDuplicate != null,
                    onDragStopped = {
                        if (swipe >= threshold) onDuplicate?.invoke()
                        animate(swipe, 0f) { value, _ -> swipe = value }
                    },
                ),
        ) {
            Row(
                modifier = Modifier.clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(R.drawable.ic_drag_handle),
                    contentDescription = stringResource(R.string.reorder),
                    modifier = handle.padding(12.dp),
                )
                Text(partLabel(index), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.part_summary, part.beats, part.bpm),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                )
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
}
