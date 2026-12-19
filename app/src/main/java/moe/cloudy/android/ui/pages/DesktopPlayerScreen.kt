package moe.cloudy.android.ui.pages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import moe.cloudy.android.data.netease.songThread
import moe.cloudy.android.data.store.Settings
import moe.cloudy.android.player.PlayMode
import moe.cloudy.android.ui.components.CommentsSheet
import moe.cloudy.android.ui.components.NowPlayingBackdrop
import moe.cloudy.android.ui.components.StageLyrics
import moe.cloudy.android.ui.components.formatDuration
import moe.cloudy.android.ui.components.rememberCoverColors
import moe.cloudy.android.ui.components.sizedCover
import moe.cloudy.android.ui.kit.CloudyIconButton
import moe.cloudy.android.ui.kit.CloudyPlayButton
import moe.cloudy.android.ui.kit.CloudySearchField
import moe.cloudy.android.ui.kit.CloudySeekBar
import moe.cloudy.android.ui.theme.CloudyCorners
import moe.cloudy.android.ui.theme.CloudyOnDark
import moe.cloudy.android.ui.theme.CloudyType
import moe.cloudy.android.ui.theme.LocalCloudyPalette

/**
 * 正在播放: the dark page of the phone app. A record fills the middle, the
 * song, progress and controls hold the bottom, and a row of actions closes
 * the page. Tapping the record swaps it for the scrolling lyrics.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    app: moe.cloudy.android.CloudyApp,
    onBack: () -> Unit,
    onOpenAnalysis: () -> Unit = {},
    onOpenTogether: () -> Unit = {},
) {
    val player = app.player
    val state by player.state.collectAsStateWithLifecycle()
    val track = state.track
    val settings by app.settings.settings.collectAsStateWithLifecycle(initialValue = Settings())
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var showQueue by remember { mutableStateOf(false) }
    var commentsOpen by remember { mutableStateOf(false) }
    var queueQuery by remember { mutableStateOf("") }
    var showLyrics by remember { mutableStateOf(false) }
    val floatingLyricsOn by moe.cloudy.android.player.FloatingLyricsService.running.collectAsStateWithLifecycle()
    val liked by app.likes.liked.collectAsStateWithLifecycle()
    val outerPalette = LocalCloudyPalette.current

    if (track == null) {
        Box(Modifier.fillMaxSize().background(outerPalette.bg), contentAlignment = Alignment.Center) {
            Text("还没有在放歌", style = CloudyType.secondary, color = outerPalette.muted)
        }
        return
    }

    val wide = LocalConfiguration.current.screenWidthDp >= 700
    val coverColors = rememberCoverColors(track.album.picUrl)
    val spin = settings.motion != "off" && !settings.powerSave

    CloudyOnDark {
        val palette = LocalCloudyPalette.current
        val isLiked = track.id in liked
        val online = track.localPath.isEmpty()

        val toggleFloatingLyrics: () -> Unit = {
            val context = app
            when {
                moe.cloudy.android.player.FloatingLyricsService.running.value ->
                    moe.cloudy.android.player.FloatingLyricsService.stop(context)
                android.provider.Settings.canDrawOverlays(context) ->
                    moe.cloudy.android.player.FloatingLyricsService.start(context)
                else -> context.startActivity(
                    android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:" + context.packageName),
                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }

        Box(Modifier.fillMaxSize()) {
            NowPlayingBackdrop(
                colors = coverColors,
                style = settings.backdrop,
                powerSave = settings.powerSave,
                latentPixel = settings.latentPixel,
                latentSpeed = settings.latentSpeed,
                latentWarp = settings.latentWarp,
                modifier = Modifier.fillMaxSize(),
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val contentWidth = if (wide) minOf(maxWidth, 560.dp) else maxWidth
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            modifier = Modifier.width(contentWidth).height(52.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CloudyIconButton(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                "返回",
                                onBack,
                                tint = palette.text,
                                iconSize = 20.dp,
                            )
                            Text(
                                track.album.name.takeIf { it.isNotBlank() } ?: "正在播放",
                                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.text.copy(alpha = 0.9f),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            CloudyIconButton(
                                Icons.Filled.Autorenew,
                                if (showLyrics) "显示封面" else "显示歌词",
                                onClick = { showLyrics = !showLyrics },
                                tint = palette.text,
                                iconSize = 20.dp,
                            )
                        }

                        BoxWithConstraints(
                            modifier = Modifier.width(contentWidth).weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            val discSide = minOf(maxWidth * 0.82f, maxHeight * 0.96f)
                            if (showLyrics) {
                                StageLyrics(
                                    lines = state.lyrics,
                                    positionMs = state.positionMs,
                                    settings = settings,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClickLabel = "显示封面",
                                        ) { showLyrics = false },
                                )
                            } else {
                                VinylDisc(
                                    track = track,
                                    side = discSide,
                                    playing = state.playing,
                                    spin = spin,
                                    onClick = { showLyrics = true },
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.width(contentWidth),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(CloudyCorners.pill)
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .clickable(onClick = onOpenTogether)
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(24.dp).clip(CircleShape).background(palette.accent.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Filled.People,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "一起听歌作伴",
                                    fontSize = 13.sp,
                                    color = palette.text.copy(alpha = 0.82f),
                                )
                            }
                            Spacer(Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        track.name,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        track.artistNames +
                                            track.album.name.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
                                        fontSize = 13.sp,
                                        color = palette.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    state.error?.let {
                                        Text(
                                            it,
                                            fontSize = 11.sp,
                                            color = Color(0xFFFF6B6B),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (online) {
                                    CloudyIconButton(
                                        if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                        if (isLiked) "取消喜欢" else "喜欢",
                                        onClick = {
                                            scope.launch {
                                                val failure = app.likes.setLiked(track.id, !isLiked)
                                                snackbar.showSnackbar(failure ?: if (isLiked) "已取消喜欢" else "已喜欢")
                                            }
                                        },
                                        tint = if (isLiked) palette.accent else palette.text,
                                        iconSize = 22.dp,
                                    )
                                    CloudyIconButton(
                                        Icons.AutoMirrored.Filled.Comment,
                                        "评论",
                                        onClick = { commentsOpen = true },
                                        tint = palette.text,
                                        iconSize = 22.dp,
                                    )
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                            CloudySeekBar(
                                progress = if (state.durationMs > 0) {
                                    (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
                                } else 0f,
                                onSeek = { fraction ->
                                    if (state.durationMs > 0) player.seekTo((fraction * state.durationMs).toLong())
                                },
                                modifier = Modifier.fillMaxWidth(),
                                trackColor = palette.text.copy(alpha = 0.22f),
                                activeColor = palette.text,
                                thumbColor = palette.text,
                            )
                            if (settings.chorusMarks && state.durationMs > 0 &&
                                state.chorusEndMs > state.chorusStartMs && state.chorusStartMs >= 0
                            ) {
                                Canvas(Modifier.fillMaxWidth().height(3.dp).padding(horizontal = 18.dp)) {
                                    drawRect(color = palette.text.copy(alpha = 0.14f), size = size)
                                    val start = (state.chorusStartMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
                                    val end = (state.chorusEndMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
                                    drawRect(
                                        color = palette.accent,
                                        topLeft = Offset(size.width * start, 0f),
                                        size = Size(size.width * (end - start).coerceAtLeast(0f), size.height),
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(formatDuration(state.positionMs), style = CloudyType.small, color = palette.muted)
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    val quality = qualityLabel(state.level)
                                    if (quality.isNotEmpty()) {
                                        Text(quality, fontSize = 11.sp, color = palette.muted)
                                    }
                                }
                                Text(formatDuration(state.durationMs), style = CloudyType.small, color = palette.muted)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CloudyIconButton(
                                    playModeIcon(state.playMode),
                                    state.playMode.label,
                                    onClick = { player.cycleMode() },
                                    tint = if (state.playMode == PlayMode.ORDER) palette.text else palette.accent,
                                    iconSize = 19.dp,
                                )
                                CloudyIconButton(
                                    Icons.Filled.SkipPrevious,
                                    "上一首",
                                    onClick = { player.previous() },
                                    tint = palette.text,
                                    iconSize = 24.dp,
                                )
                                CloudyPlayButton(
                                    playing = state.playing,
                                    loading = state.loading,
                                    onClick = { player.toggle() },
                                    size = 52.dp,
                                )
                                CloudyIconButton(
                                    Icons.Filled.SkipNext,
                                    "下一首",
                                    onClick = { player.next() },
                                    tint = palette.text,
                                    iconSize = 24.dp,
                                )
                                CloudyIconButton(
                                    Icons.Filled.QueueMusic,
                                    "播放队列",
                                    onClick = { showQueue = true },
                                    tint = palette.text,
                                    iconSize = 21.dp,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PlayerActionButton(Icons.Filled.GraphicEq, "分析", palette.text, onOpenAnalysis)
                                if (online) {
                                    PlayerActionButton(Icons.Filled.Download, "下载", palette.text) {
                                        app.download.enqueue(track)
                                    }
                                }
                                PlayerActionButton(
                                    Icons.Filled.Subtitles,
                                    "桌面歌词",
                                    if (floatingLyricsOn) palette.accent else palette.text,
                                    toggleFloatingLyrics,
                                )
                                if (state.chorusStartMs >= 0) {
                                    PlayerActionButton(Icons.Filled.FastForward, "跳到副歌", palette.text) {
                                        player.seekToChorus()
                                    }
                                }
                            }
                        }
                    }
                }
            }
            SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }

    if (commentsOpen) {
        CommentsSheet(
            app = app,
            thread = songThread(track.id),
            title = track.name,
            onDismiss = { commentsOpen = false },
        )
    }

    if (showQueue) {
        ModalBottomSheet(
            onDismissRequest = { showQueue = false },
            shape = CloudyCorners.dialog,
            containerColor = outerPalette.pane,
        ) {
            CloudySearchField(
                value = queueQuery,
                onValueChange = { queueQuery = it },
                placeholder = "在队列里搜索",
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
            val q = queueQuery.trim()
            val rows = state.queue.withIndex().filter { entry ->
                q.isEmpty() || entry.value.name.contains(q, ignoreCase = true) ||
                    entry.value.artists.any { it.name.contains(q, ignoreCase = true) }
            }
            LazyColumn(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
                itemsIndexed(rows) { _, entry ->
                    val index = entry.index
                    val item = entry.value
                    val isCurrent = index == state.index
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                player.play(state.queue, index, 0, state.source)
                                showQueue = false
                            }
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(outerPalette.hover),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                (index + 1).toString(),
                                style = CloudyType.small,
                                color = if (isCurrent) outerPalette.accent else outerPalette.muted,
                            )
                        }
                        Spacer(Modifier.size(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.name,
                                style = CloudyType.rowTitle,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isCurrent) outerPalette.accent else outerPalette.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                item.artistNames,
                                style = CloudyType.small,
                                color = outerPalette.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The record in the middle of the page: a black disc, the cover turning in it, and a tonearm. */
