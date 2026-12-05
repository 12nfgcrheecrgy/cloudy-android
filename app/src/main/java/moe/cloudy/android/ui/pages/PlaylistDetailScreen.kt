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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.Playlist
import moe.cloudy.android.data.netease.playlistThread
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
) {
    var playlist by remember { mutableStateOf<Playlist?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var menuTrack by remember { mutableStateOf<Track?>(null) }
    var commentFor by remember { mutableStateOf<Pair<String, String>?>(null) }
    var query by remember { mutableStateOf("") }
    val spots by app.resume.spots.collectAsStateWithLifecycle()

    LaunchedEffect(playlistId) {
        error = null
        runCatching { app.netease.playlistDetail(playlistId) }
            .onSuccess { playlist = it }
            .onFailure { error = it.message ?: "加载失败" }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(playlist?.name ?: "歌单") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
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
                itemsIndexed(shown, key = { i, t -> "${t.id}_$i" }) { _, track ->
                    TrackRow(
                        track,
                        onLongClick = { menuTrack = track },
                        onClick = {
                            // The whole playlist is the queue, even after a search.
                            val at = p.tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                            app.player.play(p.tracks, at, 0, playlistId)
                            onOpenPlayer()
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
    }
}
