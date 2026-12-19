package moe.cloudy.android.ui.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import coil.compose.AsyncImage
import moe.cloudy.android.ui.components.sizedCover
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.AlbumProfile
import moe.cloudy.android.data.netease.Counts
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.data.netease.albumThread
import moe.cloudy.android.data.netease.songThread
import moe.cloudy.android.ui.components.CommentsSheet
import moe.cloudy.android.ui.components.SongMenuSheet
import moe.cloudy.android.ui.components.TrackRow
import moe.cloudy.android.ui.components.countText
import java.time.Instant
import java.time.ZoneId

/** 专辑页：封面、信息与歌曲。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumScreen(
    app: CloudyApp,
    albumId: Long,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenWiki: (Long) -> Unit = {},
) {
    var album by remember { mutableStateOf<AlbumProfile?>(null) }
    var songs by remember { mutableStateOf<List<Track>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var menuTrack by remember { mutableStateOf<Track?>(null) }
    var counts by remember { mutableStateOf(Counts()) }
    var commentFor by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(albumId) {
        runCatching { app.netease.albumDetail(albumId) }
            .onSuccess { (a, s) ->
                album = a
                songs = s
            }
            .onFailure { error = it.message ?: "加载失败" }
        runCatching { app.netease.albumCounts(albumId) }.onSuccess { counts = it }
    }

    Scaffold(
        topBar = {
            moe.cloudy.android.ui.kit.CloudyTopBar(
                title = { Text(album?.name ?: "专辑") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        val a = album
        when {
            error != null -> Text(
                error!!,
                modifier = Modifier.padding(padding).padding(24.dp),
                color = MaterialTheme.colorScheme.error,
            )
            a == null -> CircularProgressIndicator(modifier = Modifier.padding(padding).padding(24.dp))
            else -> LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = a.picUrl.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 192) },
                            contentDescription = null,
                            modifier = Modifier.size(96.dp).clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Column(modifier = Modifier.padding(start = 12.dp)) {
                            Text(a.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                a.artists.joinToString(", ") { it.name },
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                "${publishYear(a.publishTime)} · ${a.size} 首",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "收藏 ${countText(counts.saved)} · 评论 ${countText(counts.comments)} · 分享 ${countText(counts.shares)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable {
                                    commentFor = albumThread(albumId) to (album?.name ?: "专辑评论")
                                },
                            )
                        }
                    }
                }
                itemsIndexed(songs, key = { i, t -> "${t.id}_$i" }) { index, track ->
                    TrackRow(
                        track,
                        index,
                        onLongClick = { menuTrack = track },
                        onClick = {
                            app.player.play(songs, index)
                            onOpenPlayer()
                        },
                    )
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
                onComments = { t -> commentFor = songThread(t.id) to t.name },
                onWiki = { t -> onOpenWiki(t.id) },
                onDismiss = { menuTrack = null },
            )
        }
    }
}

private fun publishYear(publishTimeMs: Long): String {
    if (publishTimeMs <= 0) return "未知年份"
    return Instant.ofEpochMilli(publishTimeMs).atZone(ZoneId.systemDefault()).toLocalDate().year.toString()
}
