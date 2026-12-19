package moe.cloudy.android.ui.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import moe.cloudy.android.data.netease.ArtistProfile
import moe.cloudy.android.data.netease.NeteaseClient
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.player.PlayerRepository
import moe.cloudy.android.ui.components.TrackRow
import moe.cloudy.android.ui.components.sizedCover

/** 歌手页：资料、热门歌曲，和可以一直加载下去的全部歌曲。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistScreen(
    netease: NeteaseClient,
    player: PlayerRepository,
    artistId: Long,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    var artist by remember { mutableStateOf<ArtistProfile?>(null) }
    var songs by remember { mutableStateOf<List<Track>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }

    var tab by remember { mutableIntStateOf(0) }
    var latest by remember { mutableStateOf<List<Track>>(emptyList()) }
    var latestMore by remember { mutableStateOf(false) }
    var latestLoading by remember { mutableStateOf(false) }
    var latestError by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()

    LaunchedEffect(artistId) {
        runCatching { netease.artistDetail(artistId) }
            .onSuccess { (a, s) ->
                artist = a
                songs = s
            }
            .onFailure { error = it.message ?: "加载失败" }
    }

    // The newest songs come a page at a time: an artist's page lists them all,
    // not the first hundred only (#268).
    fun loadLatest(more: Boolean) {
        if (latestLoading) return
        latestLoading = true
        latestError = null
        scope.launch {
            val offset = if (more) latest.size else 0
            runCatching { netease.artistLatestSongs(artistId, 100, offset) }
                .onSuccess { (page, hasMore) ->
                    latest = if (more) {
                        val seen = latest.mapTo(mutableSetOf()) { it.id }
                        latest + page.filter { it.id !in seen }
                    } else {
                        page
                    }
                    latestMore = hasMore
                }
                .onFailure { latestError = it.message ?: "歌曲加载失败" }
            latestLoading = false
        }
    }

    LaunchedEffect(tab, artistId) {
        if (tab == 1 && latest.isEmpty() && !latestLoading) loadLatest(more = false)
    }

    Scaffold(
        topBar = {
            moe.cloudy.android.ui.kit.CloudyTopBar(
                title = { Text(artist?.name ?: "歌手") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        val a = artist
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
                            model = (a.picUrl.ifEmpty { a.avatar }).takeIf { it.isNotEmpty() }
                                ?.let { sizedCover(it, 192) },
                            contentDescription = null,
                            modifier = Modifier.size(96.dp).clip(CircleShape),
                            contentScale = ContentScale.Crop,
                        )
                        Column(modifier = Modifier.padding(start = 12.dp)) {
                            Text(a.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${a.musicSize} 首歌 · ${a.albumSize} 张专辑",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                item {
                    Row(modifier = Modifier.padding(horizontal = 8.dp)) {
                        TabText("热门歌曲", tab == 0) { tab = 0 }
                        TabText("最新", tab == 1) { tab = 1 }
                    }
                }
                if (tab == 0) {
                    itemsIndexed(songs, key = { i, t -> "${t.id}_$i" }) { index, track ->
                        TrackRow(track, index) {
                            player.play(songs, index)
                            onOpenPlayer()
                        }
                    }
                } else {
                    if (latest.isEmpty() && latestLoading) {
                        item {
                            CircularProgressIndicator(modifier = Modifier.padding(24.dp))
                        }
                    }
                    latestError?.let { message ->
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(message, color = MaterialTheme.colorScheme.error)
                                TextButton(onClick = { loadLatest(more = latest.isNotEmpty()) }) {
                                    Text("重试")
                                }
                            }
                        }
                    }
                    itemsIndexed(latest, key = { i, t -> "${t.id}_$i" }) { index, track ->
                        TrackRow(track, index) {
                            player.play(latest, index)
                            onOpenPlayer()
                        }
                    }
                    if (latest.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(8.dp),
                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                            ) {
                                if (latestMore) {
                                    TextButton(
                                        enabled = !latestLoading,
                                        onClick = { loadLatest(more = true) },
                                    ) {
                                        Text(if (latestLoading) "加载中…" else "加载更多")
                                    }
                                } else {
                                    Text(
                                        "没有更多了",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabText(label: String, on: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(
            label,
            color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            style = if (on) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
        )
    }
}
