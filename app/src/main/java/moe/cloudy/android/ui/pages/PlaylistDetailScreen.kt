package moe.cloudy.android.ui.pages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.Playlist
import moe.cloudy.android.data.netease.playlistThread
import moe.cloudy.android.data.netease.movePlaylistSongs
import moe.cloudy.android.data.netease.songThread
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.ui.components.CommentsSheet
import moe.cloudy.android.ui.components.SongMenuSheet
import moe.cloudy.android.ui.components.TrackRow
import moe.cloudy.android.ui.components.countText

/** 歌单详情：封面、名字与歌曲，点一首就从它开始放。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    app: CloudyApp,
    playlistId: Long,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenWiki: (Long) -> Unit = {},
) {
    var playlist by remember { mutableStateOf<Playlist?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var menuTrack by remember { mutableStateOf<Track?>(null) }
    var commentFor by remember { mutableStateOf<Pair<String, String>?>(null) }
    var query by remember { mutableStateOf("") }
    val spots by app.resume.spots.collectAsStateWithLifecycle()
    val profile by app.account.profile.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var selecting by remember { mutableStateOf(false) }
    var reordering by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var pickingTarget by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val playlists by app.account.playlists.collectAsStateWithLifecycle()

    fun reload() {
        scope.launch {
            runCatching { app.netease.playlistDetail(playlistId) }
                .onSuccess { playlist = it }
                .onFailure { Toast.makeText(context, it.message ?: "刷新失败", Toast.LENGTH_SHORT).show() }
        }
    }

    LaunchedEffect(playlistId) {
        error = null
        runCatching { app.netease.playlistDetail(playlistId) }
            .onSuccess { playlist = it }
            .onFailure { error = it.message ?: "加载失败" }
    }

    Scaffold(
        topBar = {
            moe.cloudy.android.ui.kit.CloudyTopBar(
                title = { Text(playlist?.name ?: "歌单") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (playlist != null) {
                        TextButton(onClick = {
                            selecting = !selecting
                            reordering = false
                            selected = emptySet()
                        }) { Text(if (selecting) "完成" else "选择") }
                        if (playlist?.creator?.userId == profile?.userId && !selecting) {
                            TextButton(onClick = { reordering = !reordering }) { Text(if (reordering) "完成" else "排序") }
                        }
                    }
                },
            )
        },
    ) { padding ->
        val p = playlist
        when {
            error != null -> Text(
                error!!,
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                color = MaterialTheme.colorScheme.error,
            )
            p == null -> CircularProgressIndicator(modifier = Modifier.padding(padding).padding(24.dp))
            else -> {
                val shown = remember(p.tracks, query) {
                    val q = query.trim()
                    if (q.isEmpty()) p.tracks else p.tracks.filter {
                        it.name.contains(q, ignoreCase = true) ||
                            it.artists.any { artist -> artist.name.contains(q, ignoreCase = true) }
                    }
                }
                LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = moe.cloudy.android.data.netease.secureUrl(p.cover),
                            contentDescription = null,
                            modifier = Modifier.size(96.dp).clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Column(modifier = Modifier.padding(start = 12.dp)) {
                            Text(p.name, style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${p.trackCount} 首",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "收藏 ${countText(p.subscribedCount)} · 评论 ${countText(p.commentCount)} · 分享 ${countText(p.shareCount)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable {
                                    commentFor = playlistThread(playlistId) to (playlist?.name ?: "歌单评论")
                                },
                            )
                        }
                    }
                }
                item {
                    val spot = remember(spots, p.tracks) { app.resume.spotFor(playlistId, p.tracks) }
                    val from = spot?.let { s -> p.tracks.firstOrNull { it.id == s.song }?.name }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            enabled = p.tracks.isNotEmpty(),
                            onClick = {
                                val at = spot
                                if (at != null) {
                                    app.player.play(p.tracks, at.index, at.positionMs, playlistId)
                                } else {
                                    app.player.play(p.tracks, 0, 0, playlistId)
                                }
                                onOpenPlayer()
                            },
                        ) {
                            Text(if (spot != null) "继续播放" else "播放全部")
                        }
                        if (from != null) {
                            Text(
                                "从「$from」继续",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.padding(start = 12.dp),
                            )
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        placeholder = { Text("在歌单里搜索") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                    )
                }
                if (selecting) {
                    item {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                            TextButton(onClick = {
                                selected = if (selected.size == p.tracks.size) emptySet() else p.tracks.map { it.id }.toSet()
                            }) { Text(if (selected.size == p.tracks.size) "取消全选" else "全选") }
                            TextButton(enabled = selected.isNotEmpty() && !busy, onClick = {
                                scope.launch {
                                    busy = true
                                    runCatching { app.netease.removeFromPlaylist(playlistId, selected.toList()) }
                                        .onSuccess {
                                            selected = emptySet()
                                            reload()
                                        }
                                        .onFailure { Toast.makeText(context, it.message ?: "移除失败", Toast.LENGTH_LONG).show() }
                                    busy = false
                                }
                            }) { Text("从歌单移除") }
                            TextButton(enabled = selected.isNotEmpty() && !busy, onClick = { pickingTarget = true }) { Text("添加到歌单") }
                        }
                    }
                }
                itemsIndexed(shown, key = { i, t -> "${t.id}_$i" }) { index, track ->
                    val isSelected = track.id in selected
                    TrackRow(
                        track,
                        onLongClick = { menuTrack = track },
                        onClick = {
                            if (selecting) {
                                selected = if (isSelected) selected - track.id else selected + track.id
                            } else {
                                // The whole playlist is the queue, even after a search.
                                val at = p.tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                app.player.play(p.tracks, at, 0, playlistId)
                                onOpenPlayer()
                            }
                        },
                        trailing = {
                            when {
                                selecting -> Text(
                                    if (isSelected) "✓" else "○",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 12.dp),
                                )
                                reordering -> Row(verticalAlignment = Alignment.CenterVertically) {
                                    val at = p.tracks.indexOfFirst { it.id == track.id }
                                    TextButton(enabled = at > 0 && !busy, onClick = {
                                        scope.launch {
                                            busy = true
                                            val before = if (at == 0) -1L else p.tracks[at - 1].id
                                            runCatching { app.netease.movePlaylistSongs(playlistId, listOf(track.id), before) }
                                                .onSuccess { reload() }
                                                .onFailure { Toast.makeText(context, it.message ?: "调整顺序失败", Toast.LENGTH_LONG).show() }
                                            busy = false
                                        }
                                    }) { Text("↑") }
                                    TextButton(enabled = at in 0 until p.tracks.lastIndex && !busy, onClick = {
                                        scope.launch {
                                            busy = true
                                            val before = if (at + 2 < p.tracks.size) p.tracks[at + 2].id else 0L
                                            runCatching { app.netease.movePlaylistSongs(playlistId, listOf(track.id), before) }
                                                .onSuccess { reload() }
                                                .onFailure { Toast.makeText(context, it.message ?: "调整顺序失败", Toast.LENGTH_LONG).show() }
                                            busy = false
                                        }
                                    }) { Text("↓") }
                                }
                            }
                        },
                    )
                }
                }
            }
        }
        commentFor?.let { (thread, title) ->
            CommentsSheet(app = app, thread = thread, title = title, onDismiss = { commentFor = null })
        }
        menuTrack?.let { track ->
            SongMenuSheet(
                app = app,
                track = track,
                playlistId = playlistId,
                onComments = { track -> commentFor = songThread(track.id) to track.name },
                onWiki = { track -> onOpenWiki(track.id) },
                onRemoved = {
                    playlist = playlist?.let { pl ->
                        pl.copy(
                            tracks = pl.tracks.filter { it.id != track.id },
                            trackCount = (pl.trackCount - 1).coerceAtLeast(0),
                        )
                    }
                },
                onDismiss = { menuTrack = null },
            )
        }
        if (pickingTarget) {
            AlertDialog(
                onDismissRequest = { pickingTarget = false },
                title = { Text("添加到歌单") },
                text = {
                    LazyColumn {
                        itemsIndexed(playlists.filter { it.id != playlistId }, key = { i, pl -> "target_${pl.id}_$i" }) { _, pl ->
                            Text(
                                "${pl.name} · ${pl.trackCount} 首",
                                modifier = Modifier.fillMaxWidth().clickable {
                                    scope.launch {
                                        busy = true
                                        runCatching { app.netease.addToPlaylist(pl.id, selected.toList()) }
                                            .onSuccess {
                                                Toast.makeText(context, "已添加到「${pl.name}」", Toast.LENGTH_SHORT).show()
                                                selected = emptySet()
                                                pickingTarget = false
                                            }
                                            .onFailure { Toast.makeText(context, it.message ?: "添加失败", Toast.LENGTH_LONG).show() }
                                        busy = false
                                    }
                                }.padding(vertical = 10.dp),
                            )
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { pickingTarget = false }) { Text("关闭") } },
            )
        }
    }
}
