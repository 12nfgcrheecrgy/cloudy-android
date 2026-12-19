package moe.cloudy.android.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.cloudy.android.data.store.Settings
import moe.cloudy.android.lyrics.Line
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/**
 * 歌词舞台: the lyric lines the desktop's 律动 offers, now as a shared
 * renderer for the player page and the floating words. Each style changes
 * how the current line is drawn; all of them honour 跟唱高亮/整行亮起, the
 * motion setting and the animation intensity.
 */
@Composable
fun StageLyrics(
    lines: List<Line>,
    positionMs: Long,
    settings: Settings,
    modifier: Modifier = Modifier,
) {
    if (lines.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text("暂无歌词", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val listState = rememberLazyListState()
    val current = remember(lines, positionMs) { lines.indexOfLast { it.atMs <= positionMs } }
    var positioned by remember(lines) { mutableStateOf(false) }
    LaunchedEffect(lines, current) {
        val target = (current - 3).coerceAtLeast(0)
        // The first time the lyrics are shown, start at the sung line at once
        // instead of scrolling down from the song's opening.
        if (positioned) listState.animateScrollToItem(target) else listState.scrollToItem(target)
        positioned = true
    }
    val motion = settings.motion != "off" && !settings.powerSave
    val intensity = when (settings.stageIntensity) {
        "calm" -> 0.5f
        "chaos" -> 1.35f
        else -> 1f
    }
    Box(modifier = modifier.fillMaxWidth()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
        ) {
            itemsIndexed(lines, key = { i, l -> "${l.atMs}_$i" }) { index, line ->
                val isCurrent = index == current
                val isSung = index < current
                StageLine(
                    line = line,
                    positionMs = positionMs,
                    isCurrent = isCurrent,
                    isSung = isSung,
                    settings = settings,
                    intensity = intensity,
                    motion = motion,
                )
            }
        }
        // Three dots in a long intro or interlude, one per third of the gap.
        val nextAt = lines.getOrNull(current + 1)?.atMs
        val gapStart = if (current < 0) 0L else lines[current].endMs
        val gap = when {
            current < 0 && positionMs < lines.first().atMs -> lines.first().atMs
            nextAt != null && nextAt - gapStart > 5000 -> nextAt - gapStart
            else -> 0L
        }
        if (gap > 4000) {
            val phase = if (gap > 0) ((positionMs - gapStart).coerceAtLeast(0).toFloat() / gap) else 0f
            val litCount = (phase * 3).toInt().coerceIn(0, 3)
            Row(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                repeat(3) { i ->
                    val pulse = if (motion) {
                        val infinite = rememberInfiniteTransition(label = "interlude")
                        val a by infinite.animateFloat(
                            initialValue = 0.35f,
                            targetValue = 0.9f,
                            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
                            label = "dot",
                        )
                        a
                    } else 0.6f
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (i < litCount) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = pulse * 0.45f),
                            ),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StageLine(
    line: Line,
    positionMs: Long,
    isCurrent: Boolean,
    isSung: Boolean,
    settings: Settings,
    intensity: Float,
    motion: Boolean,
) {
    val style = settings.lyricStyle
    val lit = MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isSung) 0.55f else 0.35f)
    val progress = if (isCurrent) lineProgress(line, positionMs) else if (isSung) 1f else 0f
    val family = if (style == "chisu" || style == "scene") {
        FontFamily.Serif
    } else {
        fontFor(line.text, settings)
    }
    val baseStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = family)
    val sizeScale by animateFloatAsState(
        targetValue = when {
            !isCurrent -> 1f
            !motion -> 1f
            style == "confide" -> 1f + 0.45f * intensity
            style == "flow" || style == "cloud" -> 1f + 0.12f * intensity
            else -> 1f
        },
        animationSpec = tween(220),
        label = "stageSize",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (style == "confide" && isCurrent) 10.dp else 6.dp)
            .then(
                if (style == "scene" && isCurrent) {
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                } else Modifier,
            ),
    ) {
        when {
            !isCurrent || (!settings.karaokeSweep && !settings.lineBright) -> {
                Text(
                    line.text,
                    style = baseStyle.copy(fontSize = baseStyle.fontSize * sizeScale),
                    color = if (isCurrent) (if (settings.lineBright) lit else MaterialTheme.colorScheme.onSurface) else dim,
                    fontWeight = if (isCurrent && settings.lineBright) FontWeight.Bold else FontWeight.Normal,
                    textAlign = if (style == "confide" || style == "chisu") TextAlign.Center else TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            settings.lineBright -> {
                Text(
                    line.text,
                    style = baseStyle.copy(fontSize = baseStyle.fontSize * sizeScale),
                    color = lit,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = if (style == "confide" || style == "chisu") TextAlign.Center else TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            style == "cloud" || style == "mind" -> {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (style == "confide") Arrangement.Center else Arrangement.Start,
                    verticalArrangement = Arrangement.spacedBy((-2).dp),
                ) {
                    val parts = line.words.ifEmpty { listOf(moe.cloudy.android.lyrics.Word(line.text, line.atMs, line.endMs)) }
                    parts.forEachIndexed { index, word ->
                        val sung = positionMs >= word.startMs
                        val sway = if (motion && isCurrent) {
                            (sin((index * 0.9f + positionMs / 900f).toDouble()) * 3.0 * intensity).toFloat()
                        } else 0f
                        val scale by animateFloatAsState(
                            targetValue = if (motion && isCurrent && sung && style == "mind") 1f + 0.25f * intensity else 1f,
                            animationSpec = tween(140),
                            label = "word",
                        )
                        Text(
                            word.text,
                            style = baseStyle.copy(fontSize = baseStyle.fontSize * sizeScale * scale),
                            color = if (sung) lit else dim,
                            fontWeight = if (sung) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(top = if (style == "cloud" && index % 2 == 1) (sway + 3f * intensity).coerceAtLeast(0f).dp else 0.dp),
                        )
                    }
                }
            }
            else -> {
                SweepText(
                    text = line.text,
                    progress = progress,
                    style = baseStyle.copy(fontSize = baseStyle.fontSize * sizeScale),
                    lit = lit,
                    dim = dim,
                    centered = style == "confide" || style == "chisu",
                    serif = style == "chisu",
                )
            }
        }
        if (settings.showTranslation && line.translation.isNotEmpty()) {
            Text(
                line.translation,
                style = MaterialTheme.typography.bodySmall,
                color = if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                textAlign = if (style == "confide" || style == "chisu") TextAlign.Center else TextAlign.Start,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (settings.showRoman && line.roman.isNotEmpty()) {
            Text(
                line.roman,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Text drawn dim and then lit from the left up to [progress]. */
@Composable
private fun SweepText(
    text: String,
    progress: Float,
    style: TextStyle,
    lit: Color,
    dim: Color,
    centered: Boolean,
    serif: Boolean,
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        val align = if (centered) TextAlign.Center else TextAlign.Start
        // Both layers must use the same weight: a different one lays the text
        // out at another width, so the lit copy slid over the dim one as a ghost.
        val sweepStyle = style.copy(fontWeight = FontWeight.SemiBold)
        Text(
            text,
            style = sweepStyle,
            color = dim,
            textAlign = align,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text,
            style = sweepStyle,
            color = lit,
            textAlign = align,
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    clipRect(right = size.width * progress.coerceIn(0f, 1f)) {
                        this@drawWithContent.drawContent()
                    }
                },
        )
    }
}

/** How far the line is lit, by its word times where it has them, else by its own time. */
private fun lineProgress(line: Line, positionMs: Long): Float {
    if (line.words.isNotEmpty()) {
        var total = 0
        var done = 0f
        for (w in line.words) {
            val len = w.text.length
            total += len
            if (positionMs >= w.endMs) {
                done += len
            } else if (positionMs > w.startMs) {
                val span = (w.endMs - w.startMs).coerceAtLeast(1)
                done += len * ((positionMs - w.startMs).toFloat() / span).coerceIn(0f, 1f)
                break
            } else {
                break
            }
        }
        if (total > 0) return (done / total).coerceIn(0f, 1f)
    }
    if (line.endMs <= line.atMs) return if (positionMs >= line.atMs) 1f else 0f
    return ((positionMs - line.atMs).toFloat() / (line.endMs - line.atMs)).coerceIn(0f, 1f)
}

/** A lyric line's font: Japanese, Chinese and Latin lines may each have their own choice. */
private fun fontFor(text: String, settings: Settings): FontFamily {
    val kana = text.any { c -> c in '\u3040'..'\u30ff' }
    val han = text.any { c -> c in '\u4e00'..'\u9fff' }
    val latin = text.any { c -> c in 'A'..'Z' || c in 'a'..'z' }
    val chosen = when {
        kana -> settings.fontJa
        han -> settings.fontZh
        latin -> settings.fontEn
        else -> settings.fontZh
    }
    return when (chosen) {
        "serif" -> FontFamily.Serif
        "monospace" -> FontFamily.Monospace
        else -> FontFamily.Default
    }
}
