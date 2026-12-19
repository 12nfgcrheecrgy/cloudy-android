package moe.cloudy.android.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import moe.cloudy.android.data.netease.songThread
import moe.cloudy.android.data.store.Settings
import moe.cloudy.android.player.PlayerRepository
import moe.cloudy.android.ui.components.CommentsSheet
import moe.cloudy.android.ui.components.CoverBackdrop
import moe.cloudy.android.ui.components.NowPlayingBackdrop
import moe.cloudy.android.ui.components.StageLyrics
import moe.cloudy.android.ui.components.rememberCoverColors
import moe.cloudy.android.ui.components.formatDuration
import moe.cloudy.android.ui.components.sizedCover

/** 正在播放：封面、进度、控制与歌词。 */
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
    val floatingLyricsOn by moe.cloudy.android.player.FloatingLyricsService.running.collectAsStateWithLifecycle()
    val liked by app.likes.liked.collectAsStateWithLifecycle()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("正在播放") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (track != null) {
                        IconButton(onClick = onOpenAnalysis) {
                            Icon(Icons.Filled.GraphicEq, contentDescription = "分析")
                        }
                        IconButton(onClick = onOpenTogether) {
                            Icon(Icons.Filled.People, contentDescription = "一起听")
                        }
                        if (track.localPath.isEmpty()) {
                            val isLiked = track.id in liked
                            IconButton(onClick = {
                                scope.launch {
                                    // NetEase's own reason when it gives a short one.
                                    val failure = app.likes.setLiked(track.id, !isLiked)
                                    snackbar.showSnackbar(
                                        failure ?: if (isLiked) "已取消喜欢" else "已喜欢",
                                    )
                                }
                            }) {
                                Icon(
                                    if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = if (isLiked) "取消喜欢" else "喜欢",
                                )
                            }
                            IconButton(onClick = { commentsOpen = true }) {
                                Icon(Icons.AutoMirrored.Filled.Comment, contentDescription = "评论")
                            }
                            IconButton(onClick = { app.download.enqueue(track) }) {
                                Icon(Icons.Filled.Download, contentDescription = "下载")
                            }
                        }
                        IconButton(onClick = {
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
                        }) {
                            Icon(
                                Icons.Filled.Subtitles,
                                contentDescription = "桌面歌词",
                                tint = if (floatingLyricsOn) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (track == null) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("还没有在放歌", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }
        val coverColors = rememberCoverColors(track.album.picUrl)
        NowPlayingBackdrop(
            colors = coverColors,
            style = settings.backdrop,
            powerSave = settings.powerSave,
            latentPixel = settings.latentPixel,
            latentSpeed = settings.latentSpeed,
            latentWarp = settings.latentWarp,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = coverUrl(track.album.picUrl),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 48.dp, vertical = 16.dp)
                    .aspectRatioSquare()
                    .clip(MaterialTheme.shapes.large),
                contentScale = ContentScale.Crop,
            )
            Text(
                track.name,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 24.dp),
                maxLines = 1,
            )
            Text(
                track.artistNames,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            state.error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
            }

            var dragPosition by remember(state.index) { mutableStateOf<Long?>(null) }
            val shownPosition = dragPosition ?: state.positionMs
            Slider(
                value = if (state.durationMs > 0) (shownPosition.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f,
                onValueChange = { v ->
                    if (state.durationMs > 0) dragPosition = (v * state.durationMs).toLong()
                },
                onValueChangeFinished = {
                    dragPosition?.let { player.seekTo(it) }
                    dragPosition = null
                },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            if (settings.chorusMarks && state.durationMs > 0 && state.chorusEndMs > state.chorusStartMs && state.chorusStartMs >= 0) {
                val accent = MaterialTheme.colorScheme.primary
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                Canvas(modifier = Modifier.fillMaxWidth().height(4.dp).padding(horizontal = 20.dp)) {
                    drawRect(color = trackColor, size = size)
                    val start = (state.chorusStartMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
                    val end = (state.chorusEndMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
                    drawRect(
                        color = accent,
                        topLeft = androidx.compose.ui.geometry.Offset(size.width * start, 0f),
                        size = androidx.compose.ui.geometry.Size(size.width * (end - start).coerceAtLeast(0f), size.height),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(formatDuration(shownPosition), style = MaterialTheme.typography.bodySmall)
                Text(formatDuration(state.durationMs), style = MaterialTheme.typography.bodySmall)
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { player.setShuffle(!state.shuffle) }) {
                    Icon(
                        Icons.Filled.Shuffle,
                        contentDescription = "随机播放",
                        tint = if (state.shuffle) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { player.previous() }) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = "上一首")
                }
                FilledIconButton(onClick = { player.toggle() }, modifier = Modifier.size(64.dp)) {
                    if (state.loading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    } else {
                        Icon(
                            if (state.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (state.playing) "暂停" else "播放",
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
                IconButton(onClick = { player.next() }) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "下一首")
                }
                IconButton(onClick = { player.setRepeat((state.repeatMode + 1) % 3) }) {
                    Icon(
                        if (state.repeatMode == 2) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        contentDescription = "循环模式",
                        tint = if (state.repeatMode != 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.TextButton(onClick = { showQueue = true }) {
                    Text("播放队列（${state.queue.size}）")
                }
                if (state.chorusStartMs >= 0) {
                    androidx.compose.material3.TextButton(onClick = { player.seekToChorus() }) { Text("跳到副歌") }
                }
            }

            StageLyrics(
                lines = state.lyrics,
                positionMs = state.positionMs,
                settings = settings,
                modifier = Modifier.weight(1f),
            )
        }
        }
    }

    if (commentsOpen && track != null) {
        CommentsSheet(
            app = app,
            thread = songThread(track.id),
            title = track.name,
            onDismiss = { commentsOpen = false },
        )
    }

    if (showQueue) {
        androidx.compose.material3.ModalBottomSheet(onDismissRequest = { showQueue = false }) {
            androidx.compose.material3.OutlinedTextField(
                value = queueQuery,
                onValueChange = { queueQuery = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text("在队列里搜索") },
                singleLine = true,
            )
            // The queue plays as a whole: a search only narrows what it shows.
            val q = queueQuery.trim()
            val rows = state.queue.withIndex().filter { entry ->
                q.isEmpty() || entry.value.name.contains(q, ignoreCase = true) ||
                    entry.value.artists.any { it.name.contains(q, ignoreCase = true) }
            }
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                itemsIndexed(rows) { _, entry ->
                    val index = entry.index
                    val item = entry.value
                    val isCurrent = index == state.index
                    Text(
                        item.name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                player.play(state.queue, index, 0, state.source)
                                showQueue = false
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Lyrics(state: moe.cloudy.android.player.PlayerState, modifier: Modifier = Modifier) {
    val lines = state.lyrics
    if (lines.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text("暂无歌词", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val listState = rememberLazyListState()
    val current = remember(lines, state.positionMs) {
        lines.indexOfLast { it.atMs <= state.positionMs }
    }
    LaunchedEffect(lines, current) {
        // A new song starts at the top even before its first line is sung.
        listState.animateScrollToItem((current - 3).coerceAtLeast(0))
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp, vertical = 8.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            val isCurrent = index == current
            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                LyricLineText(line = line, positionMs = state.positionMs, isCurrent = isCurrent)
                if (line.translation.isNotEmpty()) {
                    Text(
                        line.translation,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        textAlign = TextAlign.Start,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** NetEase covers take a size suffix; ask for a square big enough for the player. */
private fun coverUrl(url: String): String = sizedCover(url, 500)

private fun Modifier.aspectRatioSquare(): Modifier =
    this.fillMaxWidth().aspectRatio(1f)

/**
 * A line of lyrics: word by word lit where the line carries word times, each
 * word growing a little as it is sung — the desktop's 律动.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LyricLineText(line: moe.cloudy.android.lyrics.Line, positionMs: Long, isCurrent: Boolean) {
    if (isCurrent && line.timed && line.words.isNotEmpty()) {
        val lit = MaterialTheme.colorScheme.primary
        val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
        val now = line.words.indexOfFirst { positionMs < it.endMs }
        FlowRow(
            horizontalArrangement = Arrangement.Start,
            modifier = Modifier.fillMaxWidth(),
        ) {
            line.words.forEachIndexed { index, word ->
                val sung = positionMs >= word.startMs
                val isNow = index == now
                val scale by animateFloatAsState(
                    targetValue = if (isNow) 1.16f else 1f,
                    animationSpec = tween(durationMillis = 120),
                    label = "word",
                )
                Text(
                    word.text,
                    style = MaterialTheme.typography.bodyLarge,
                    fontSize = MaterialTheme.typography.bodyLarge.fontSize * scale,
                    fontWeight = if (sung) FontWeight.Bold else FontWeight.Normal,
                    color = if (sung) lit else dim,
                )
            }
        }
    } else {
        Text(
            line.text,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
            color = if (isCurrent) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
