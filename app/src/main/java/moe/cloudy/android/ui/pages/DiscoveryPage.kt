package moe.cloudy.android.ui.pages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import moe.cloudy.android.data.netease.Chart
import moe.cloudy.android.data.netease.NeteaseClient
import moe.cloudy.android.data.netease.Playlist
import moe.cloudy.android.ui.kit.ActionControl
import moe.cloudy.android.ui.LocalOpenSidebar
import moe.cloudy.android.ui.kit.CloudyIconButton

/** 发现：推荐歌单与排行榜。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoveryPage(
    netease: NeteaseClient,
    onOpenPlaylist: (Long) -> Unit,
    onOpenPodcasts: () -> Unit,
    onOpenStyle: () -> Unit = {},
    onOpenRadar: () -> Unit = {},
    onOpenRadio: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenListen: () -> Unit = {},
) {
    var featured by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var charts by remember { mutableStateOf<List<Chart>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    val openSidebar = LocalOpenSidebar.current

    LaunchedEffect(attempt) {
        val featuredResult = runCatching { netease.featuredPlaylists(30) }
        val chartsResult = runCatching { netease.charts() }
        featured = featuredResult.getOrDefault(emptyList())
        charts = chartsResult.getOrDefault(emptyList())
        error = (featuredResult.exceptionOrNull() ?: chartsResult.exceptionOrNull())?.message
        loading = false
    }

    Scaffold(
        topBar = {
            moe.cloudy.android.ui.kit.CloudyTopBar(
                title = { Text("发现") },
                navigationIcon = {
                    if (openSidebar != null) {
                        CloudyIconButton(Icons.Filled.Menu, "打开侧栏", openSidebar, iconSize = 18.dp)
                    }
                },
            )
        },
    ) { padding ->
        when {
            loading -> CircularProgressIndicator(modifier = Modifier.padding(padding).padding(24.dp))
            error != null && featured.isEmpty() && charts.isEmpty() -> Column(
                modifier = Modifier.padding(padding).padding(24.dp),
            ) {
                Text(error!!, color = MaterialTheme.colorScheme.error)
                androidx.compose.material3.TextButton(onClick = { attempt++ }) { Text("重试") }
            }
            else -> LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenPodcasts)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("播客", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "  热门电台，订阅收听",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                        item { ActionControl("风格漫游") { onOpenStyle() } }
                        item { ActionControl("私人雷达") { onOpenRadar() } }
                        item { ActionControl("私人 FM") { onOpenRadio() } }
                        item { ActionControl("历史日推") { onOpenHistory() } }
                        item { ActionControl("听歌记录") { onOpenListen() } }
                    }
                }
                item { SectionTitle("推荐歌单") }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(featured) { playlist ->
                            FeaturedCard(playlist) { onOpenPlaylist(playlist.id) }
                        }
                    }
                }
                item { SectionTitle("排行榜") }
                items(charts) { chart ->
                    ChartRow(chart) { onOpenPlaylist(chart.playlist.id) }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun FeaturedCard(playlist: Playlist, onClick: () -> Unit) {
    Column(
        modifier = Modifier.width(120.dp).clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = playlist.cover.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 240) },
            contentDescription = null,
            modifier = Modifier.size(120.dp).clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop,
        )
        Text(
            playlist.name,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun ChartRow(chart: Chart, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = chart.playlist.cover.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 160) },
            contentDescription = null,
            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop,
        )
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(chart.playlist.name, style = MaterialTheme.typography.titleSmall)
            chart.lines.take(3).forEach { line ->
                Text(
                    "${line.first} - ${line.second}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