@Composable
private fun VinylDisc(
    track: moe.cloudy.android.data.netease.Track,
    side: Dp,
    playing: Boolean,
    spin: Boolean,
    onClick: () -> Unit,
) {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(track.id) { angle.snapTo(0f) }
    LaunchedEffect(track.id, playing, spin) {
        if (!playing || !spin) return@LaunchedEffect
        while (true) {
            angle.animateTo(angle.value + 360f, animationSpec = tween(28_000, easing = LinearEasing))
            angle.snapTo(angle.value % 360f)
        }
    }
    Box(modifier = Modifier.size(side), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(18.dp, CircleShape)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "显示歌词",
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF242428), Color(0xFF09090B)),
                        center = Offset(size.width * 0.42f, size.height * 0.38f),
                        radius = radius,
                    ),
                    radius = radius,
                )
                var ring = radius * 0.93f
                while (ring > radius * 0.66f) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.045f),
                        radius = ring,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    ring -= radius * 0.035f
                }
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.07f),
                            Color.Transparent,
                            Color.White.copy(alpha = 0.03f),
                            Color.Transparent,
                        ),
                    ),
                    radius = radius * 0.985f,
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = radius - 1.dp.toPx(),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
            AsyncImage(
                model = sizedCover(track.album.picUrl, 600),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(side * 0.62f)
                    .clip(CircleShape)
                    .graphicsLayer { rotationZ = angle.value },
            )
        }
        // The tonearm sits over the disc's upper-right shoulder, as on a
        // record player, and does not turn with the record.
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val pivot = Offset(w * 0.78f, w * 0.02f)
            val end = Offset(w * 0.79f, w * 0.28f)
            val ink = Color.White.copy(alpha = 0.9f)
            drawCircle(color = ink, radius = 9.dp.toPx(), center = pivot)
            drawCircle(color = Color(0xFF1A1A1D), radius = 4.dp.toPx(), center = pivot)
            drawLine(ink, pivot, end, strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
            drawRoundRect(
                color = ink,
                topLeft = Offset(end.x - 8.dp.toPx(), end.y - 3.dp.toPx()),
                size = Size(16.dp.toPx(), 8.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
        }
    }
}

@Composable
private fun PlayerActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    val palette = LocalCloudyPalette.current
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(3.dp))
        Text(label, fontSize = 10.sp, color = palette.muted, maxLines = 1)
    }
}

private fun qualityLabel(level: String): String = when (level) {
    "standard" -> "标准音质"
    "higher" -> "较高音质"
    "exhigh" -> "极高音质"
    "lossless" -> "无损音质"
    "hires" -> "Hi-Res"
    "jymaster" -> "超清母带"
    else -> ""
}

private fun playModeIcon(mode: PlayMode): ImageVector = when (mode) {
    PlayMode.ORDER -> Icons.Filled.FormatListNumbered
    PlayMode.LOOP -> Icons.Filled.Repeat
    PlayMode.ONE -> Icons.Filled.RepeatOne
    PlayMode.SHUFFLE -> Icons.Filled.Shuffle
}
