package moe.cloudy.android.ui.pages

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.Download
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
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
import moe.cloudy.android.ui.kit.CloudyTextAction
import moe.cloudy.android.ui.theme.CloudyCorners
import moe.cloudy.android.ui.theme.CloudyOnDark
import moe.cloudy.android.ui.theme.CloudyType
import moe.cloudy.android.ui.theme.LocalCloudyPalette
import kotlin.math.min

/** 正在播放: the desktop's full-window dark page, with cover left and lyrics right when there is room. */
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
    val outerPalette = LocalCloudyPalette.current

    if (track == null) {
        Box(Modifier.fillMaxSize().background(outerPalette.bg), contentAlignment = Alignment.Center) {
            Text("还没有在放歌", style = CloudyType.secondary, color = outerPalette.muted)
        }
        return
    }

    val wide = LocalConfiguration.current.screenWidthDp >= 700
    val coverColors = rememberCoverColors(track.album.picUrl)

    CloudyOnDark {
        val palette = LocalCloudyPalette.current
        val titleStyle = MaterialTheme.typography.headlineSmall.copy(
            fontSize = 18.sp,
            lineHeight = 23.sp,
            fontWeight = FontWeight.SemiBold,
        )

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
                Column(
                    modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CloudyIconButton(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            "返回",
                            onBack,
                            tint = palette.text,
                            iconSize = 18.dp,
                        )
                        Spacer(Modifier.weight(1f))
                        CloudyIconButton(Icons.Filled.GraphicEq, "分析", onOpenAnalysis, tint = palette.text, iconSize = 18.dp)
                        CloudyIconButton(Icons.Filled.People, "一起听", onOpenTogether, tint = palette.text, iconSize = 18.dp)
                        if (track.localPath.isEmpty()) {
                            val isLiked = track.id in liked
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
                                iconSize = 18.dp,
                            )
                            CloudyIconButton(
                                Icons.AutoMirrored.Filled.Comment,
                                "评论",
                                onClick = { commentsOpen = true },
                                tint = palette.text,
                                iconSize = 18.dp,
                            )
                            CloudyIconButton(
                                Icons.Filled.Download,
                                "下载",
                                onClick = { app.download.enqueue(track) },
                                tint = palette.text,
                                iconSize = 18.dp,
                            )
                        }
                        CloudyIconButton(
                            Icons.Filled.Subtitles,
                            "桌面歌词",
                            onClick = {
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
                            },
                            tint = if (floatingLyricsOn) palette.accent else palette.text,
                            iconSize = 18.dp,
                        )
                    }

                    val cover = @Composable { side: Dp ->
                        AsyncImage(
                            model = sizedCover(track.album.picUrl, 500),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(side)
                                .shadow(16.dp, CloudyCorners.card, ambientColor = Color.Black, spotColor = Color.Black)
                                .clip(CloudyCorners.card),
                        )
                    }
                    val info = @Composable {
                        Text(
                            track.name,
                            style = titleStyle,
                            color = palette.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            track.artistNames + track.album.name.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        state.error?.let {
                            Text(it, style = CloudyType.small, color = Color(0xFFFF6B6B))
                        }
                    }
                    val progress = @Composable {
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
                        if (settings.chorusMarks && state.durationMs > 0 && state.chorusEndMs > state.chorusStartMs && state.chorusStartMs >= 0) {
                            Canvas(Modifier.fillMaxWidth().height(3.dp).padding(horizontal = 18.dp)) {
                                drawRect(color = palette.text.copy(alpha = 0.14f), size = size)
                                val start = (state.chorusStartMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
                                val end = (state.chorusEndMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
                                drawRect(
                                    color = palette.accent,
                                    topLeft = androidx.compose.ui.geometry.Offset(size.width * start, 0f),
                                    size = androidx.compose.ui.geometry.Size(size.width * (end - start).coerceAtLeast(0f), size.height),
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(formatDuration(state.positionMs), style = CloudyType.small, color = palette.muted)
                            Text(formatDuration(state.durationMs), style = CloudyType.small, color = palette.muted)
                        }
                    }
                    val controls = @Composable {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CloudyIconButton(
                                playModeIcon(state.playMode),
                                state.playMode.label,
                                onClick = { player.cycleMode() },
                                tint = if (state.playMode == PlayMode.ORDER) palette.text else palette.accent,
                                iconSize = 18.dp,
                            )
                            CloudyIconButton(
                                Icons.Filled.SkipPrevious,
                                "上一首",
                                onClick = { player.previous() },
                                tint = palette.text,
                                iconSize = 22.dp,
                            )
                            CloudyPlayButton(
                                playing = state.playing,
                                loading = state.loading,
                                onClick = { player.toggle() },
                                size = 48.dp,
                            )
                            CloudyIconButton(
                                Icons.Filled.SkipNext,
                                "下一首",
                                onClick = { player.next() },
                                tint = palette.text,
                                iconSize = 22.dp,
                            )
                            CloudyIconButton(
                                Icons.Filled.QueueMusic,
                                "播放队列",
                                onClick = { showQueue = true },
                                tint = palette.text,
                                iconSize = 20.dp,
                            )
                        }
                    }

                    if (wide) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BoxWithConstraints(Modifier.fillMaxHeight().weight(0.42f)) {
                                val coverSide = minOf(maxWidth * 0.86f, maxHeight * 0.54f)
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { cover(coverSide) }
                                    Spacer(Modifier.height(14.dp))
                                    info()
                                    Spacer(Modifier.height(4.dp))
                                    progress()
                                    controls()
                                    if (state.chorusStartMs >= 0) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            CloudyTextAction("跳到副歌", { player.seekToChorus() })
                                        }
                                    }
                                }
                            }
                            StageLyrics(
                                lines = state.lyrics,
                                positionMs = state.positionMs,
                                settings = settings,
                                modifier = Modifier.weight(0.58f).fillMaxHeight().padding(start = 28.dp),
                            )
                        }
                    } else {
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                            val coverSide = minOf(maxWidth * 0.70f, maxHeight * 0.38f)
                            Column(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
                            ) {
                                Spacer(Modifier.height(4.dp))
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { cover(coverSide) }
                                Spacer(Modifier.height(12.dp))
                                info()
                                progress()
                                controls()
                                if (state.chorusStartMs >= 0) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        CloudyTextAction("跳到副歌", { player.seekToChorus() })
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

private fun playModeIcon(mode: PlayMode): ImageVector = when (mode) {
    PlayMode.ORDER -> Icons.Filled.FormatListNumbered
    PlayMode.LOOP -> Icons.Filled.Repeat
    PlayMode.ONE -> Icons.Filled.RepeatOne
    PlayMode.SHUFFLE -> Icons.Filled.Shuffle
}
